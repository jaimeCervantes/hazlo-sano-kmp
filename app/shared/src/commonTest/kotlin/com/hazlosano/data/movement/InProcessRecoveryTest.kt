package com.hazlosano.data.movement

import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.MovementSession
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.MovementSessionRepository
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.feature.movement.usecase.RecoverInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private class WrittenOuting(var written: InterruptedRecording?) : RecordingCheckpoint {
    override suspend fun begin(startedAtMillis: Long, routeId: Long?) = Unit
    override suspend fun append(point: UserLocation) = Unit
    override suspend fun load(): InterruptedRecording? = written
    override suspend fun clear() {
        written = null
    }
}

private class CountingSessions : MovementSessionRepository {
    var saved: Int = 0

    override fun getAllSessions(): Flow<List<MovementSession>> = flowOf(emptyList())
    override fun getSessionPoints(sessionId: Long): Flow<List<UserLocation>> = flowOf(emptyList())
    override suspend fun saveSession(session: MovementSession, rawPoints: List<UserLocation>) {
        saved++
    }

    override suspend fun updateDistance(sessionId: Long, distanceMeters: Double) = Unit
}

/** Quien decide si hay algo que recuperar es quien sabe si hay una grabación viva. */
class InProcessRecoveryTest {

    private val outing = InterruptedRecording(
        startedAtMillis = 1_784_876_400_000L,
        routeId = 7L,
        points = listOf(
            UserLocation(latitude = 19.4300, longitude = -99.13, timestamp = 1_784_876_400_000L),
            UserLocation(latitude = 19.4310, longitude = -99.13, timestamp = 1_784_876_460_000L),
        ),
    )

    @Test
    fun `una grabacion viva no se recupera como si estuviera interrumpida`() = runTest {
        val checkpoint = WrittenOuting(outing)
        val sessions = CountingSessions()
        val controller = InProcessRecordingController(backgroundScope, recovery(checkpoint, sessions))

        controller.startRecording()
        controller.recoverInterruptedRecording()

        assertEquals(0, sessions.saved)
        assertNull(controller.recoveredSession.value)
        assertNotNull(checkpoint.written, "se borró lo que la grabación viva iba escribiendo")
    }

    @Test
    fun `sin grabacion viva la salida escrita se recupera y se cuenta`() = runTest {
        val sessions = CountingSessions()
        val controller = InProcessRecordingController(backgroundScope, recovery(WrittenOuting(outing), sessions))

        controller.recoverInterruptedRecording()

        assertEquals(1, sessions.saved)
        assertEquals(60L, controller.recoveredSession.value?.elapsedSeconds)

        controller.acknowledgeRecoveredSession()
        assertNull(controller.recoveredSession.value)
    }

    private fun recovery(checkpoint: RecordingCheckpoint, sessions: MovementSessionRepository) =
        RecoverInterruptedRecordingUseCase(
            checkpoint = checkpoint,
            saveSession = SaveSessionUseCase(sessions, TimeProvider { 0L }),
            sessionName = DEFAULT_SESSION_NAME,
        )
}
