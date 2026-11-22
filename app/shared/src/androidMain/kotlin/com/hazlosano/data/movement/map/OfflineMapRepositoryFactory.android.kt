package com.hazlosano.data.movement.map

import android.content.Context
import com.hazlosano.core.util.map.MapConstants
import com.hazlosano.data.movement.MovementServiceLocator
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.feature.movement.repository.RegionCatalogRepository
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** El índice que trae el app, para la primera vez y para cuando nunca hubo señal. */
internal const val BUNDLED_CATALOG_ASSET = "map/regiones.json"

/** La región que había antes del índice, cuyos archivos sueltos se mueven a su carpeta. */
internal const val FIRST_REGION_ID = "tezonapa-cosolapa"

private val downloadClient: HttpClient by lazy { HttpClient() }

/** Vive lo que el proceso, para que una descarga siga al salir de ajustes. */
private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** Uno solo por proceso: los ajustes lo ponen al día y el mapa lo lee. */
private val regionCatalog: RegionCatalogRepository by lazy {
    val context = MovementServiceLocator.requireContext()
    FileRegionCatalogRepository(
        client = downloadClient,
        url = MapConstants.REGION_CATALOG_URL,
        cacheFile = File(mapsDirectory(context), "regiones.json"),
        bundled = { context.assets.open(BUNDLED_CATALOG_ASSET).bufferedReader().use { it.readText() } },
    )
}

/** Uno solo por proceso: los ajustes piden la descarga y el mapa mira si ya terminó. */
private val regionMaps: OfflineRegionMaps by lazy {
    val mapsDir = mapsDirectory(MovementServiceLocator.requireContext())
    moveLooseMapsInto(mapsDir, FIRST_REGION_ID)
    FileOfflineRegionMaps(downloadClient, mapsDir, downloadScope)
}

actual fun regionCatalogRepository(): RegionCatalogRepository = regionCatalog

actual fun offlineRegionMaps(): OfflineRegionMaps = regionMaps

/** La carpeta de los mapas para usar sin señal: una carpeta por región, y la copia del índice. */
fun mapsDirectory(context: Context): File = File(context.filesDir, "maps")
