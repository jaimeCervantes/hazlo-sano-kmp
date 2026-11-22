package com.hazlosano.data.movement.map

import android.util.Log
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.repository.RegionCatalogRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

private const val TAG = "OfflineMap"

/**
 * El índice de regiones, con una copia en [cacheFile] para cuando no hay señal.
 *
 * Arranca con la copia guardada, o si no hay (o no se puede leer), con la que trae el app
 * ([bundled]): Ajustes nunca sale vacío, ni la primera vez sin red. [refresh] baja el publicado y, si
 * se puede leer y trae alguna región, lo guarda y lo usa; si no, se queda con el que tenía.
 */
class FileRegionCatalogRepository(
    private val client: HttpClient,
    private val url: String,
    private val cacheFile: File,
    bundled: () -> String,
) : RegionCatalogRepository {

    private val mutableRegions = MutableStateFlow(readCache() ?: parseRegionCatalog(bundled()))
    override val regions: StateFlow<List<MapRegion>> = mutableRegions.asStateFlow()

    override suspend fun refresh() {
        try {
            val json = withContext(Dispatchers.IO) {
                val response = client.get(url)
                if (!response.status.isSuccess()) throw IOException("el servidor respondió ${response.status}")
                response.bodyAsText()
            }
            val regions = parseRegionCatalog(json)
            if (regions.isEmpty()) throw IOException("el índice no trae ninguna región")
            withContext(Dispatchers.IO) { save(json) }
            mutableRegions.value = regions
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "no se pudo poner al día el índice de regiones", e)
        }
    }

    private fun readCache(): List<MapRegion>? = try {
        if (cacheFile.exists()) parseRegionCatalog(cacheFile.readText()).ifEmpty { null } else null
    } catch (e: Exception) {
        Log.w(TAG, "la copia del índice de regiones no se pudo leer", e)
        null
    }

    /** Escribe a un archivo al lado y lo renombra: una copia a medias nunca reemplaza a la buena. */
    private fun save(json: String) {
        cacheFile.parentFile?.mkdirs()
        val partial = File(cacheFile.parentFile, "${cacheFile.name}.part")
        partial.writeText(json)
        if (!partial.renameTo(cacheFile)) {
            cacheFile.delete()
            if (!partial.renameTo(cacheFile)) throw IOException("no se pudo guardar el índice en ${cacheFile.path}")
        }
    }
}
