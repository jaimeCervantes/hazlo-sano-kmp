package com.hazlosano.feature.movement.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * `features/mapa_sin_senal.feature`, slice 5: el estilo de relieve es el de la región con las sombras
 * y las curvas encima, y sólo pide lo que hay en el teléfono.
 */
@RunWith(RobolectricTestRunner::class)
class ReliefStyleTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val json = reliefStyleJson(
        app.assets,
        regionPath = "$MAPS/region.pmtiles",
        reliefPath = "$MAPS/relieve.pmtiles",
        contoursPath = "$MAPS/curvas.pmtiles",
    )
    private val style = Json.parseToJsonElement(json).jsonObject
    private val layers: List<JsonObject> = style.getValue("layers").jsonArray.map { it.jsonObject }
    private val ids: List<String> = layers.map { it.getValue("id").jsonPrimitive.content }

    private fun layer(id: String): JsonObject = layers.first { it.getValue("id").jsonPrimitive.content == id }

    @Test
    fun `apunta a los tres archivos guardados en el telefono`() {
        val sources = style.getValue("sources").jsonObject
        val urls = sources.mapValues { (_, source) -> source.jsonObject.getValue("url").jsonPrimitive.content }

        assertEquals(
            mapOf(
                "protomaps" to "pmtiles://file://$MAPS/region.pmtiles",
                "relief" to "pmtiles://file://$MAPS/relieve.pmtiles",
                "contours" to "pmtiles://file://$MAPS/curvas.pmtiles",
            ),
            urls,
        )
        assertFalse(json.contains("{{"), "quedó un marcador sin reemplazar")
    }

    @Test
    fun `la altura se lee como la publica mapterhorn`() {
        val relief = style.getValue("sources").jsonObject.getValue("relief").jsonObject

        assertEquals("raster-dem", relief.getValue("type").jsonPrimitive.content)
        assertEquals("terrarium", relief.getValue("encoding").jsonPrimitive.content)
        assertEquals(512, relief.getValue("tileSize").jsonPrimitive.int)
    }

    @Test
    fun `conserva todas las capas de la region y en su orden`() {
        val region = Json.parseToJsonElement(regionStyleJson(app.assets, "$MAPS/region.pmtiles")).jsonObject
            .getValue("layers").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.content }

        assertEquals(region, ids.filterNot { it in RELIEF_LAYERS })
    }

    @Test
    fun `las sombras y las curvas van encima del agua y debajo de calles y edificios`() {
        val terrain = listOf("relief_hillshade", "contours_minor", "contours_index").map(ids::indexOf)

        assertEquals(terrain.sorted(), terrain, "las capas del relieve cambiaron de orden")
        assertTrue(terrain.first() > ids.indexOf("water_river"), "el relieve quedó debajo del agua")
        assertTrue(terrain.last() < ids.indexOf("buildings"), "el relieve tapa los edificios")
        assertTrue(terrain.last() < ids.indexOf("roads_minor"), "el relieve tapa las calles")
    }

    @Test
    fun `las alturas de las curvas van debajo de todas las demas etiquetas`() {
        val label = ids.indexOf("contours_label")
        val otherLabels = layers.withIndex()
            .filter { (_, layer) -> layer.getValue("type").jsonPrimitive.content == "symbol" }
            .map { it.index }
            .filter { it != label }

        assertTrue(otherLabels.all { it > label }, "una etiqueta quedó debajo de las alturas")
    }

    // A zoom 12 las de cada 20 m serían una mancha; las de cada 100 m dan la forma del cerro.
    @Test
    fun `que curvas se ven segun el zoom`() {
        assertEquals(12, layer("contours_index").getValue("minzoom").jsonPrimitive.int)
        assertEquals(14, layer("contours_minor").getValue("minzoom").jsonPrimitive.int)
        assertEquals(14, layer("contours_label").getValue("minzoom").jsonPrimitive.int)
        assertEquals("[\"==\",[\"%\",[\"get\",\"ele\"],100],0]", layer("contours_index").getValue("filter").toString())
        assertEquals("[\"!=\",[\"%\",[\"get\",\"ele\"],100],0]", layer("contours_minor").getValue("filter").toString())
    }

    @Test
    fun `la fuente de las alturas esta en los assets`() {
        val glyphs = style.getValue("glyphs").jsonPrimitive.content.removePrefix("asset://")
        val font = layer("contours_label").getValue("layout").jsonObject.getValue("text-font").jsonArray
            .joinToString(",") { it.jsonPrimitive.content }

        listOf("0-255", "8192-8447").forEach { range ->
            app.assets.open(glyphs.replace("{fontstack}", font).replace("{range}", range)).close()
        }
    }

    private companion object {
        const val MAPS = "/data/user/0/com.hazlosano/files/maps"
        val RELIEF_LAYERS = setOf("relief_hillshade", "contours_minor", "contours_index", "contours_label")
    }
}
