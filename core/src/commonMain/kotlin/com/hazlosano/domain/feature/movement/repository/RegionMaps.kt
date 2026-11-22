package com.hazlosano.domain.feature.movement.repository

import com.hazlosano.domain.feature.movement.model.MapRegion
import kotlinx.coroutines.flow.StateFlow

/**
 * El índice de regiones que se pueden bajar para usar el mapa sin señal.
 *
 * Funciona sin red: arranca con la última copia que se guardó (o la que trae el app) y [refresh] la
 * pone al día cuando hay señal. Así se suman regiones publicando el índice, sin otra versión del app.
 */
interface RegionCatalogRepository {
    val regions: StateFlow<List<MapRegion>>

    /** Pide el índice publicado. Sin red, o si llega mal, se queda con el que tenía. */
    suspend fun refresh()
}

/** Las descargas de cada región, cada una con su estado: sus calles y su relieve. */
interface OfflineRegionMaps {
    fun streets(region: MapRegion): OfflineMapRepository

    /** El relieve de la región; donde no se publicó, uno que no ofrece nada. */
    fun relief(region: MapRegion): OfflineMapRepository
}
