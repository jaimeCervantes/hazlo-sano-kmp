package com.hazlosano.feature.movement.ui

import android.content.res.AssetManager
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * El estilo del mapa de la región, en los assets del app. Sale de `@protomaps/basemaps` (sabor
 * «light», nombres en español) sin las capas que piden íconos; cómo se regenera está en
 * `docs/features/mapa-sin-senal.md`, slice 3.
 */
internal const val REGION_STYLE_ASSET = "map/region_style.json"

/** En el asset, el lugar del archivo de la región, que sólo se sabe en el teléfono. */
internal const val REGION_FILE_PLACEHOLDER = "{{REGION_FILE_URL}}"

/**
 * El estilo listo para MapLibre, apuntando al archivo de la región en [regionPath], una ruta
 * absoluta del teléfono (`/data/user/0/…`).
 *
 * MapLibre lee el PMTiles por pedazos desde una ruta del teléfono (`pmtiles://file:///…`); desde los
 * assets no puede, por eso el archivo se baja y el estilo se completa aquí. Las fuentes de las
 * etiquetas sí salen de los assets (`asset://map/fonts/…`): se leen enteras.
 */
internal fun regionStyleJson(assets: AssetManager, regionPath: String): String =
    assets.open(REGION_STYLE_ASSET).bufferedReader().use { it.readText() }
        .replace(REGION_FILE_PLACEHOLDER, "file://$regionPath")

/**
 * Lo que el relieve añade al estilo de la región: sus dos fuentes y sus capas, en `terrain` (sombras y
 * curvas) y `labels` (las alturas de las curvas). Ver `docs/features/mapa-sin-senal.md`, slice 5.
 */
internal const val RELIEF_LAYERS_ASSET = "map/relief_layers.json"

internal const val RELIEF_FILE_PLACEHOLDER = "{{RELIEF_FILE_URL}}"

internal const val CONTOURS_FILE_PLACEHOLDER = "{{CONTOURS_FILE_URL}}"

/**
 * El estilo de la región con el relieve encima, apuntando a los tres archivos guardados.
 *
 * Las sombras y las curvas van justo encima del agua, debajo de calles y edificios: el relieve es
 * fondo y no debe tapar el camino. Las alturas de las curvas van debajo de todas las demás
 * etiquetas, que ganan si chocan. Se insertan aquí, y no en una copia entera del estilo, para que al
 * regenerar el de la región el relieve no se quede con una copia vieja.
 */
internal fun reliefStyleJson(assets: AssetManager, regionPath: String, reliefPath: String, contoursPath: String): String {
    val style = Json.parseToJsonElement(regionStyleJson(assets, regionPath)).jsonObject
    val relief = Json.parseToJsonElement(
        assets.open(RELIEF_LAYERS_ASSET).bufferedReader().use { it.readText() }
            .replace(RELIEF_FILE_PLACEHOLDER, "file://$reliefPath")
            .replace(CONTOURS_FILE_PLACEHOLDER, "file://$contoursPath"),
    ).jsonObject

    val layers = style.getValue("layers").jsonArray.toMutableList()
    val firstLabel = layers.indexOfFirst { it.layerType == "symbol" }
    check(firstLabel >= 0) { "el estilo de la región no tiene etiquetas" }
    layers.addAll(firstLabel, relief.getValue("labels").jsonArray)
    val aboveWater = layers.indexOfLast { it.layerId.startsWith("water") && it.layerType != "symbol" } + 1
    check(aboveWater > 0) { "el estilo de la región no tiene capa de agua" }
    layers.addAll(aboveWater, relief.getValue("terrain").jsonArray)

    val sources = JsonObject(style.getValue("sources").jsonObject + relief.getValue("sources").jsonObject)
    return JsonObject(style + mapOf("sources" to sources, "layers" to JsonArray(layers))).toString()
}

private val JsonElement.layerId: String get() = jsonObject.getValue("id").jsonPrimitive.content

private val JsonElement.layerType: String get() = jsonObject.getValue("type").jsonPrimitive.content
