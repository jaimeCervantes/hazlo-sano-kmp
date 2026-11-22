package com.hazlosano.core.util.map

/**
 * Map style URLs. Hosted remotely because MapLibre's offline (C++) engine requires HTTP URLs and
 * cannot resolve `asset://`.
 */
object MapConstants {
    const val OSM_STYLE_URL =
        "https://raw.githubusercontent.com/jaimeCervantes/HazloSano-MapStyles/refs/heads/main/osm_style.json"

    const val SATELLITE_STYLE_URL =
        "https://raw.githubusercontent.com/jaimeCervantes/HazloSano-MapStyles/refs/heads/main/sat_style.json"

    /**
     * El índice de las regiones que se pueden bajar para usar sin señal: de cada una, sus calles (un
     * PMTiles recortado del mapa de Protomaps) y su relieve (altura de Mapterhorn y curvas de nivel),
     * puestos como *releases* de `HazloSano-MapStyles`. Sumar una región es publicarla y añadirla
     * aquí, sin otra versión del app. Cómo se arma, en `docs/features/mapa-sin-senal.md`, slice 4.
     */
    const val REGION_CATALOG_URL =
        "https://raw.githubusercontent.com/jaimeCervantes/HazloSano-MapStyles/refs/heads/main/regiones.json"

    /**
     * El estilo de respaldo, para cuando el de internet no carga: sólo un fondo liso, del tono de la
     * tierra en el de calles para que el recorrido, la ruta y el punto propio se lean igual encima.
     * Va escrito aquí y no en un archivo para que nunca dependa de la red ni de leer nada.
     */
    const val FALLBACK_STYLE_JSON = """
        {
          "version": 8,
          "name": "Hazlo Sano sin señal",
          "sources": {},
          "layers": [
            { "id": "fondo", "type": "background", "paint": { "background-color": "#F2EFE9" } }
          ]
        }
    """
}
