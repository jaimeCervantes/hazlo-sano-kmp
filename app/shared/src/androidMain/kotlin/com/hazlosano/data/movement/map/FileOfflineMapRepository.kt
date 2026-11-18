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

/**
 * Baja el mapa de la región entero a [file] y lo guarda.
 *
 * **Nunca deja un archivo a medias donde el mapa lo buscaría.** Baja a un `.part` al lado y sólo lo
 * renombra cuando pesa exactamente [expectedBytes]; si la señal se corta, el `.part` se borra. Así,
 * que [file] pese eso es lo mismo que «está guardado», y es lo que se mira al arrancar.
 *
 * La descarga corre en [scope], que en el app vive lo que el proceso: salir de la pantalla de ajustes
 * no la corta.
 */
class FileOfflineMapRepository(
    private val client: HttpClient,
    private val url: String,
    private val expectedBytes: Long,
    private val file: File,
    private val scope: CoroutineScope,
) : OfflineMapRepository {

    private val partial = File(file.parentFile, "${file.name}.part")

    private val mutableState = MutableStateFlow(if (isSaved()) OfflineMapState.Ready else OfflineMapState.Missing)
    override val state: StateFlow<OfflineMapState> = mutableState.asStateFlow()

    override fun download() {
        synchronized(this) {
            if (!mutableState.value.acceptsDownload) return
            mutableState.value = OfflineMapState.Downloading(0, expectedBytes)
        }
        scope.launch {
            mutableState.value = try {
                fetch()
                Log.i(TAG, "mapa de la región guardado: $expectedBytes bytes")
                OfflineMapState.Ready
            } catch (e: CancellationException) {
                partial.delete()
                throw e
            } catch (e: Exception) {
                // Sin red, un corte a la mitad o un archivo que no cuadra: para quien lo pidió es lo
                // mismo, y se puede reintentar.
                Log.w(TAG, "no se pudo bajar el mapa de la región", e)
                partial.delete()
                OfflineMapState.Failed
            }
        }
    }

    override fun delete() {
        synchronized(this) {
            if (mutableState.value is OfflineMapState.Downloading) return
            file.delete()
            mutableState.value = OfflineMapState.Missing
        }
    }

    private suspend fun fetch() {
        file.parentFile?.mkdirs()
        client.prepareGet(url).execute { response ->
            if (!response.status.isSuccess()) throw IOException("el servidor respondió ${response.status}")
            val body = response.bodyAsChannel()
            partial.outputStream().use { out ->
                val buffer = ByteArray(BUFFER_BYTES)
                var downloaded = 0L
                while (true) {
                    val read = body.readAvailable(buffer, 0, buffer.size)
                    if (read == -1) break
                    out.write(buffer, 0, read)
                    downloaded += read
                    if (downloaded > expectedBytes) throw IOException("llegaron más de $expectedBytes bytes")
                    publishProgress(downloaded)
                }
            }
        }
        val saved = partial.length()
        if (saved != expectedBytes) throw IOException("llegó incompleto: $saved de $expectedBytes bytes")
        file.delete()
        if (!partial.renameTo(file)) throw IOException("no se pudo mover el archivo a ${file.path}")
    }

    /** Un aviso por cada punto porcentual, no por cada pedazo: la pantalla no necesita más. */
    private fun publishProgress(downloaded: Long) {
        val progress = OfflineMapState.Downloading(downloaded, expectedBytes)
        val shown = mutableState.value as? OfflineMapState.Downloading
        if (shown == null || shown.percent != progress.percent) mutableState.value = progress
    }

    /** `length()` da 0 si no existe; un archivo de otro tamaño es de otra versión y se vuelve a bajar. */
    private fun isSaved(): Boolean = file.length() == expectedBytes
}
