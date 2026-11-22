package com.hazlosano.feature.movement.ui

import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.model.SavedRegion
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.model.boundingBox
import com.hazlosano.domain.feature.movement.model.regionFor
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.settings.MapStylePreference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** Qué estilo pide el mapa primero, y de qué región bajada salen sus archivos (ninguna: internet). */
data class MapChoice(val first: MapStyle, val regionId: String?)

/**
 * El estilo y la región con que empieza el mapa.
 *
 * La región es la bajada que contiene el punto que se mira ([SavedRegion.regionFor]); fuera de todas,
 * el mapa de internet, que sí tiene calles. El relieve se dibuja sobre su región: sólo si esa región lo
 * tiene bajado y se eligió.
 */
fun chooseMap(
    saved: List<SavedRegion>,
    latitude: Double?,
    longitude: Double?,
    preference: MapStylePreference,
): MapChoice {
    val region = saved.regionFor(latitude, longitude) ?: return MapChoice(MapStyle.ONLINE, regionId = null)
    val first = if (region.reliefSaved && preference == MapStylePreference.RELIEF) MapStyle.RELIEF else MapStyle.REGION
    return MapChoice(first, region.id)
}

/**
 * El punto que el mapa mira: el centro del recorrido cuando se encuadra uno (el detalle de una salida),
 * y si no, dónde está la persona. `null` mientras el GPS no contesta.
 */
fun mapFocus(path: List<UserLocation>, fitPathInView: Boolean, userLocation: UserLocation?): Pair<Double, Double>? {
    val framed = if (fitPathInView) path.boundingBox() else null
    return when {
        framed != null -> framed.centerLatitude to framed.centerLongitude
        userLocation != null -> userLocation.latitude to userLocation.longitude
        else -> null
    }
}

/** Las regiones con sus calles bajadas, en el orden del índice, y si tienen su relieve. */
@OptIn(ExperimentalCoroutinesApi::class)
fun OfflineRegionMaps.savedRegions(regions: Flow<List<MapRegion>>): Flow<List<SavedRegion>> =
    regions.flatMapLatest { catalog ->
        if (catalog.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                catalog.map { region ->
                    combine(streets(region).state, relief(region).state) { streets, relief ->
                        SavedRegion(region.id, region.bounds, relief == OfflineMapState.Ready)
                            .takeIf { streets == OfflineMapState.Ready }
                    }
                },
            ) { saved -> saved.filterNotNull() }
        }
    }
