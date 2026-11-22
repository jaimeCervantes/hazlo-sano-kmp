package com.hazlosano.domain.feature.movement.model

/**
 * Una región ya recortada que se puede bajar para usar el mapa sin señal: sus calles y, si las tiene
 * publicadas, el relieve. Salen del índice de regiones (`regiones.json` en `HazloSano-MapStyles`).
 *
 * @param id estable y seguro como nombre de carpeta: los archivos se guardan en `maps/<id>/`.
 */
data class MapRegion(
    val id: String,
    val name: String,
    val bounds: GeoBounds,
    val streets: MapPack,
    val relief: MapPack?,
)

/** Lo que se baja de una vez: un archivo para las calles, dos para el relieve (altura y curvas). */
data class MapPack(val files: List<RemoteMapFile>) {
    val bytes: Long get() = files.sumOf { it.bytes }
}

/** Un archivo publicado: con qué nombre se guarda, de dónde se baja y cuánto pesa exactamente. */
data class RemoteMapFile(val name: String, val url: String, val bytes: Long)

/** Lo que el mapa necesita saber de una región bajada para decidir si la usa. */
data class SavedRegion(val id: String, val bounds: GeoBounds, val reliefSaved: Boolean)

/** Si el punto cae dentro, orillas incluidas. Como [GeoBounds], sin cruzar el antimeridiano. */
fun GeoBounds.contains(latitude: Double, longitude: Double): Boolean =
    latitude in minLatitude..maxLatitude && longitude in minLongitude..maxLongitude

/**
 * La región bajada que el mapa usa para dónde se está mirando.
 *
 * Con un punto, la primera que lo contiene, en el orden del índice; si ninguna, ninguna: fuera de las
 * regiones bajadas el mapa vuelve al de internet, que sí tiene calles. Sin punto todavía (el GPS no ha
 * contestado), la primera bajada: lo más probable es estar en la zona que se bajó.
 */
fun List<SavedRegion>.regionFor(latitude: Double?, longitude: Double?): SavedRegion? =
    if (latitude == null || longitude == null) {
        firstOrNull()
    } else {
        firstOrNull { it.bounds.contains(latitude, longitude) }
    }
