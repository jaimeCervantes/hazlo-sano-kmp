package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.model.GeoBounds
import com.hazlosano.domain.feature.movement.model.MapPack
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.RemoteMapFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Con qué nombre se guarda cada archivo en `maps/<región>/`. El estilo los busca así. */
const val STREETS_FILE = "region.pmtiles"
const val RELIEF_FILE = "relieve.pmtiles"
const val CONTOURS_FILE = "curvas.pmtiles"

/**
 * Lee el índice de regiones (`regiones.json`):
 *
 * ```json
 * { "version": 1, "regions": [ { "id": "tezonapa-cosolapa", "name": "Tezonapa y Cosolapa",
 *   "bounds": [oeste, sur, este, norte],
 *   "streets": { "url": "https://…/region.pmtiles", "bytes": 14296342 },
 *   "relief": { "url": "…", "bytes": … }, "contours": { "url": "…", "bytes": … } } ] }
 * ```
 *
 * El relieve es opcional y va completo o no va: altura y curvas juntas. **Una región que no cuadra se
 * salta**, no tumba el índice entero: un id que no sirve de nombre de carpeta (el índice viene de
 * internet y el id decide dónde se escribe en el teléfono), un enlace que no es https, un tamaño que
 * no es positivo o una caja al revés. Un JSON que no se puede leer sí lanza: quien lo pidió se queda
 * con el índice que tenía.
 */
fun parseRegionCatalog(json: String): List<MapRegion> =
    catalogJson.decodeFromString<CatalogDto>(json).regions.mapNotNull { it.toRegionOrNull() }

private val catalogJson = Json { ignoreUnknownKeys = true }

/** Minúsculas, números y guiones: sirve de nombre de carpeta en cualquier sistema. */
private val SAFE_ID = Regex("^[a-z0-9][a-z0-9-]{0,63}$")

@Serializable
private class CatalogDto(val regions: List<RegionDto> = emptyList())

@Serializable
private class RegionDto(
    val id: String,
    val name: String,
    val bounds: List<Double>,
    val streets: FileDto,
    val relief: FileDto? = null,
    val contours: FileDto? = null,
)

@Serializable
private class FileDto(val url: String, val bytes: Long)

private fun RegionDto.toRegionOrNull(): MapRegion? {
    if (!SAFE_ID.matches(id) || name.isBlank() || bounds.size != 4) return null
    val (west, south, east, north) = bounds
    if (west >= east || south >= north) return null
    val streetsFile = streets.toFileOrNull(STREETS_FILE) ?: return null
    val reliefFile = relief?.toFileOrNull(RELIEF_FILE)
    val contoursFile = contours?.toFileOrNull(CONTOURS_FILE)
    return MapRegion(
        id = id,
        name = name.trim(),
        bounds = GeoBounds(minLatitude = south, minLongitude = west, maxLatitude = north, maxLongitude = east),
        streets = MapPack(listOf(streetsFile)),
        relief = if (reliefFile != null && contoursFile != null) MapPack(listOf(reliefFile, contoursFile)) else null,
    )
}

private fun FileDto.toFileOrNull(name: String): RemoteMapFile? =
    if (url.startsWith("https://") && bytes > 0) RemoteMapFile(name, url, bytes) else null
