package com.hazlosano.data.movement

import com.hazlosano.data.db.HazloSanoDatabase
import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.RecordingCheckpoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** La salida en curso, en la base compartida. Ver `RecordingCheckpoint.sq`. */
class SqlDelightRecordingCheckpoint(
    database: HazloSanoDatabase,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : RecordingCheckpoint {

    private val queries = database.recordingCheckpointQueries

    override suspend fun begin(startedAtMillis: Long, routeId: Long?) {
        withContext(dispatcher) {
            queries.transaction {
                queries.deleteCheckpointPoints()
                queries.replaceCheckpoint(startedAt = startedAtMillis, routeId = routeId)
            }
        }
    }

    override suspend fun append(point: UserLocation) {
        withContext(dispatcher) {
            queries.insertCheckpointPoint(
                latitude = point.latitude,
                longitude = point.longitude,
                altitude = point.altitude,
                accuracy = point.accuracy.toDouble(),
                verticalAccuracy = point.verticalAccuracy?.toDouble(),
                bearing = point.bearing.toDouble(),
                timestamp = point.timestamp,
            )
        }
    }

    override suspend fun load(): InterruptedRecording? = withContext(dispatcher) {
        queries.transactionWithResult {
            val checkpoint = queries.selectCheckpoint().executeAsOneOrNull() ?: return@transactionWithResult null
            InterruptedRecording(
                startedAtMillis = checkpoint.startedAt,
                routeId = checkpoint.routeId,
                points = queries.selectCheckpointPoints().executeAsList().map { row ->
                    UserLocation(
                        latitude = row.latitude,
                        longitude = row.longitude,
                        altitude = row.altitude,
                        accuracy = row.accuracy.toFloat(),
                        verticalAccuracy = row.verticalAccuracy?.toFloat(),
                        bearing = row.bearing.toFloat(),
                        timestamp = row.timestamp,
                    )
                },
            )
        }
    }

    override suspend fun clear() {
        withContext(dispatcher) {
            queries.transaction {
                queries.deleteCheckpointPoints()
                queries.deleteCheckpoint()
            }
        }
    }
}
