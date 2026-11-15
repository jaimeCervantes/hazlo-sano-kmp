package com.hazlosano.domain.feature.movement.usecase

import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.model.finished
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint

/**
 * Guarda en el historial la salida que el proceso dejó a medias, hasta donde llegó.
 *
 * **Sólo debe llamarse cuando no hay una grabación viva**: la salida escrita de una grabación en
 * curso no está interrumpida, y recuperarla la partiría en dos. Comprobarlo es cosa de quien llama,
 * que es quien sabe si hay una.
 *
 * Devuelve la salida guardada para que la pantalla lo cuente, o `null` si no había nada que guardar.
 * Una salida sin ningún punto confirmado no es una sesión: se descarta sin guardarse.
 */
class RecoverInterruptedRecordingUseCase(
    private val checkpoint: RecordingCheckpoint,
    private val saveSession: SaveSessionUseCase,
    private val sessionName: String,
) {
    suspend operator fun invoke(): RecordingState? {
        val interrupted = checkpoint.load() ?: return null
        if (interrupted.points.isEmpty()) {
            checkpoint.clear()
            return null
        }
        val finished = interrupted.finished()
        saveSession(
            name = sessionName,
            routeId = interrupted.routeId,
            points = finished.traveledPoints,
            elapsedSeconds = finished.elapsedSeconds,
            distanceMeters = finished.distanceMeters,
        )
        // Después de guardar y no antes: si el proceso volviera a morir entre las dos, perder la
        // salida sería peor que encontrarla dos veces.
        checkpoint.clear()
        return finished
    }
}
