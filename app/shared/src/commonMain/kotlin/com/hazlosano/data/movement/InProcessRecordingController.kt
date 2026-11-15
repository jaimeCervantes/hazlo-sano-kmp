package com.hazlosano.data.movement

import com.hazlosano.data.currentEpochMilliseconds
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.repository.RecordingController
import com.hazlosano.domain.feature.movement.usecase.RecoverInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Records in the app's own process. Used by targets without a background mechanism of their own
 * (desktop, web, iOS today), where a recording lasts as long as the app runs.
 */
class InProcessRecordingController(
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val recover: RecoverInterruptedRecordingUseCase = recoverInterruptedRecordingUseCase(),
) : RecordingController {

    private val recording = SessionRecording(
        scope = scope,
        locationRepository = createLocationRepository(),
        saveSession = SaveSessionUseCase(
            movementSessionRepository(),
            TimeProvider { currentEpochMilliseconds() },
        ),
        timeProvider = TimeProvider { currentEpochMilliseconds() },
    )

    override val state: StateFlow<RecordingState> = recording.state
    override val lastSavedSession: StateFlow<RecordingState?> = recording.lastSavedSession

    override fun startRecording(captureTrace: Boolean, routeId: Long?) =
        recording.start(captureTrace, routeId)

    override fun stopRecording() {
        recording.stop()
    }

    override fun acknowledgeSavedSession() = recording.acknowledgeSavedSession()

    private val _recoveredSession = MutableStateFlow<RecordingState?>(null)
    override val recoveredSession: StateFlow<RecordingState?> = _recoveredSession.asStateFlow()

    override suspend fun recoverInterruptedRecording() {
        if (recording.state.value.isRecording) return
        recover()?.let { _recoveredSession.value = it }
    }

    override fun acknowledgeRecoveredSession() {
        _recoveredSession.value = null
    }
}
