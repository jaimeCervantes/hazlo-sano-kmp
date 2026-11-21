package com.hazlosano.feature.movement.ui

import com.hazlosano.domain.settings.MapStylePreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** `features/mapa_sin_senal.feature`, slices 1, 2, 3 y 5: qué estilo muestra el mapa según lo que pase al cargar. */
class MapBackgroundStateTest {

    private val requested = mutableListOf<MapStyle>()

    /** Los plazos que pidió el estado, en orden: la prueba decide cuándo se vencen. */
    private val timeouts = mutableListOf<Pair<Duration, () -> Unit>>()
    private val background = MapBackgroundState().apply { start(scheduleTimeout = ::schedule) { requested += it } }

    private fun schedule(after: Duration, onTimeout: () -> Unit) {
        timeouts += after to onTimeout
    }

    private fun expire(index: Int) = timeouts[index].second()

    @Test
    fun `al empezar pide el estilo de internet y no hay aviso mientras carga`() {
        assertEquals(listOf(MapStyle.ONLINE), requested)
        assertNull(background.shown)
        assertFalse(background.showsOfflineNotice)
    }

    // Para MapLibre, cargar de internet y cargar de su copia son el mismo aviso: ya hay estilo.
    @Test
    fun `si el estilo de internet carga se queda y no hay aviso`() {
        background.onStyleLoaded()

        assertEquals(MapStyle.ONLINE, background.shown)
        assertFalse(background.showsOfflineNotice)
        assertEquals(listOf(MapStyle.ONLINE), requested)
    }

    @Test
    fun `si falla antes de cargar pide el de respaldo y al cargarlo avisa`() {
        background.onLoadFailed()

        assertEquals(listOf(MapStyle.ONLINE, MapStyle.FALLBACK), requested)
        assertFalse(background.showsOfflineNotice, "avisa antes de que el respaldo se vea")

        background.onStyleLoaded()

        assertEquals(MapStyle.FALLBACK, background.shown)
        assertTrue(background.showsOfflineNotice)
    }

    @Test
    fun `una falla despues de cargar no cambia el estilo`() {
        background.onStyleLoaded()
        background.onLoadFailed()

        assertEquals(MapStyle.ONLINE, background.shown)
        assertFalse(background.showsOfflineNotice)
        assertEquals(listOf(MapStyle.ONLINE), requested)
    }

    // Lo de MapLibre y el plazo propio pueden llegar los dos: el respaldo se pide una sola vez.
    @Test
    fun `una segunda falla no vuelve a pedir el respaldo`() {
        background.onLoadFailed()
        background.onLoadFailed()
        background.onStyleLoaded()
        background.onLoadFailed()

        assertEquals(listOf(MapStyle.ONLINE, MapStyle.FALLBACK), requested)
        assertEquals(MapStyle.FALLBACK, background.shown)
    }

    // ─────── Slice 2: vuelve el mapa al volver la señal ───────

    private fun onFallback() {
        background.onLoadFailed()
        background.onStyleLoaded()
        requested.clear()
    }

    @Test
    fun `con el respaldo al volver internet pide el de internet y el aviso sigue hasta que cargue`() {
        onFallback()

        background.onInternetBack()

        assertEquals(listOf(MapStyle.ONLINE), requested)
        assertTrue(background.showsOfflineNotice, "el aviso se fue antes de que cargara el estilo")
    }

    @Test
    fun `con el estilo de internet ya cargado volver internet no pide nada`() {
        background.onStyleLoaded()
        requested.clear()

        background.onInternetBack()

        assertEquals(emptyList(), requested)
    }

    @Test
    fun `mientras carga el primer estilo volver internet no pide nada`() {
        requested.clear()

        background.onInternetBack()

        assertEquals(emptyList(), requested)
    }

    @Test
    fun `si ya reintenta volver internet otra vez no lo vuelve a pedir`() {
        onFallback()

        background.onInternetBack()
        background.onInternetBack()

        assertEquals(listOf(MapStyle.ONLINE), requested)
    }

    @Test
    fun `el reintento carga y el aviso se va`() {
        onFallback()
        background.onInternetBack()

        background.onStyleLoaded()

        assertEquals(MapStyle.ONLINE, background.shown)
        assertFalse(background.showsOfflineNotice)
    }

    // Pedir un estilo quita el anterior: sin volver al respaldo, el mapa quedaría en blanco.
    @Test
    fun `si el reintento falla vuelve a pedir el respaldo`() {
        onFallback()
        background.onInternetBack()

        background.onLoadFailed()

        assertEquals(listOf(MapStyle.ONLINE, MapStyle.FALLBACK), requested)
        background.onStyleLoaded()
        assertEquals(MapStyle.FALLBACK, background.shown)
        assertTrue(background.showsOfflineNotice)
    }

    // ─────── Slice 3: el mapa de la región, guardado en el teléfono ───────

    private fun startWithRegion(): MapBackgroundState {
        requested.clear()
        timeouts.clear()
        return MapBackgroundState().apply { start(MapStyle.REGION, scheduleTimeout = ::schedule) { requested += it } }
    }

    @Test
    fun `con el mapa de la region guardado lo pide primero y al cargar no hay aviso`() {
        val withRegion = startWithRegion()

        assertEquals(listOf(MapStyle.REGION), requested)

        withRegion.onStyleLoaded()

        assertEquals(MapStyle.REGION, withRegion.shown)
        assertFalse(withRegion.showsOfflineNotice)
    }

    @Test
    fun `si el de la region no carga sigue como sin el con el de internet`() {
        val withRegion = startWithRegion()

        withRegion.onLoadFailed()
        withRegion.onStyleLoaded()

        assertEquals(listOf(MapStyle.REGION, MapStyle.ONLINE), requested)
        assertEquals(MapStyle.ONLINE, withRegion.shown)
    }

    @Test
    fun `si no carga ni el de la region ni el de internet queda el respaldo con aviso`() {
        val withRegion = startWithRegion()

        withRegion.onLoadFailed()
        withRegion.onLoadFailed()
        withRegion.onStyleLoaded()

        assertEquals(listOf(MapStyle.REGION, MapStyle.ONLINE, MapStyle.FALLBACK), requested)
        assertTrue(withRegion.showsOfflineNotice)
    }

    @Test
    fun `con el de la region en pantalla una falla o volver internet no cambian nada`() {
        val withRegion = startWithRegion()
        withRegion.onStyleLoaded()
        requested.clear()

        withRegion.onLoadFailed()
        withRegion.onInternetBack()

        assertEquals(emptyList(), requested)
        assertEquals(MapStyle.REGION, withRegion.shown)
    }

    @Test
    fun `volver a empezar con otro mapa intenta otra vez el de internet`() {
        background.onLoadFailed()
        background.onStyleLoaded()

        background.start { requested += it }

        assertEquals(listOf(MapStyle.ONLINE, MapStyle.FALLBACK, MapStyle.ONLINE), requested)
        assertNull(background.shown)
        assertFalse(background.showsOfflineNotice)
    }

    // ─────── Sin red MapLibre no avisa que falló: el plazo propio ───────
    // MapLibre 11.13 guarda la petición hasta que vuelva la red. Sin plazo, recién instalado y sin
    // señal, el mapa se quedaba sin estilo y sin aviso.

    @Test
    fun `cada estilo pedido tiene diez segundos para cargar`() {
        assertEquals(listOf(10.seconds), timeouts.map { it.first })
    }

    @Test
    fun `si el de internet no carga a tiempo pide el de respaldo y al cargarlo avisa`() {
        expire(0)

        assertEquals(listOf(MapStyle.ONLINE, MapStyle.FALLBACK), requested)
        background.onStyleLoaded()
        assertTrue(background.showsOfflineNotice)
    }

    @Test
    fun `si carga a tiempo vencer el plazo no cambia nada`() {
        background.onStyleLoaded()

        expire(0)

        assertEquals(listOf(MapStyle.ONLINE), requested)
        assertEquals(MapStyle.ONLINE, background.shown)
    }

    // MapLibre avisa del de la región y se pide el de internet: el plazo viejo no le quita el suyo.
    @Test
    fun `el plazo de un estilo que ya fallo no corta el del siguiente`() {
        startWithRegion().onLoadFailed()

        expire(0)
        assertEquals(listOf(MapStyle.REGION, MapStyle.ONLINE), requested)

        expire(1)
        assertEquals(listOf(MapStyle.REGION, MapStyle.ONLINE, MapStyle.FALLBACK), requested)
    }

    // Con señal comprobada pero tan débil que no trae nada, el respaldo vuelve en vez de quedar en blanco.
    @Test
    fun `si el reintento al volver internet no carga a tiempo vuelve el respaldo`() {
        expire(0)
        background.onStyleLoaded()
        requested.clear()

        background.onInternetBack()
        expire(timeouts.lastIndex)

        assertEquals(listOf(MapStyle.ONLINE, MapStyle.FALLBACK), requested)
    }

    // Lo que usa el mapa de Android: el alcance de la pantalla.
    @Test
    fun `el plazo en un alcance se vence justo a su tiempo`() = runTest {
        var expired = false
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))

        scope.scheduleTimeout(10.seconds) { expired = true }

        advanceTimeBy(10.seconds - 1.milliseconds)
        assertFalse(expired, "se venció antes de tiempo")
        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertTrue(expired)
    }

    // ─────── Slice 5: el relieve, sobre el mapa de la región ───────

    @Test
    fun `que estilo se pide primero segun lo guardado y lo elegido`() {
        val cases = listOf(
            Triple(Pair(true, true), MapStylePreference.RELIEF, MapStyle.RELIEF),
            Triple(Pair(true, true), MapStylePreference.STREETS, MapStyle.REGION),
            // Sin el relieve no hay qué dibujar encima.
            Triple(Pair(true, false), MapStylePreference.RELIEF, MapStyle.REGION),
            // El relieve va sobre el mapa de la región: sin él, como siempre.
            Triple(Pair(false, true), MapStylePreference.RELIEF, MapStyle.ONLINE),
            Triple(Pair(false, false), MapStylePreference.STREETS, MapStyle.ONLINE),
        )

        for ((saved, preference, expected) in cases) {
            val (region, relief) = saved
            assertEquals(
                expected,
                firstMapStyle(regionReady = region, reliefReady = relief, preference = preference),
                "región guardada=$region, relieve guardado=$relief, elegido $preference",
            )
        }
    }

    private fun startWithRelief(): MapBackgroundState {
        requested.clear()
        timeouts.clear()
        return MapBackgroundState().apply { start(MapStyle.RELIEF, scheduleTimeout = ::schedule) { requested += it } }
    }

    @Test
    fun `con el relieve carga y no hay aviso`() {
        val withRelief = startWithRelief()

        withRelief.onStyleLoaded()

        assertEquals(listOf(MapStyle.RELIEF), requested)
        assertEquals(MapStyle.RELIEF, withRelief.shown)
        assertFalse(withRelief.showsOfflineNotice)
    }

    @Test
    fun `si el de relieve no carga quedan las calles de la region`() {
        val withRelief = startWithRelief()

        withRelief.onLoadFailed()
        withRelief.onStyleLoaded()

        assertEquals(listOf(MapStyle.RELIEF, MapStyle.REGION), requested)
        assertEquals(MapStyle.REGION, withRelief.shown)
    }

    @Test
    fun `si no carga ninguno del telefono sigue como sin ellos`() {
        val withRelief = startWithRelief()

        withRelief.onLoadFailed()
        expire(timeouts.lastIndex)
        withRelief.onLoadFailed()

        assertEquals(listOf(MapStyle.RELIEF, MapStyle.REGION, MapStyle.ONLINE, MapStyle.FALLBACK), requested)
    }

    // Al salir el mapa de pantalla se cancela su alcance: un plazo vencido no toca un mapa destruido.
    @Test
    fun `si el alcance se cancela antes el plazo no se vence`() = runTest {
        var expired = false
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))

        scope.scheduleTimeout(10.seconds) { expired = true }
        advanceTimeBy(5.seconds)
        scope.cancel()
        advanceTimeBy(20.seconds)

        assertFalse(expired)
    }
}
