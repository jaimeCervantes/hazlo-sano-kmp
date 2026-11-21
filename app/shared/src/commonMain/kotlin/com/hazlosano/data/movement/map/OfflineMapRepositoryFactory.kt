package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * El mapa para usar sin señal de esta plataforma. Sólo Android dibuja mapa, así que es la única que
 * baja el archivo; las demás devuelven [UnavailableOfflineMap].
 */
expect fun offlineMapRepository(): OfflineMapRepository

/** El relieve, que se dibuja sobre el mapa de la región. Como [offlineMapRepository], sólo en Android. */
expect fun reliefMapRepository(): OfflineMapRepository

/** Donde no hay mapa: nada que bajar ni que borrar, y los ajustes esconden la sección. */
object UnavailableOfflineMap : OfflineMapRepository {
    override val state: StateFlow<OfflineMapState> =
        MutableStateFlow<OfflineMapState>(OfflineMapState.Unavailable).asStateFlow()

    override fun download(): Unit = Unit

    override fun delete(): Unit = Unit
}
