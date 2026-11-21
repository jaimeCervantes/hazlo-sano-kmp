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

private val downloadClient: HttpClient by lazy { HttpClient() }

/** Vive lo que el proceso, para que una descarga siga al salir de ajustes. */
private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/**
 * Uno solo por proceso: los ajustes piden la descarga y el mapa mira si ya terminó, y los dos tienen
 * que ver la misma.
 */
private val regionMap: OfflineMapRepository by lazy {
    FileOfflineMapRepository(
        client = downloadClient,
        url = MapConstants.REGION_MAP_URL,
        expectedBytes = MapConstants.REGION_MAP_BYTES,
        file = regionMapFile(MovementServiceLocator.requireContext()),
        scope = downloadScope,
    )
}

/** El relieve: las sombras del terreno y las curvas de nivel, en dos archivos que se bajan juntos. */
private val reliefMap: OfflineMapRepository by lazy {
    val context = MovementServiceLocator.requireContext()
    FileOfflineMapRepository(
        client = downloadClient,
        files = listOf(
            MapFile(MapConstants.RELIEF_MAP_URL, MapConstants.RELIEF_MAP_BYTES, reliefMapFile(context)),
            MapFile(MapConstants.CONTOURS_MAP_URL, MapConstants.CONTOURS_MAP_BYTES, contoursMapFile(context)),
        ),
        scope = downloadScope,
        name = "relieve",
    )
}

actual fun offlineMapRepository(): OfflineMapRepository = regionMap

actual fun reliefMapRepository(): OfflineMapRepository = reliefMap

/** Dónde queda guardado el mapa de la región. El mapa lo abre desde aquí. */
fun regionMapFile(context: Context): File = File(context.filesDir, "maps/region.pmtiles")

/** La altura del terreno, de la que MapLibre saca las sombras. */
fun reliefMapFile(context: Context): File = File(context.filesDir, "maps/relieve.pmtiles")

/** Las curvas de nivel, ya calculadas: MapLibre no las saca de la altura. */
fun contoursMapFile(context: Context): File = File(context.filesDir, "maps/curvas.pmtiles")
