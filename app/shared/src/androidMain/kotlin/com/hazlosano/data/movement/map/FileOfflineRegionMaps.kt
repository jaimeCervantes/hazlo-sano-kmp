package com.hazlosano.data.movement.map

import android.util.Log
import com.hazlosano.domain.feature.movement.model.MapPack
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import java.io.File

private const val TAG = "OfflineMap"

/**
 * Las descargas de cada región, en `maps/<id>/` dentro de [mapsDir]: una por paquete y por versión
 * publicada, que los ajustes y el mapa comparten (los dos tienen que ver la misma descarga).
 */
class FileOfflineRegionMaps(
    private val client: HttpClient,
    private val mapsDir: File,
    private val scope: CoroutineScope,
) : OfflineRegionMaps {

    /** Por paquete: si el índice publica otra versión, cambian sus archivos y es otra descarga. */
    private val downloads = mutableMapOf<Pair<String, MapPack>, OfflineMapRepository>()

    override fun streets(region: MapRegion): OfflineMapRepository = download(region, region.streets, "mapa de ${region.name}")

    override fun relief(region: MapRegion): OfflineMapRepository =
        region.relief?.let { download(region, it, "relieve de ${region.name}") } ?: UnavailableOfflineMap

    private fun download(region: MapRegion, pack: MapPack, name: String): OfflineMapRepository = synchronized(downloads) {
        downloads.getOrPut(region.id to pack) {
            val dir = regionDirectory(mapsDir, region.id)
            FileOfflineMapRepository(client, pack.files.map { MapFile(it.url, it.bytes, File(dir, it.name)) }, scope, name)
        }
    }
}

/** Dónde quedan los archivos de una región. El mapa los abre desde aquí. */
fun regionDirectory(mapsDir: File, regionId: String): File = File(mapsDir, regionId)

/**
 * Antes del índice había una sola región, con sus archivos sueltos en `maps/`. Se mueven a la carpeta
 * de [regionId], la región que eran, para no volver a bajar lo que ya está en el teléfono. Si ya hay
 * uno en la carpeta nueva, el viejo sobra y se borra.
 */
fun moveLooseMapsInto(mapsDir: File, regionId: String) {
    val dir = regionDirectory(mapsDir, regionId)
    listOf(STREETS_FILE, RELIEF_FILE, CONTOURS_FILE).forEach { name ->
        val loose = File(mapsDir, name)
        if (!loose.exists()) return@forEach
        val target = File(dir, name)
        dir.mkdirs()
        if (target.exists() || !loose.renameTo(target)) {
            loose.delete()
        } else {
            Log.i(TAG, "$name pasó a ${dir.name}/")
        }
    }
}
