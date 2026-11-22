package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.model.OfflineMapState
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

/** `features/mapa_sin_senal.feature`, slices 3 y 5: bajar el mapa de la región, o su relieve, y guardarlo. */
@RunWith(RobolectricTestRunner::class)
class FileOfflineMapRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val map = Random(7).nextBytes(SIZE.toInt())
    private val file: File get() = File(folder.root, "maps/region.pmtiles")
    private val partial: File get() = File(folder.root, "maps/region.pmtiles.part")
    private var requests = 0

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun repository(handler: MockRequestHandler = { respond(map) }): FileOfflineMapRepository {
        val engine = MockEngine { request ->
            requests++
            handler(request)
        }
        return FileOfflineMapRepository(HttpClient(engine), listOf(MapFile(URL, SIZE, file)), scope, "mapa de la región")
    }

    private fun FileOfflineMapRepository.finish(): OfflineMapState = runBlocking {
        withTimeout(5_000) { state.first { it !is OfflineMapState.Downloading } }
    }

    private fun saveOnDisk(bytes: ByteArray) {
        file.parentFile!!.mkdirs()
        file.writeBytes(bytes)
    }

    @Test
    fun `sin archivo guardado empieza sin mapa`() {
        assertEquals(OfflineMapState.Missing, repository().state.value)
    }

    @Test
    fun `con el archivo entero guardado empieza listo`() {
        saveOnDisk(map)

        assertEquals(OfflineMapState.Ready, repository().state.value)
    }

    // Al publicar otra versión cambia el tamaño esperado: la vieja no cuenta y se ofrece bajarla.
    @Test
    fun `un archivo de otro tamano es de otra version y cuenta como sin mapa`() {
        saveOnDisk(ByteArray(10))

        assertEquals(OfflineMapState.Missing, repository().state.value)
    }

    @Test
    fun `al bajarlo entero queda guardado y sin el archivo a medias`() {
        val repository = repository()

        repository.download()

        assertEquals(OfflineMapState.Ready, repository.finish())
        assertContentEquals(map, file.readBytes())
        assertFalse(partial.exists(), "quedó el .part")
    }

    @Test
    fun `al bajarlo reemplaza el de otra version`() {
        saveOnDisk(ByteArray(10))
        val repository = repository()

        repository.download()

        assertEquals(OfflineMapState.Ready, repository.finish())
        assertEquals(SIZE, file.length())
    }

    @Test
    fun `mientras baja enseña cuanto lleva de cuanto`() {
        val release = CompletableDeferred<Unit>()
        val repository = repository {
            release.await()
            respond(map)
        }

        repository.download()

        val progress = assertIs<OfflineMapState.Downloading>(repository.state.value)
        assertEquals(SIZE, progress.totalBytes)
        release.complete(Unit)
        assertEquals(OfflineMapState.Ready, repository.finish())
    }

    @Test
    fun `si el servidor no lo tiene falla y no deja nada`() {
        val repository = repository { respond("no está", HttpStatusCode.NotFound) }

        repository.download()

        assertEquals(OfflineMapState.Failed, repository.finish())
        assertFalse(file.exists())
        assertFalse(partial.exists(), "quedó el .part")
    }

    // Lo que pasa cuando la señal se corta a la mitad: llega menos de lo que pesa.
    @Test
    fun `si llega incompleto falla y no deja nada donde el mapa lo buscaria`() {
        val repository = repository { respond(map.copyOf(SIZE.toInt() / 2)) }

        repository.download()

        assertEquals(OfflineMapState.Failed, repository.finish())
        assertFalse(file.exists())
        assertFalse(partial.exists(), "quedó el .part")
    }

    @Test
    fun `si llega mas de lo que pesa falla`() {
        val repository = repository { respond(map + ByteArray(1_000)) }

        repository.download()

        assertEquals(OfflineMapState.Failed, repository.finish())
        assertFalse(file.exists())
    }

    @Test
    fun `sin red falla y se puede reintentar`() {
        var online = false
        val repository = repository {
            if (!online) throw java.io.IOException("sin red")
            respond(map)
        }

        repository.download()
        assertEquals(OfflineMapState.Failed, repository.finish())

        online = true
        repository.download()
        assertEquals(OfflineMapState.Ready, repository.finish())
    }

    @Test
    fun `pedirlo otra vez mientras baja no empieza otra descarga`() {
        val release = CompletableDeferred<Unit>()
        val repository = repository {
            release.await()
            respond(map)
        }

        repository.download()
        repository.download()
        release.complete(Unit)

        assertEquals(OfflineMapState.Ready, repository.finish())
        assertEquals(1, requests)
    }

    @Test
    fun `ya guardado pedirlo no lo vuelve a bajar`() {
        saveOnDisk(map)
        val repository = repository()

        repository.download()

        assertEquals(OfflineMapState.Ready, repository.state.value)
        assertEquals(0, requests)
    }

    @Test
    fun `borrarlo lo quita del telefono`() {
        saveOnDisk(map)
        val repository = repository()

        repository.delete()

        assertEquals(OfflineMapState.Missing, repository.state.value)
        assertFalse(file.exists())
    }

    @Test
    fun `mientras baja borrar no hace nada`() {
        val release = CompletableDeferred<Unit>()
        val repository = repository {
            release.await()
            respond(map)
        }

        repository.download()
        repository.delete()

        assertIs<OfflineMapState.Downloading>(repository.state.value)
        release.complete(Unit)
        assertEquals(OfflineMapState.Ready, repository.finish())
    }

    // ─────── Slice 5: el relieve, en dos archivos ───────

    private val contours = Random(11).nextBytes(CONTOURS_SIZE.toInt())
    private val reliefFile: File get() = File(folder.root, "maps/relieve.pmtiles")
    private val contoursFile: File get() = File(folder.root, "maps/curvas.pmtiles")
    private val asked = mutableListOf<String>()

    private fun reliefRepository(contoursHandler: MockRequestHandler = { respond(contours) }): FileOfflineMapRepository {
        val engine = MockEngine { request ->
            val url = request.url.toString()
            asked += url
            if (url == CONTOURS_URL) contoursHandler(request) else respond(map)
        }
        val files = listOf(MapFile(URL, SIZE, reliefFile), MapFile(CONTOURS_URL, CONTOURS_SIZE, contoursFile))
        return FileOfflineMapRepository(HttpClient(engine), files, scope, "relieve")
    }

    @Test
    fun `el relieve cuenta como guardado solo con los dos archivos`() {
        reliefFile.parentFile!!.mkdirs()
        reliefFile.writeBytes(map)

        assertEquals(OfflineMapState.Missing, reliefRepository().state.value)

        contoursFile.writeBytes(contours)

        assertEquals(OfflineMapState.Ready, reliefRepository().state.value)
    }

    @Test
    fun `baja los dos y ensena el avance del total`() {
        val repository = reliefRepository()

        repository.download()

        assertEquals(SIZE + CONTOURS_SIZE, assertIs<OfflineMapState.Downloading>(repository.state.value).totalBytes)
        assertEquals(OfflineMapState.Ready, repository.finish())
        assertContentEquals(map, reliefFile.readBytes())
        assertContentEquals(contours, contoursFile.readBytes())
    }

    // La señal se corta en el segundo: el primero ya está entero y no se vuelve a bajar.
    @Test
    fun `si se corta en el segundo al reintentar solo baja el que falta`() {
        var online = false
        val repository = reliefRepository {
            if (!online) throw java.io.IOException("sin red")
            respond(contours)
        }

        repository.download()
        assertEquals(OfflineMapState.Failed, repository.finish())
        assertEquals(SIZE, reliefFile.length())
        assertFalse(contoursFile.exists(), "quedó el de curvas")
        assertFalse(File(folder.root, "maps/curvas.pmtiles.part").exists(), "quedó el .part")

        asked.clear()
        online = true
        repository.download()

        assertEquals(OfflineMapState.Ready, repository.finish())
        assertEquals(listOf(CONTOURS_URL), asked)
    }

    @Test
    fun `borrar el relieve quita los dos archivos`() {
        reliefFile.parentFile!!.mkdirs()
        reliefFile.writeBytes(map)
        contoursFile.writeBytes(contours)
        val repository = reliefRepository()

        repository.delete()

        assertEquals(OfflineMapState.Missing, repository.state.value)
        assertFalse(reliefFile.exists())
        assertFalse(contoursFile.exists())
    }

    private companion object {
        const val URL = "https://example.test/region.pmtiles"
        const val CONTOURS_URL = "https://example.test/curvas.pmtiles"
        const val CONTOURS_SIZE: Long = 90_000

        /** Varios pedazos del búfer de 64 KB, para que el avance se publique más de una vez. */
        const val SIZE: Long = 300_000
    }
}
