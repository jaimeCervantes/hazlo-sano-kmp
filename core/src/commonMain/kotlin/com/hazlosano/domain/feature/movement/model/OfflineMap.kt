package com.hazlosano.domain.feature.movement.model

/** En qué punto está el mapa para usar sin señal. */
sealed interface OfflineMapState {

    /**
     * Si tiene sentido empezar a bajarlo: sin bajar o tras una descarga fallida. No mientras ya baja
     * (serían dos descargas al mismo archivo), ni guardado, ni donde no hay mapa.
     */
    val acceptsDownload: Boolean
        get() = this == Missing || this == Failed

    /** Esta plataforma no dibuja mapa, así que no hay nada que bajar. */
    data object Unavailable : OfflineMapState

    data object Missing : OfflineMapState

    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : OfflineMapState {
        /** De 0 a 100. */
        val percent: Int
            get() = if (totalBytes <= 0) 0 else (downloadedBytes * 100 / totalBytes).toInt().coerceIn(0, 100)
    }

    data object Ready : OfflineMapState

    /** La última descarga no terminó: sin señal, o el archivo llegó incompleto. Se puede reintentar. */
    data object Failed : OfflineMapState
}
