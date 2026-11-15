package com.hazlosano.data.movement

import com.hazlosano.data.movement.trace.TraceStore
import com.hazlosano.data.movement.trace.createTraceStore
import com.hazlosano.data.currentEpochMilliseconds
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.repository.LocationRepository
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.feature.movement.repository.RecordingController
import com.hazlosano.domain.feature.movement.usecase.InterruptedRecordingResolution
import com.hazlosano.domain.feature.movement.usecase.ResolveInterruptedRecordingUseCase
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
 *
 * [checkpoint] y [resolve] tienen que mirar el mismo respaldo: lo que se decide retomar es lo que la
 * grabación sigue escribiendo.
 */
class InProcessRecordingController(
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    checkpoint: RecordingCheckpoint = recordingCheckpoint(),
    private val resolve: ResolveInterruptedRecordingUseCase = resolveInterruptedRecordingUseCase(),
    locationRepository: LocationRepository = createLocationRepository(),
    clock: TimeProvider = TimeProvider { currentEpochMilliseconds() },
    traceStore: TraceStore = createTraceStore(),
) : RecordingController {

    private val recording = SessionRecording(
        scope = scope,
        locationRepository = locationRepository,
        saveSession = SaveSessionUseCase(movementSessionRepository(), clock),
        timeProvider = clock,
        checkpoint = checkpoint,
        traceStore = traceStore,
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
        when (val resolution = resolve()) {
            is InterruptedRecordingResolution.Resume -> recording.resume(resolution.recording)
            is InterruptedRecordingResolution.Recovered -> _recoveredSession.value = resolution.session
            InterruptedRecordingResolution.NothingPending -> Unit
        }
    }

    override fun acknowledgeRecoveredSession() {
        _recoveredSession.value = null
    }
}
