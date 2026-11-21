package com.hazlosano.data.movement.map

import android.util.Log
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

private const val TAG = "OfflineMap"
private const val BUFFER_BYTES = 64 * 1024

/** Un archivo del mapa: de dónde se baja, cuánto pesa lo publicado y dónde se guarda. */
data class MapFile(val url: String, val bytes: Long, val file: File) {

    internal val partial: File get() = File(file.parentFile, "${file.name}.part")

    /** `length()` da 0 si no existe; un archivo de otro tamaño es de otra versión y se vuelve a bajar. */
    internal val isSaved: Boolean get() = file.length() == bytes
}

/**
 * Baja enteros los [files] de un mapa y los guarda: uno el de la región, dos el relieve (sombras y
 * curvas). Cuenta como guardado sólo cuando están todos.
 *
 * **Nunca deja un archivo a medias donde el mapa lo buscaría.** Cada uno se baja a un `.part` al lado
 * y sólo se renombra cuando pesa exactamente lo publicado; si la señal se corta, el `.part` se borra.
 * Así, que cada archivo pese eso es lo mismo que «está guardado», y es lo que se mira al arrancar. Al
 * reintentar se baja sólo lo que falta.
 *
 * La descarga corre en [scope], que en el app vive lo que el proceso: salir de la pantalla de ajustes
 * no la corta.
 *
 * @param name qué mapa es, para el registro.
 */
class FileOfflineMapRepository(
    private val client: HttpClient,
    private val files: List<MapFile>,
    private val scope: CoroutineScope,
    private val name: String,
) : OfflineMapRepository {

    /** El mapa de la región: un solo archivo. */
    constructor(client: HttpClient, url: String, expectedBytes: Long, file: File, scope: CoroutineScope) :
        this(client, listOf(MapFile(url, expectedBytes, file)), scope, "mapa de la región")

    private val totalBytes = files.sumOf { it.bytes }

    private val mutableState = MutableStateFlow(if (isSaved()) OfflineMapState.Ready else OfflineMapState.Missing)
    override val state: StateFlow<OfflineMapState> = mutableState.asStateFlow()

    override fun download() {
        synchronized(this) {
            if (!mutableState.value.acceptsDownload) return
            mutableState.value = OfflineMapState.Downloading(0, totalBytes)
        }
        scope.launch {
            mutableState.value = try {
                fetchMissing()
                Log.i(TAG, "$name guardado: $totalBytes bytes")
                OfflineMapState.Ready
            } catch (e: CancellationException) {
                files.forEach { it.partial.delete() }
                throw e
            } catch (e: Exception) {
                // Sin red, un corte a la mitad o un archivo que no cuadra: para quien lo pidió es lo
                // mismo, y se puede reintentar.
                Log.w(TAG, "no se pudo bajar el $name", e)
                files.forEach { it.partial.delete() }
                OfflineMapState.Failed
            }
        }
    }

    override fun delete() {
        synchronized(this) {
            if (mutableState.value is OfflineMapState.Downloading) return
            files.forEach { it.file.delete() }
            mutableState.value = OfflineMapState.Missing
        }
    }

    private suspend fun fetchMissing() {
        var before = 0L
        for (mapFile in files) {
            if (!mapFile.isSaved) fetch(mapFile, before)
            before += mapFile.bytes
        }
    }

    /** Baja [mapFile]; [before] es lo que ya pesan los anteriores, para enseñar el avance del total. */
    private suspend fun fetch(mapFile: MapFile, before: Long) {
        val expected = mapFile.bytes
        mapFile.file.parentFile?.mkdirs()
        client.prepareGet(mapFile.url).execute { response ->
            if (!response.status.isSuccess()) throw IOException("el servidor respondió ${response.status}")
            val body = response.bodyAsChannel()
            mapFile.partial.outputStream().use { out ->
                val buffer = ByteArray(BUFFER_BYTES)
                var downloaded = 0L
                while (true) {
                    val read = body.readAvailable(buffer, 0, buffer.size)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    if (downloaded > expected) throw IOException("llegaron más de $expected bytes")
                    publishProgress(before + downloaded)
                }
            }
        }
        val saved = mapFile.partial.length()
        if (saved != expected) throw IOException("llegó incompleto: $saved de $expected bytes")
        mapFile.file.delete()
        if (!mapFile.partial.renameTo(mapFile.file)) throw IOException("no se pudo mover el archivo a ${mapFile.file.path}")
    }

    /** Un aviso por cada punto porcentual, no por cada pedazo: la pantalla no necesita más. */
    private fun publishProgress(downloaded: Long) {
        val progress = OfflineMapState.Downloading(downloaded, totalBytes)
        val shown = mutableState.value as? OfflineMapState.Downloading
        if (shown == null || shown.percent != progress.percent) mutableState.value = progress
    }

    private fun isSaved(): Boolean = files.all { it.isSaved }
}
