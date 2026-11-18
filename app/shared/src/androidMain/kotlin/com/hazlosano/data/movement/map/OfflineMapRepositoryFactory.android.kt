package com.hazlosano.data.movement.map

import android.content.Context
import com.hazlosano.core.util.map.MapConstants
import com.hazlosano.data.movement.MovementServiceLocator
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * Uno solo por proceso: los ajustes piden la descarga y el mapa mira si ya terminó, y los dos tienen
 * que ver la misma. Su alcance vive lo que el proceso para que la descarga siga al salir de ajustes.
 */
private val regionMap: OfflineMapRepository by lazy {
    FileOfflineMapRepository(
        client = HttpClient(),
        url = MapConstants.REGION_MAP_URL,
        expectedBytes = MapConstants.REGION_MAP_BYTES,
        file = regionMapFile(MovementServiceLocator.requireContext()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    )
}

actual fun offlineMapRepository(): OfflineMapRepository = regionMap

/** Dónde queda guardado el mapa de la región. El mapa lo abre desde aquí. */
fun regionMapFile(context: Context): File = File(context.filesDir, "maps/region.pmtiles")
