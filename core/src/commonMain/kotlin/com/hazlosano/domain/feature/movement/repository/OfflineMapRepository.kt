package com.hazlosano.domain.feature.movement.repository

import com.hazlosano.domain.feature.movement.model.OfflineMapState
import kotlinx.coroutines.flow.StateFlow

/**
 * El mapa para usar sin señal: un archivo que se baja entero, con señal, y se queda guardado en el
 * teléfono.
 *
 * La descarga no depende de la pantalla que la pidió: sigue aunque se salga de ella.
 */
interface OfflineMapRepository {
    val state: StateFlow<OfflineMapState>

    /** Empieza a bajarlo. No hace nada si ya se está bajando o ya está guardado. */
    fun download()

    /** Lo borra del teléfono. No hace nada mientras se baja. */
    fun delete()
}
