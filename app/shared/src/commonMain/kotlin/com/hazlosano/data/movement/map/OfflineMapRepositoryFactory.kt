package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.feature.movement.repository.RegionCatalogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * El índice de regiones de esta plataforma. Sólo Android dibuja mapa, así que es la única que lo lee;
 * las demás devuelven [NoRegionCatalog].
 */
expect fun regionCatalogRepository(): RegionCatalogRepository

/** Las descargas de cada región. Como el índice, sólo en Android; las demás, [UnavailableRegionMaps]. */
expect fun offlineRegionMaps(): OfflineRegionMaps

/** Donde no hay mapa: un índice sin regiones, y los ajustes esconden la sección. */
object NoRegionCatalog : RegionCatalogRepository {
    override val regions: StateFlow<List<MapRegion>> = MutableStateFlow(emptyList<MapRegion>()).asStateFlow()

    override suspend fun refresh(): Unit = Unit
}

/** Donde no hay mapa, o una región sin relieve publicado: nada que bajar ni que borrar. */
object UnavailableOfflineMap : OfflineMapRepository {
    override val state: StateFlow<OfflineMapState> =
        MutableStateFlow<OfflineMapState>(OfflineMapState.Unavailable).asStateFlow()

    override fun download(): Unit = Unit

    override fun delete(): Unit = Unit
}

/** Donde no hay mapa: ninguna región se puede bajar. */
object UnavailableRegionMaps : OfflineRegionMaps {
    override fun streets(region: MapRegion): OfflineMapRepository = UnavailableOfflineMap

    override fun relief(region: MapRegion): OfflineMapRepository = UnavailableOfflineMap
}
