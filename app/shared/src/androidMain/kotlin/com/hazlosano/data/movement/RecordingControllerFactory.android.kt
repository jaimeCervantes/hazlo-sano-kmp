package com.hazlosano.data.movement

import android.content.Context
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.repository.RecordingController
import kotlinx.coroutines.flow.StateFlow

/**
 * Hands the recording to [MovementRecordingService] so it survives leaving the tracker screen, and
 * observes what the service records through [MovementRecordingStore].
 */
private class ServiceRecordingController(
    private val context: Context,
) : RecordingController {

    override val state: StateFlow<RecordingState> = MovementRecordingStore.state
    override val lastSavedSession: StateFlow<RecordingState?> = MovementRecordingStore.lastSavedSession

    override fun startRecording(captureTrace: Boolean, routeId: Long?) {
        MovementRecordingService.start(context, captureTrace, routeId)
    }

    override fun stopRecording() {
        MovementRecordingService.stop(context)
    }

    override fun acknowledgeSavedSession() {
        MovementRecordingStore.publishSavedSession(null)
    }

    override val recoveredSession: StateFlow<RecordingState?> = MovementRecordingStore.recoveredSession

    /**
     * El servicio vive en el mismo proceso que el app, así que el store dice la verdad: si no está
     * grabando, el proceso que grababa ya murió y lo escrito es de una salida interrumpida.
     */
    override suspend fun recoverInterruptedRecording() {
        if (MovementRecordingStore.state.value.isRecording) return
        recoverInterruptedRecordingUseCase()()?.let(MovementRecordingStore::publishRecoveredSession)
    }

    override fun acknowledgeRecoveredSession() {
        MovementRecordingStore.publishRecoveredSession(null)
    }
}

actual fun createRecordingController(): RecordingController =
    ServiceRecordingController(MovementServiceLocator.requireContext())
