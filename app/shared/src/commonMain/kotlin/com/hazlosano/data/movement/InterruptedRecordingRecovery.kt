package com.hazlosano.data.movement

import com.hazlosano.data.currentEpochMilliseconds
import com.hazlosano.domain.feature.movement.repository.MovementSessionRepository
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import com.hazlosano.domain.feature.movement.usecase.RecoverInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.ResolveInterruptedRecordingUseCase
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider

/**
 * La decisión entre retomar y guardar una salida interrumpida, con lo que usa este app: la base
 * compartida, su reloj y su nombre de sesión.
 */
internal fun resolveInterruptedRecordingUseCase(
    checkpoint: RecordingCheckpoint = recordingCheckpoint(),
    sessions: MovementSessionRepository = movementSessionRepository(),
    clock: TimeProvider = TimeProvider { currentEpochMilliseconds() },
): ResolveInterruptedRecordingUseCase = ResolveInterruptedRecordingUseCase(
    checkpoint = checkpoint,
    recover = RecoverInterruptedRecordingUseCase(
        checkpoint = checkpoint,
        saveSession = SaveSessionUseCase(sessions, clock),
        sessionName = DEFAULT_SESSION_NAME,
    ),
    timeProvider = clock,
)
