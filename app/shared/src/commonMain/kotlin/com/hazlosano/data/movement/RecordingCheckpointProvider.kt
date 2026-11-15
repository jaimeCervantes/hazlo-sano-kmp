package com.hazlosano.data.movement

import com.hazlosano.data.db.DatabaseProvider
import com.hazlosano.data.db.HazloSanoDatabase
import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint

/**
 * Dónde se escribe la salida en curso: la base compartida cuando está inicializada (Android hoy), y
 * en ningún sitio en los demás targets, igual que [movementSessionRepository].
 */
internal fun recordingCheckpoint(database: HazloSanoDatabase? = DatabaseProvider.getOrNull()): RecordingCheckpoint =
    database?.let { SqlDelightRecordingCheckpoint(it) } ?: NoOpRecordingCheckpoint

internal object NoOpRecordingCheckpoint : RecordingCheckpoint {
    override suspend fun begin(startedAtMillis: Long, routeId: Long?) = Unit
    override suspend fun append(point: UserLocation) = Unit
    override suspend fun load(): InterruptedRecording? = null
    override suspend fun clear() = Unit
}
