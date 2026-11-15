package com.hazlosano.domain.feature.movement.usecase

import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.MovementSession
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.MovementSessionRepository
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class InMemoryCheckpoint(var written: InterruptedRecording? = null) : RecordingCheckpoint {
    override suspend fun begin(startedAtMillis: Long, routeId: Long?) {
        written = InterruptedRecording(startedAtMillis, routeId, emptyList())
    }

    override suspend fun append(point: UserLocation) {
        written = written?.let { it.copy(points = it.points + point) }
    }

    override suspend fun load(): InterruptedRecording? = written

    override suspend fun clear() {
        written = null
    }
}

private class SavingRepository : MovementSessionRepository {
    val saved: MutableList<Pair<MovementSession, List<UserLocation>>> = mutableListOf()

    override fun getAllSessions(): Flow<List<MovementSession>> = flowOf(emptyList())
    override fun getSessionPoints(sessionId: Long): Flow<List<UserLocation>> = flowOf(emptyList())
    override suspend fun saveSession(session: MovementSession, rawPoints: List<UserLocation>) {
        saved += session to rawPoints
    }

    override suspend fun updateDistance(sessionId: Long, distanceMeters: Double) = Unit
}

/** 07:00:00 del día de la salida. */
private const val STARTED_AT = 1_784_876_400_000L

/** 07:18:40: dieciocho minutos y cuarenta segundos después. */
private const val LAST_POINT_AT = STARTED_AT + 1_120_000L

private const val SUBIDA_AL_CERRO = 7L
private const val METERS_PER_DEGREE_LATITUDE = 111_195.0

/**
 * 120 puntos en línea recta hacia el norte que suman 2.340 m, el primero a la hora de inicio y el
 * último a las 07:18:40.
 */
private fun trotDe2340Metros(): List<UserLocation> {
    val segments = 119
    val metersPerSegment = 2_340.0 / segments
    return (0..segments).map { index ->
        UserLocation(
            latitude = 19.4300 + index * metersPerSegment / METERS_PER_DEGREE_LATITUDE,
            longitude = -99.1300,
            accuracy = 8f,
            timestamp = STARTED_AT + index * (LAST_POINT_AT - STARTED_AT) / segments,
        )
    }
}

class RecoverInterruptedRecordingUseCaseTest {

    private val repository = SavingRepository()

    private fun recover(checkpoint: RecordingCheckpoint) = RecoverInterruptedRecordingUseCase(
        checkpoint = checkpoint,
        saveSession = SaveSessionUseCase(repository, TimeProvider { LAST_POINT_AT + 3_600_000L }),
        sessionName = "Sesión de movimiento",
    )

    @Test
    fun `una salida interrumpida se guarda hasta donde llego`() = runTest {
        val checkpoint = InMemoryCheckpoint(
            InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, trotDe2340Metros()),
        )

        val recovered = recover(checkpoint)()

        val (session, points) = repository.saved.single()
        assertEquals(SUBIDA_AL_CERRO, session.routeId)
        assertEquals(120, points.size)
        assertTrue(abs(session.distanceTraveled - 2_340.0) < 1.0, "midió ${session.distanceTraveled} m")
        // 18:40, aunque se recuperó una hora después: lo que pasó tras el último punto no se sabe.
        assertEquals(1_120L, session.elapsedTime)
        assertEquals(1_120L, recovered?.elapsedSeconds)
        assertEquals(session.distanceTraveled, recovered?.distanceMeters)
    }

    @Test
    fun `una vez recuperada no queda nada pendiente`() = runTest {
        val checkpoint = InMemoryCheckpoint(
            InterruptedRecording(STARTED_AT, SUBIDA_AL_CERRO, trotDe2340Metros()),
        )

        recover(checkpoint)()

        assertNull(checkpoint.load())
        assertNull(recover(checkpoint)(), "la misma salida se recuperaría dos veces")
        assertEquals(1, repository.saved.size)
    }

    @Test
    fun `una salida sin puntos no es una sesion`() = runTest {
        val checkpoint = InMemoryCheckpoint(InterruptedRecording(STARTED_AT, null, emptyList()))

        val recovered = recover(checkpoint)()

        assertNull(recovered)
        assertTrue(repository.saved.isEmpty(), "se guardó una sesión vacía")
        assertNull(checkpoint.load(), "la salida vacía se quedó pendiente para siempre")
    }

    @Test
    fun `sin nada escrito no hay nada que recuperar`() = runTest {
        assertNull(recover(InMemoryCheckpoint())())
        assertTrue(repository.saved.isEmpty())
    }
}
