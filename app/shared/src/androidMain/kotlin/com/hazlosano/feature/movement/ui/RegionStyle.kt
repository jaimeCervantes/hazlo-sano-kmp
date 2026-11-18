package com.hazlosano.feature.movement.ui

import android.content.res.AssetManager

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
