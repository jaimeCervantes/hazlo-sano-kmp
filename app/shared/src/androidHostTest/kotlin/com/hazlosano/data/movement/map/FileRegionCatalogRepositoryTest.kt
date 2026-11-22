package com.hazlosano.data.movement.map

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** `features/mapa_sin_senal.feature`, slice 4: el índice de regiones, con red y sin ella. */
@RunWith(RobolectricTestRunner::class)
class FileRegionCatalogRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val cache: File get() = File(folder.root, "maps/regiones.json")

    private fun catalog(vararg ids: String): String = """{ "version": 1, "regions": [ ${
        ids.joinToString(",") { id ->
            """{ "id": "$id", "name": "$id", "bounds": [-97.1, 18.1, -96.2, 19.0],
                "streets": { "url": "https://example.test/$id.pmtiles", "bytes": 1000 } }"""
        }
    } ] }"""

    private fun repository(handler: MockRequestHandler = { respond(catalog("tezonapa-cosolapa", "orizaba-perote-xalapa")) }) =
        FileRegionCatalogRepository(HttpClient(MockEngine(handler)), URL, cache, bundled = { catalog("tezonapa-cosolapa") })

    private fun FileRegionCatalogRepository.ids(): List<String> = regions.value.map { it.id }

    @Test
    fun `sin copia guardada empieza con el que trae el app`() {
        assertEquals(listOf("tezonapa-cosolapa"), repository().ids())
    }

    @Test
    fun `con copia guardada empieza con ella`() {
        cache.parentFile!!.mkdirs()
        cache.writeText(catalog("orizaba-perote-xalapa"))

        assertEquals(listOf("orizaba-perote-xalapa"), repository().ids())
    }

    @Test
    fun `una copia que no se puede leer cuenta como sin copia`() {
        cache.parentFile!!.mkdirs()
        cache.writeText("{ a medias")

        assertEquals(listOf("tezonapa-cosolapa"), repository().ids())
    }

    @Test
    fun `al ponerse al dia usa el publicado y lo guarda para sin red`() {
        val repository = repository()

        runBlocking { repository.refresh() }

        assertEquals(listOf("tezonapa-cosolapa", "orizaba-perote-xalapa"), repository.ids())
        assertEquals(listOf("tezonapa-cosolapa", "orizaba-perote-xalapa"), repository { error("sin red") }.ids())
        assertFalse(File(folder.root, "maps/regiones.json.part").exists(), "quedó el .part")
    }

    @Test
    fun `sin red o si llega mal se queda con el que tenia`() {
        val cases = listOf<Pair<String, MockRequestHandler>>(
            "sin red" to { throw java.io.IOException("sin red") },
            "el servidor no lo tiene" to { respond("no está", HttpStatusCode.NotFound) },
            "llega algo que no es el índice" to { respond("<html>portal del wifi</html>") },
            "llega sin regiones" to { respond(catalog()) },
        )

        for ((reason, handler) in cases) {
            val repository = repository(handler)

            runBlocking { repository.refresh() }

            assertEquals(listOf("tezonapa-cosolapa"), repository.ids(), reason)
            assertFalse(cache.exists(), "$reason: guardó algo")
        }
    }

    private companion object {
        const val URL = "https://example.test/regiones.json"
    }
}
