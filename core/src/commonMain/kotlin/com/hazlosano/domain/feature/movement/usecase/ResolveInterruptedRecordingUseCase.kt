package com.hazlosano.domain.feature.movement.usecase

import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.model.isResumableAt
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.time.TimeProvider

/** Qué hacer con lo que quedó escrito de una salida cuyo proceso murió. */
sealed interface InterruptedRecordingResolution {
    /** No había nada escrito, o era una salida vacía y vieja que se descartó. */
    data object NothingPending : InterruptedRecordingResolution

    /** Reciente: hay que seguir grabándola desde donde quedó. Lo escrito sigue ahí. */
    data class Resume(val recording: InterruptedRecording) : InterruptedRecordingResolution

    /** Demasiado vieja para retomarla: ya está guardada en el historial hasta donde llegó. */
    data class Recovered(val session: RecordingState) : InterruptedRecordingResolution
}

/**
 * Decide si una salida interrumpida se retoma o se guarda, según cuánto hace de su última señal.
 *
 * Como [RecoverInterruptedRecordingUseCase], **sólo debe llamarse sin una grabación viva**: quien
 * llama es quien sabe si la hay.
 */
class ResolveInterruptedRecordingUseCase(
    private val checkpoint: RecordingCheckpoint,
    private val recover: RecoverInterruptedRecordingUseCase,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(): InterruptedRecordingResolution {
        val interrupted = checkpoint.load() ?: return InterruptedRecordingResolution.NothingPending
        if (interrupted.isResumableAt(timeProvider.nowMillis())) {
            return InterruptedRecordingResolution.Resume(interrupted)
        }
        return recover()
            ?.let { InterruptedRecordingResolution.Recovered(it) }
            ?: InterruptedRecordingResolution.NothingPending
    }
}
