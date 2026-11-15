package com.hazlosano.data.movement

import com.hazlosano.data.db.inMemoryHazloSanoDatabase
import com.hazlosano.data.movement.trace.FakeTraceStore
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.LocationRepository
import com.hazlosano.domain.feature.movement.usecase.RecoverInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * `features/grabacion_sin_perdidas.feature`, slice 1, contra SQLite real: una grabación cuyo proceso
 * muere a mitad, y el app que vuelve a abrirse y la encuentra.
 *
 * La muerte del proceso se simula cancelando el ámbito donde vivía la grabación: después de eso no
 * corre nada de ella —ni el `stop()`, ni el guardado—, que es exactamente lo que deja Android.
 */
class GrabacionSinPerdidasTest {

    private val database = inMemoryHazloSanoDatabase()
    private val sessions = SqlDelightMovementSessionRepository(database)
    private val clock = TimeProvider { STARTED_AT }

    @Test
    fun `lo grabado antes de que muera el proceso llega al historial al volver a abrir el app`() = runTest {
        val checkpoint = SqlDelightRecordingCheckpoint(database, StandardTestDispatcher(testScheduler))
        val process = Job()
        val locations = MutableSharedFlow<UserLocation>(extraBufferCapacity = READINGS)
        val recording = recordingIn(process, locations, checkpoint)

        recording.start(routeId = SUBIDA_AL_CERRO)
        runCurrent()
        trotar(locations, desdeLectura = 0)
        val confirmados = recording.state.value.traveledPoints
        process.cancel() // Android mata el proceso: ni stop() ni guardado.

        val recuperada = recover(checkpoint)()

        val session = sessions.getAllSessions().first().single()
        assertEquals(SUBIDA_AL_CERRO, session.routeId)
        assertEquals(confirmados, sessions.getSessionPoints(session.id).first())
        assertTrue(confirmados.size > 100, "el trote confirmó sólo ${confirmados.size} puntos")
        assertEquals(session.distanceTraveled, recuperada?.distanceMeters)
        assertNull(checkpoint.load(), "la salida se quedó pendiente después de recuperarla")
    }

    @Test
    fun `retomada tras morir el proceso al detener queda una sola sesion con lo de antes y lo de despues`() = runTest {
        val checkpoint = SqlDelightRecordingCheckpoint(database, StandardTestDispatcher(testScheduler))
        val antes = MutableSharedFlow<UserLocation>(extraBufferCapacity = READINGS)
        val primerProceso = Job()
        val primera = recordingIn(primerProceso, antes, checkpoint)
        primera.start(routeId = SUBIDA_AL_CERRO)
        runCurrent()
        trotar(antes, desdeLectura = 0)
        val confirmadosAntes = primera.state.value.traveledPoints
        primerProceso.cancel() // Android mata el proceso a mitad del trote.

        // Dos minutos después el app vuelve a abrirse en un proceso nuevo y la retoma.
        val despues = MutableSharedFlow<UserLocation>(extraBufferCapacity = READINGS)
        val segunda = recordingIn(Job(), despues, checkpoint)
        segunda.resume(checkNotNull(checkpoint.load()))
        runCurrent()
        trotar(despues, desdeLectura = READINGS + 24)
        segunda.stop()?.join()

        val session = sessions.getAllSessions().first().single()
        val guardados = sessions.getSessionPoints(session.id).first()
        assertEquals(SUBIDA_AL_CERRO, session.routeId)
        assertEquals(confirmadosAntes, guardados.take(confirmadosAntes.size), "se perdió lo de antes")
        assertTrue(guardados.size > confirmadosAntes.size + 100, "no se sumó lo de después")
        assertNull(checkpoint.load())
    }

    @Test
    fun `detener con el boton no deja nada que recuperar`() = runTest {
        val checkpoint = SqlDelightRecordingCheckpoint(database, StandardTestDispatcher(testScheduler))
        val process = Job()
        val locations = MutableSharedFlow<UserLocation>(extraBufferCapacity = READINGS)
        val recording = recordingIn(process, locations, checkpoint)

        recording.start(routeId = SUBIDA_AL_CERRO)
        runCurrent()
        trotar(locations)
        // Se espera el guardado y no sólo al planificador: el repositorio de sesiones escribe en un
        // hilo real, que advanceUntilIdle no ve.
        recording.stop()?.join()
        process.cancel()

        assertNull(checkpoint.load())
        assertNull(recover(checkpoint)())
        assertEquals(1, sessions.getAllSessions().first().size, "la salida quedó guardada dos veces")
    }

    private fun TestScope.recordingIn(
        process: Job,
        locations: Flow<UserLocation>,
        checkpoint: SqlDelightRecordingCheckpoint,
    ): SessionRecording = SessionRecording(
        scope = CoroutineScope(StandardTestDispatcher(testScheduler) + process),
        locationRepository = object : LocationRepository {
            override fun getLocationUpdates(): Flow<UserLocation> = locations
        },
        saveSession = SaveSessionUseCase(sessions, clock),
        timeProvider = clock,
        traceStore = FakeTraceStore(),
        checkpoint = checkpoint,
    )

    private fun recover(checkpoint: SqlDelightRecordingCheckpoint) = RecoverInterruptedRecordingUseCase(
        checkpoint = checkpoint,
        saveSession = SaveSessionUseCase(sessions, clock),
        sessionName = DEFAULT_SESSION_NAME,
    )

    /**
     * Un trote hacia el norte: una lectura cada 5 s, 15 m más allá, con la precisión de un buen fix.
     * [desdeLectura] sitúa el tramo en la salida, para seguir uno anterior tras un hueco.
     */
    private fun TestScope.trotar(locations: MutableSharedFlow<UserLocation>, desdeLectura: Int = 0) {
        (desdeLectura until desdeLectura + READINGS).forEach { index ->
            locations.tryEmit(
                UserLocation(
                    latitude = 19.4300 + index * 15.0 / METERS_PER_DEGREE_LATITUDE,
                    longitude = -99.1300,
                    accuracy = 6f,
                    timestamp = STARTED_AT + index * 5_000L,
                ),
            )
            runCurrent()
        }
    }

    private companion object {
        /** 07:00:00 del día de la salida. */
        const val STARTED_AT = 1_784_876_400_000L
        const val SUBIDA_AL_CERRO = 7L
        const val READINGS = 140
        const val METERS_PER_DEGREE_LATITUDE = 111_320.0
    }
}
