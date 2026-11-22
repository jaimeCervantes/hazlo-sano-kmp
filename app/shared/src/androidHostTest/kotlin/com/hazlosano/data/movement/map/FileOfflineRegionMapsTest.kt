package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.model.GeoBounds
import com.hazlosano.domain.feature.movement.model.MapPack
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.model.RemoteMapFile
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** `features/mapa_sin_senal.feature`, slice 4: cada región baja a su carpeta. */
@RunWith(RobolectricTestRunner::class)
class FileOfflineRegionMapsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val maps: File get() = File(folder.root, "maps")
    private val bytes = ByteArray(1_000) { it.toByte() }
    private val regionMaps by lazy { FileOfflineRegionMaps(HttpClient(MockEngine { respond(bytes) }), maps, scope) }

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun region(id: String, withRelief: Boolean = true, version: String = "1"): MapRegion {
        fun file(name: String) = RemoteMapFile(name, "https://example.test/$id/$version/$name", bytes.size.toLong())
        return MapRegion(
            id = id,
            name = id,
            bounds = GeoBounds(18.0, -97.0, 19.0, -96.0),
            streets = MapPack(listOf(file(STREETS_FILE))),
            relief = if (withRelief) MapPack(listOf(file(RELIEF_FILE), file(CONTOURS_FILE))) else null,
        )
    }

    @Test
    fun `cada region baja sus archivos a su carpeta`() {
        val orizaba = region("orizaba-perote-xalapa")

        regionMaps.streets(orizaba).download()
        regionMaps.relief(orizaba).download()
        runBlocking {
            withTimeout(5_000) {
                regionMaps.streets(orizaba).state.first { it == OfflineMapState.Ready }
                regionMaps.relief(orizaba).state.first { it == OfflineMapState.Ready }
            }
        }

        val dir = File(maps, "orizaba-perote-xalapa")
        assertEquals(setOf(STREETS_FILE, RELIEF_FILE, CONTOURS_FILE), dir.list()!!.toSet())
    }

    @Test
    fun `la misma region y paquete es la misma descarga`() {
        val tezonapa = region("tezonapa-cosolapa")

        assertSame(regionMaps.streets(tezonapa), regionMaps.streets(region("tezonapa-cosolapa")))
        assertNotSame(regionMaps.streets(tezonapa), regionMaps.relief(tezonapa))
    }

    // Al publicar otra versión cambian los archivos: es otra descarga, que cuenta como sin bajar.
    @Test
    fun `otra version publicada es otra descarga`() {
        assertNotSame(regionMaps.streets(region("tezonapa-cosolapa")), regionMaps.streets(region("tezonapa-cosolapa", version = "2")))
    }

    @Test
    fun `una region sin relieve publicado no ofrece bajarlo`() {
        assertEquals(OfflineMapState.Unavailable, regionMaps.relief(region("cdmx-sur", withRelief = false)).state.value)
    }

    // ─────── Los archivos de antes del índice ───────

    private fun loose(name: String, text: String = name): File = File(maps, name).apply {
        parentFile!!.mkdirs()
        writeText(text)
    }

    @Test
    fun `los archivos sueltos de antes pasan a la carpeta de su region`() {
        listOf(STREETS_FILE, RELIEF_FILE, CONTOURS_FILE).forEach { loose(it) }

        moveLooseMapsInto(maps, "tezonapa-cosolapa")

        listOf(STREETS_FILE, RELIEF_FILE, CONTOURS_FILE).forEach { name ->
            assertFalse(File(maps, name).exists(), "$name sigue suelto")
            assertEquals(name, File(maps, "tezonapa-cosolapa/$name").readText())
        }
    }

    @Test
    fun `si ya esta en la carpeta el suelto sobra`() {
        loose(STREETS_FILE, "viejo")
        File(maps, "tezonapa-cosolapa").mkdirs()
        File(maps, "tezonapa-cosolapa/$STREETS_FILE").writeText("nuevo")

        moveLooseMapsInto(maps, "tezonapa-cosolapa")

        assertFalse(File(maps, STREETS_FILE).exists())
        assertEquals("nuevo", File(maps, "tezonapa-cosolapa/$STREETS_FILE").readText())
    }

    @Test
    fun `sin archivos sueltos no hace nada`() {
        moveLooseMapsInto(maps, "tezonapa-cosolapa")

        assertTrue(!File(maps, "tezonapa-cosolapa").exists())
    }
}
