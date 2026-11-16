package com.hazlosano

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.hazlosano.data.db.HazloSanoDatabase
import com.hazlosano.data.movement.SqlDelightRecordingCheckpoint
import com.hazlosano.domain.feature.movement.model.UserLocation
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Las migraciones `.sqm` sobre el SQLite de Android, con el mismo driver que usa el app.
 *
 * En la computadora (`jvmTest`) corren sobre sqlite-jdbc, que trae su propia versión de SQLite. El
 * teléfono usa la del sistema, y quien aplica las migraciones es `SQLiteOpenHelper.onUpgrade`
 * leyendo `PRAGMA user_version`: es esa combinación la que tiene que funcionar en un app instalado.
 *
 * Usa sus propios archivos, nunca `hazlosano.db`: corre igual en el emulador que en un teléfono con
 * datos.
 */
@RunWith(AndroidJUnit4::class)
class AndroidMigrationsTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val upgradedName = "prueba-migrada.db"
    private val freshName = "prueba-nueva.db"
    private val opened = mutableListOf<SqlDriver>()

    @Before
    fun setUp() {
        deleteTestDatabases()
    }

    @After
    fun tearDown() {
        opened.forEach(SqlDriver::close)
        deleteTestDatabases()
    }

    private fun deleteTestDatabases() {
        context.deleteDatabase(upgradedName)
        context.deleteDatabase(freshName)
    }

    private fun open(name: String): SqlDriver =
        AndroidSqliteDriver(HazloSanoDatabase.Schema, context, name).also(opened::add)

    /** Una base que se quedó en la versión 1, como la de un teléfono que no actualizó el app. */
    private fun leaveAtVersionOne(name: String) {
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { it.version = 1 }
    }

    @Test
    fun una_base_en_la_version_1_llega_al_esquema_de_una_instalacion_nueva() {
        leaveAtVersionOne(upgradedName)

        val upgraded = open(upgradedName)
        val fresh = open(freshName)

        assertEquals(HazloSanoDatabase.Schema.version, upgraded.userVersion())
        assertEquals(fresh.tableNames(), upgraded.tableNames())
        fresh.tableNames().forEach { table ->
            assertEquals(fresh.columnsOf(table), upgraded.columnsOf(table), "columnas de $table")
        }
    }

    @Test
    fun la_salida_en_curso_escrita_en_una_base_migrada_sigue_ahi_al_reabrirla() = runBlocking {
        leaveAtVersionOne(upgradedName)
        val startedAt = 1_784_876_400_000L
        val first = open(upgradedName)
        val checkpoint = SqlDelightRecordingCheckpoint(HazloSanoDatabase(first))
        checkpoint.begin(startedAtMillis = startedAt, routeId = 7)
        repeat(120) { second ->
            checkpoint.append(
                UserLocation(latitude = 19.4326 + second * 0.0001, longitude = -99.1332, timestamp = startedAt + second * 1_000L),
            )
        }

        // Cerrar y volver a abrir es lo que ve un proceso nuevo tras morir el que grababa.
        first.close()
        opened.remove(first)
        val reopened = SqlDelightRecordingCheckpoint(HazloSanoDatabase(open(upgradedName)))

        val written = assertNotNull(reopened.load())
        assertEquals(startedAt, written.startedAtMillis)
        assertEquals(7L, written.routeId)
        assertEquals(120, written.points.size)
    }

    private fun SqlDriver.userVersion(): Long =
        executeQuery(null, "PRAGMA user_version", { cursor ->
            cursor.next()
            QueryResult.Value(cursor.getLong(0) ?: 0L)
        }, 0).value

    private fun SqlDriver.tableNames(): Set<String> =
        strings("SELECT name FROM sqlite_master WHERE type = 'table'")

    private fun SqlDriver.columnsOf(table: String): Set<String> =
        strings("SELECT name FROM pragma_table_info('$table')")

    private fun SqlDriver.strings(sql: String): Set<String> =
        executeQuery(null, sql, { cursor ->
            val values = mutableSetOf<String>()
            while (cursor.next().value) cursor.getString(0)?.let(values::add)
            QueryResult.Value(values.toSet())
        }, 0).value
}
