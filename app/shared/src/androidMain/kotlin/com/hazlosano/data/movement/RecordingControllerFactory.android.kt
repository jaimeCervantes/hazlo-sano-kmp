package com.hazlosano.data.movement

import android.content.Context
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.repository.RecordingController
import com.hazlosano.domain.feature.movement.usecase.InterruptedRecordingResolution
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.withLock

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
     *
     * Retomarla es cosa del servicio, que es quien graba; aquí sólo se le pide. Se pide con el app en
     * primer plano a propósito: es cuando Android deja seguro arrancar un servicio de ubicación.
     */
    override suspend fun recoverInterruptedRecording() {
        MovementRecordingStore.interruptedRecordingClaim.withLock {
            if (MovementRecordingStore.state.value.isRecording) return
            when (val resolution = resolveInterruptedRecordingUseCase()()) {
                is InterruptedRecordingResolution.Resume -> MovementRecordingService.resume(context)
                is InterruptedRecordingResolution.Recovered ->
                    MovementRecordingStore.publishRecoveredSession(resolution.session)
                InterruptedRecordingResolution.NothingPending -> Unit
            }
        }
    }

    override fun acknowledgeRecoveredSession() {
        MovementRecordingStore.publishRecoveredSession(null)
    }
}

actual fun createRecordingController(): RecordingController =
    ServiceRecordingController(MovementServiceLocator.requireContext())
