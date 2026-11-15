package com.hazlosano.data.movement

import com.hazlosano.data.movement.trace.FakeTraceStore
import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.MovementSession
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.LocationRepository
import com.hazlosano.domain.feature.movement.repository.MovementSessionRepository
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Lo que [SessionRecording] le va diciendo al respaldo, en orden, para poder leerlo después. */
private class ListeningCheckpoint(private val failing: Boolean = false) : RecordingCheckpoint {
    val calls: MutableList<String> = mutableListOf()
    var written: InterruptedRecording? = null

    override suspend fun begin(startedAtMillis: Long, routeId: Long?) {
        calls += "begin"
        if (failing) error("disco lleno")
        written = InterruptedRecording(startedAtMillis, routeId, emptyList())
    }

    override suspend fun append(point: UserLocation) {
        calls += "append"
        if (failing) error("disco lleno")
        written = written?.let { it.copy(points = it.points + point) }
    }

    override suspend fun load(): InterruptedRecording? = written

    override suspend fun clear() {
        calls += "clear"
        written = null
    }
}

private class SessionsSaved(private val calls: MutableList<String>) : MovementSessionRepository {
    var saved: List<UserLocation>? = null

    override fun getAllSessions(): Flow<List<MovementSession>> = flowOf(emptyList())
    override fun getSessionPoints(sessionId: Long): Flow<List<UserLocation>> = flowOf(emptyList())
    override suspend fun saveSession(session: MovementSession, rawPoints: List<UserLocation>) {
        calls += "save"
        saved = rawPoints
    }

    override suspend fun updateDistance(sessionId: Long, distanceMeters: Double) = Unit
}

private class Readings(private val updates: Flow<UserLocation>) : LocationRepository {
    override fun getLocationUpdates(): Flow<UserLocation> = updates
}

/** 07:00:00 del día de la salida. */
private const val STARTED_AT = 1_784_876_400_000L
private const val SUBIDA_AL_CERRO = 7L

class SessionRecordingCheckpointTest {

    @Test
    fun `lo que se va grabando queda escrito mientras se graba`() = runTest {
        val checkpoint = ListeningCheckpoint()
        val locations = MutableSharedFlow<UserLocation>(extraBufferCapacity = 64)
        val recording = recording(checkpoint, locations)

        recording.start(routeId = SUBIDA_AL_CERRO)
        runCurrent()
        trotar(locations, readings = 40)

        val written = checkpoint.load()
        assertEquals(STARTED_AT, written?.startedAtMillis)
        assertEquals(SUBIDA_AL_CERRO, written?.routeId)
        assertEquals(recording.state.value.traveledPoints, written?.points)
        assertTrue(written!!.points.isNotEmpty(), "el trote no confirmó ningún punto")

        recording.stop()
        advanceUntilIdle()
    }

    @Test
    fun `retomar sigue escribiendo sobre lo de antes en vez de empezar otra salida`() = runTest {
        val checkpoint = ListeningCheckpoint()
        val antes = listOf(
            UserLocation(latitude = 19.4300, longitude = -99.13, timestamp = STARTED_AT),
            UserLocation(latitude = 19.4310, longitude = -99.13, timestamp = STARTED_AT + 60_000L),
        )
        checkpoint.written = InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, antes)
        val locations = MutableSharedFlow<UserLocation>(extraBufferCapacity = 64)
        val recording = recording(checkpoint, locations)

        recording.resume(checkNotNull(checkpoint.load()))
        runCurrent()
        trotar(locations, readings = 40)

        assertTrue("begin" !in checkpoint.calls, "retomar borró lo escrito al empezar de nuevo")
        val written = checkNotNull(checkpoint.load())
        assertEquals(antes, written.points.take(2))
        assertEquals(recording.state.value.traveledPoints, written.points)
        assertEquals(SUBIDA_AL_CERRO, recording.state.value.routeId)

        recording.stop()
        advanceUntilIdle()
    }

    @Test
    fun `al detener se descarta lo escrito solo despues de guardar la sesion`() = runTest {
        val checkpoint = ListeningCheckpoint()
        val locations = MutableSharedFlow<UserLocation>(extraBufferCapacity = 64)
        val sessions = SessionsSaved(checkpoint.calls)
        val recording = recording(checkpoint, locations, sessions)

        recording.start()
        runCurrent()
        trotar(locations, readings = 40)
        recording.stop()
        advanceUntilIdle()

        assertEquals(listOf("save", "clear"), checkpoint.calls.takeLast(2))
        assertNull(checkpoint.load())
    }

    @Test
    fun `detener una salida sin puntos tampoco deja nada pendiente`() = runTest {
        val checkpoint = ListeningCheckpoint()
        val recording = recording(checkpoint, MutableSharedFlow())

        recording.start()
        runCurrent()
        recording.stop()
        advanceUntilIdle()

        assertNull(checkpoint.load())
    }

    @Test
    fun `si la base falla la salida se sigue grabando y se guarda al detener`() = runTest {
        val checkpoint = ListeningCheckpoint(failing = true)
        val locations = MutableSharedFlow<UserLocation>(extraBufferCapacity = 64)
        val sessions = SessionsSaved(mutableListOf())
        val recording = recording(checkpoint, locations, sessions)

        recording.start()
        runCurrent()
        trotar(locations, readings = 40)
        val grabados = recording.state.value.traveledPoints
        recording.stop()
        advanceUntilIdle()

        assertTrue(grabados.isNotEmpty())
        assertEquals(grabados, sessions.saved?.take(grabados.size))
    }

    private fun TestScope.recording(
        checkpoint: RecordingCheckpoint,
        updates: Flow<UserLocation>,
        sessions: MovementSessionRepository = SessionsSaved(mutableListOf()),
    ): SessionRecording {
        val clock = TimeProvider { STARTED_AT }
        return SessionRecording(
            scope = this,
            locationRepository = Readings(updates),
            saveSession = SaveSessionUseCase(sessions, clock),
            timeProvider = clock,
            traceStore = FakeTraceStore(),
            checkpoint = checkpoint,
        )
    }

    /** Un trote hacia el norte: una lectura cada 5 s, 15 m más allá, con la precisión de un buen fix. */
    private fun TestScope.trotar(locations: MutableSharedFlow<UserLocation>, readings: Int) {
        repeat(readings) { index ->
            locations.tryEmit(
                UserLocation(
                    latitude = 19.4300 + index * 15.0 / 111_320.0,
                    longitude = -99.1300,
                    accuracy = 6f,
                    timestamp = STARTED_AT + index * 5_000L,
                ),
            )
            runCurrent()
        }
    }
}
