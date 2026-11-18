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
     * El mapa de la región para usar sin señal: un PMTiles recortado del mapa de OpenStreetMap que
     * publica Protomaps, puesto como *release* de `HazloSano-MapStyles`. Al publicar otro, cambian los
     * dos valores juntos; el tamaño es lo que comprueba que llegó entero.
     */
    const val REGION_MAP_URL =
        "https://github.com/jaimeCervantes/HazloSano-MapStyles/releases/download/mapa-region-20261117/region.pmtiles"

    const val REGION_MAP_BYTES: Long = 14_296_342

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
