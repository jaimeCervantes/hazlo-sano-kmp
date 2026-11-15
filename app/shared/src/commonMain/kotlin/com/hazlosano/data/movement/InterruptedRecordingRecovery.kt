package com.hazlosano.data.movement

import com.hazlosano.data.currentEpochMilliseconds
import com.hazlosano.domain.feature.movement.usecase.RecoverInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.ResolveInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider

/**
 * La decisión entre retomar y guardar una salida interrumpida, con lo que usa este app: la base
 * compartida, su reloj y su nombre de sesión.
 */
internal fun resolveInterruptedRecordingUseCase(): ResolveInterruptedRecordingUseCase {
    val clock = TimeProvider { currentEpochMilliseconds() }
    val checkpoint = recordingCheckpoint()
    return ResolveInterruptedRecordingUseCase(
        checkpoint = checkpoint,
        recover = RecoverInterruptedRecordingUseCase(
            checkpoint = checkpoint,
            saveSession = SaveSessionUseCase(movementSessionRepository(), clock),
            sessionName = DEFAULT_SESSION_NAME,
        ),
        timeProvider = clock,
    )
}
