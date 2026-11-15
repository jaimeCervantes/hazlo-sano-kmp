package com.hazlosano.data.db

import com.hazlosano.data.movement.SqlDelightRecordingCheckpoint
import com.hazlosano.domain.feature.movement.model.UserLocation
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Las tablas donde se escribe la salida en curso, y que lleguen igual a una instalación nueva que a
 * una que se actualizó: un teléfono que ya tenía el app es justo el que va a necesitarlas.
 */
class RecordingCheckpointMigrationTest {

    private val tables = listOf("RecordingCheckpointEntity", "RecordingCheckpointPointEntity")

    @Test
    fun `an install that came from version one gets the checkpoint tables`() {
        val driver = inMemoryDriver()

        driver.migrateFromVersionOne()

        assertTrue(
            driver.tableNames().containsAll(tables),
            "una instalación que se actualizó no tiene dónde escribir la salida en curso",
        )
    }

    @Test
    fun `a fresh install and an upgraded one agree on the checkpoint tables`() {
        val fresh = inMemoryDriver().also { HazloSanoDatabase.Schema.create(it) }
        val upgraded = inMemoryDriver().also { it.migrateFromVersionOne() }

        tables.forEach { table ->
            assertEquals(fresh.columnsOf(table), upgraded.columnsOf(table), table)
        }
    }

    @Test
    fun `a missing altitude comes back missing and not at sea level`() = runTest {
        val checkpoint = SqlDelightRecordingCheckpoint(inMemoryHazloSanoDatabase())

        checkpoint.begin(startedAtMillis = 1_784_876_400_000L, routeId = null)
        checkpoint.append(UserLocation(latitude = 19.43, longitude = -99.13, accuracy = 20.9f, timestamp = 1))

        val point = checkpoint.load()?.points?.single()
        assertNull(point?.altitude)
        assertNull(point?.verticalAccuracy)
        assertEquals(20.9f, point?.accuracy)
    }

    @Test
    fun `starting another outing discards the one before`() = runTest {
        val checkpoint = SqlDelightRecordingCheckpoint(inMemoryHazloSanoDatabase())

        checkpoint.begin(startedAtMillis = 1L, routeId = 7L)
        checkpoint.append(UserLocation(latitude = 19.43, longitude = -99.13, timestamp = 2))
        checkpoint.begin(startedAtMillis = 10L, routeId = null)

        val written = checkpoint.load()
        assertEquals(10L, written?.startedAtMillis)
        assertNull(written?.routeId)
        assertTrue(written!!.points.isEmpty())
    }
}
