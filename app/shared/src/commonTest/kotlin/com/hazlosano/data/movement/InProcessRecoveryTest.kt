package com.hazlosano.data.movement

import com.hazlosano.data.movement.trace.FakeTraceStore
import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.MovementSession
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.LocationRepository
import com.hazlosano.domain.feature.movement.repository.MovementSessionRepository
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.feature.movement.usecase.RecoverInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.ResolveInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class WrittenOuting(var written: InterruptedRecording?) : RecordingCheckpoint {
    override suspend fun begin(startedAtMillis: Long, routeId: Long?) = Unit
    override suspend fun append(point: UserLocation) {
        written = written?.let { it.copy(points = it.points + point) }
    }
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

/** 07:00:00 del día de la salida. */
private const val STARTED_AT = 1_784_876_400_000L

/** 07:01:00, el último punto escrito antes de que el proceso muriera. */
private const val LAST_POINT_AT = STARTED_AT + 60_000L
private const val MINUTE = 60_000L
private const val SUBIDA_AL_CERRO = 7L

/** Quien decide qué hacer con lo escrito es quien sabe si hay una grabación viva. */
class InProcessRecoveryTest {

    private val outing = InterruptedRecording(
        startedAtMillis = STARTED_AT,
        routeId = SUBIDA_AL_CERRO,
        points = listOf(
            UserLocation(latitude = 19.4300, longitude = -99.13, timestamp = STARTED_AT),
            UserLocation(latitude = 19.4310, longitude = -99.13, timestamp = LAST_POINT_AT),
        ),
    )
    private val sessions = CountingSessions()

    @Test
    fun `una grabacion viva no se recupera como si estuviera interrumpida`() = runTest {
        val checkpoint = WrittenOuting(outing)
        val controller = controller(checkpoint, nowMillis = LAST_POINT_AT + 2 * MINUTE)

        controller.startRecording()
        controller.recoverInterruptedRecording()

        assertEquals(0, sessions.saved)
        assertNull(controller.recoveredSession.value)
        assertNotNull(checkpoint.written, "se borró lo que la grabación viva iba escribiendo")
    }

    @Test
    fun `reciente se sigue grabando desde donde quedo sin guardarse aparte`() = runTest {
        val controller = controller(WrittenOuting(outing), nowMillis = LAST_POINT_AT + 2 * MINUTE)

        controller.recoverInterruptedRecording()

        val state = controller.state.value
        assertTrue(state.isRecording)
        assertEquals(STARTED_AT, state.startedAtMillis)
        assertEquals(SUBIDA_AL_CERRO, state.routeId)
        assertEquals(outing.points, state.traveledPoints)
        assertEquals(0, sessions.saved)
        assertNull(controller.recoveredSession.value)
    }

    @Test
    fun `vieja se guarda en el historial y se cuenta`() = runTest {
        val controller = controller(WrittenOuting(outing), nowMillis = LAST_POINT_AT + 31 * MINUTE)

        controller.recoverInterruptedRecording()

        assertEquals(1, sessions.saved)
        assertEquals(60L, controller.recoveredSession.value?.elapsedSeconds)
        assertTrue(!controller.state.value.isRecording)

        controller.acknowledgeRecoveredSession()
        assertNull(controller.recoveredSession.value)
    }

    private fun kotlinx.coroutines.test.TestScope.controller(
        checkpoint: RecordingCheckpoint,
        nowMillis: Long,
    ): InProcessRecordingController {
        val clock = TimeProvider { nowMillis }
        return InProcessRecordingController(
            scope = backgroundScope,
            traceStore = FakeTraceStore(),
            checkpoint = checkpoint,
            resolve = ResolveInterruptedRecordingUseCase(
                checkpoint = checkpoint,
                recover = RecoverInterruptedRecordingUseCase(
                    checkpoint = checkpoint,
                    saveSession = SaveSessionUseCase(sessions, clock),
                    sessionName = DEFAULT_SESSION_NAME,
                ),
                timeProvider = clock,
            ),
            locationRepository = object : LocationRepository {
                override fun getLocationUpdates(): Flow<UserLocation> = emptyFlow()
            },
            clock = clock,
        )
    }
}
