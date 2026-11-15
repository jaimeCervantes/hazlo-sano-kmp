package com.hazlosano.domain.feature.movement.usecase

import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.MovementSession
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.model.resumed
import com.hazlosano.domain.feature.movement.repository.MovementSessionRepository
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Written(var recording: InterruptedRecording?) : RecordingCheckpoint {
    override suspend fun begin(startedAtMillis: Long, routeId: Long?) = Unit
    override suspend fun append(point: UserLocation) = Unit
    override suspend fun load(): InterruptedRecording? = recording
    override suspend fun clear() {
        recording = null
    }
}

private class Saved : MovementSessionRepository {
    var count: Int = 0

    override fun getAllSessions(): Flow<List<MovementSession>> = flowOf(emptyList())
    override fun getSessionPoints(sessionId: Long): Flow<List<UserLocation>> = flowOf(emptyList())
    override suspend fun saveSession(session: MovementSession, rawPoints: List<UserLocation>) {
        count++
    }

    override suspend fun updateDistance(sessionId: Long, distanceMeters: Double) = Unit
}

/** 07:00:00 del día de la salida. */
private const val STARTED_AT = 1_784_876_400_000L

/** 07:18:40, el último punto escrito antes de que el proceso muriera. */
private const val LAST_POINT_AT = STARTED_AT + 1_120_000L
private const val MINUTE = 60_000L
private const val SUBIDA_AL_CERRO = 7L

private fun puntos(cuantos: Int): List<UserLocation> = (0 until cuantos).map { index ->
    UserLocation(
        latitude = 19.4300 + index * 0.0002,
        longitude = -99.1300,
        timestamp = if (cuantos == 1) LAST_POINT_AT
        else STARTED_AT + index * (LAST_POINT_AT - STARTED_AT) / (cuantos - 1),
    )
}

/**
 * La tabla del `Scenario Outline` del slice 2: retomar o guardar según cuánto hace del último punto.
 * Sin puntos, cuenta desde el arranque.
 */
class ResolveInterruptedRecordingUseCaseTest {

    private val sessions = Saved()

    private suspend fun resolveAt(nowMillis: Long, checkpoint: RecordingCheckpoint): InterruptedRecordingResolution =
        ResolveInterruptedRecordingUseCase(
            checkpoint = checkpoint,
            recover = RecoverInterruptedRecordingUseCase(
                checkpoint = checkpoint,
                saveSession = SaveSessionUseCase(sessions, TimeProvider { nowMillis }),
                sessionName = "Sesión de movimiento",
            ),
            timeProvider = TimeProvider { nowMillis },
        )()

    @Test
    fun `dos minutos despues de una foto sigue grabando con sus 120 puntos`() = runTest {
        val outing = InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, puntos(120))

        val resolution = resolveAt(LAST_POINT_AT + 2 * MINUTE, Written(outing))

        assertEquals(outing, assertIs<InterruptedRecordingResolution.Resume>(resolution).recording)
        assertEquals(0, sessions.count, "se guardó una salida que iba a seguir")
    }

    @Test
    fun `a los 30 minutos todavia es la misma salida`() = runTest {
        val resolution = resolveAt(
            LAST_POINT_AT + 30 * MINUTE,
            Written(InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, puntos(120))),
        )

        assertIs<InterruptedRecordingResolution.Resume>(resolution)
    }

    @Test
    fun `a los 31 minutos ya no es la misma salida y se guarda en el historial`() = runTest {
        val checkpoint = Written(InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, puntos(120)))

        val resolution = resolveAt(LAST_POINT_AT + 31 * MINUTE, checkpoint)

        assertIs<InterruptedRecordingResolution.Recovered>(resolution)
        assertEquals(1, sessions.count)
        assertNull(checkpoint.recording)
    }

    @Test
    fun `murio antes del primer punto y se retoma sin puntos`() = runTest {
        val resolution = resolveAt(
            STARTED_AT + 2 * MINUTE,
            Written(InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, emptyList())),
        )

        val resume = assertIs<InterruptedRecordingResolution.Resume>(resolution)
        assertTrue(resume.recording.points.isEmpty())
    }

    @Test
    fun `vacia y vieja se descarta sin crear sesion`() = runTest {
        val checkpoint = Written(InterruptedRecording(STARTED_AT, null, emptyList()))

        val resolution = resolveAt(STARTED_AT + 31 * MINUTE, checkpoint)

        assertEquals(InterruptedRecordingResolution.NothingPending, resolution)
        assertEquals(0, sessions.count)
        assertNull(checkpoint.recording)
    }

    @Test
    fun `sin nada escrito no hay nada pendiente`() = runTest {
        assertEquals(InterruptedRecordingResolution.NothingPending, resolveAt(LAST_POINT_AT, Written(null)))
    }

    @Test
    fun `retomada conserva la hora de inicio la ruta y lo recorrido`() {
        val outing = InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, puntos(120))

        val state = outing.resumed(LAST_POINT_AT + 2 * MINUTE)

        assertTrue(state.isRecording)
        assertEquals(STARTED_AT, state.startedAtMillis)
        assertEquals(SUBIDA_AL_CERRO, state.routeId)
        assertEquals(outing.points, state.traveledPoints)
        assertTrue(state.distanceMeters > 2_600.0, "midió ${state.distanceMeters} m")
        // 18:40 de salida más los dos minutos en que el proceso estuvo muerto.
        assertEquals(1_240L, state.elapsedSeconds)
    }
}
