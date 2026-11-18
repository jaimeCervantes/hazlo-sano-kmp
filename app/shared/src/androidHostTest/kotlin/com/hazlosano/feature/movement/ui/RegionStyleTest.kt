package com.hazlosano.feature.movement.ui

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
 * `features/mapa_sin_senal.feature`, slice 3: el estilo del mapa de la región sólo pide lo que hay en
 * el teléfono. Sin señal, una fuente o un ícono que no esté en los assets no se puede ir a buscar.
 */
@RunWith(RobolectricTestRunner::class)
class RegionStyleTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val json = regionStyleJson(app.assets, "/data/user/0/com.hazlosano/files/maps/region.pmtiles")
    private val style = Json.parseToJsonElement(json).jsonObject

    @Test
    fun `apunta al archivo de la region guardado en el telefono`() {
        val source = style.getValue("sources").jsonObject.getValue("protomaps").jsonObject

        assertEquals(
            "pmtiles://file:///data/user/0/com.hazlosano/files/maps/region.pmtiles",
            source.getValue("url").jsonPrimitive.content,
        )
        assertFalse(json.contains(REGION_FILE_PLACEHOLDER), "quedó el marcador sin reemplazar")
    }

    @Test
    fun `cada fuente que piden las etiquetas esta en los assets`() {
        val glyphs = style.getValue("glyphs").jsonPrimitive.content
        assertTrue(glyphs.startsWith("asset://"), "las fuentes se piden fuera del teléfono: $glyphs")

        val stacks = style.getValue("layers").jsonArray
            .mapNotNull { it.jsonObject["layout"]?.jsonObject?.get("text-font") }
            .flatMap { fontStacks(it) }
            .toSet()

        assertTrue(stacks.isNotEmpty(), "el estilo no tiene etiquetas")
        stacks.forEach { stack ->
            listOf("0-255", "256-511", "8192-8447").forEach { range ->
                val asset = glyphs.removePrefix("asset://")
                    .replace("{fontstack}", stack)
                    .replace("{range}", range)
                app.assets.open(asset).close()
            }
        }
    }

    @Test
    fun `no pide iconos porque no hay sprite`() {
        assertFalse(style.containsKey("sprite"))
        listOf("icon-image", "fill-pattern", "line-pattern").forEach { property ->
            assertFalse(json.contains("\"$property\""), "una capa usa $property")
        }
    }

    @Test
    fun `todas las capas salen del archivo de la region`() {
        val sources = style.getValue("layers").jsonArray
            .mapNotNull { it.jsonObject["source"]?.jsonPrimitive?.content }
            .toSet()

        assertEquals(setOf("protomaps"), sources)
    }

    /**
     * Las fuentes de `text-font`: o una lista literal de nombres, o una expresión que las elige según
     * el idioma. En los dos casos son las listas de puros textos que aparezcan dentro.
     */
    private fun fontStacks(value: JsonElement): List<String> = when (value) {
        is JsonArray -> if (value.isNotEmpty() && value.all { it is JsonPrimitive && it.isString }) {
            if (value.first().jsonPrimitive.content in EXPRESSION_OPERATORS) emptyList()
            else listOf(value.joinToString(",") { it.jsonPrimitive.content })
        } else {
            value.flatMap { fontStacks(it) }
        }
        is JsonObject -> value.values.flatMap { fontStacks(it) }
        else -> emptyList()
    }

    private companion object {
        val EXPRESSION_OPERATORS = setOf("literal", "get", "case", "step", "coalesce", "match", "has", "==")
    }
}
