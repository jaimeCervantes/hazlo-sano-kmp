package com.hazlosano.data.movement

import com.hazlosano.data.currentEpochMilliseconds
import com.hazlosano.domain.feature.movement.usecase.RecoverInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider

/** El caso de uso de recuperación con lo que usa este app: la base compartida y su nombre de sesión. */
internal fun recoverInterruptedRecordingUseCase(): RecoverInterruptedRecordingUseCase =
    RecoverInterruptedRecordingUseCase(
        checkpoint = recordingCheckpoint(),
        saveSession = SaveSessionUseCase(
            movementSessionRepository(),
            TimeProvider { currentEpochMilliseconds() },
        ),
        sessionName = DEFAULT_SESSION_NAME,
    )
