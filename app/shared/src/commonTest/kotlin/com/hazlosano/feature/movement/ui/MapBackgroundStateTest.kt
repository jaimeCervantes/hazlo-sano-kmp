package com.hazlosano.feature.movement.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `features/mapa_sin_senal.feature`, slices 1 a 3: qué estilo muestra el mapa según lo que pase al cargar. */
class MapBackgroundStateTest {

    private val requested = mutableListOf<MapStyle>()
    private val background = MapBackgroundState().apply { start { requested += it } }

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
        return MapBackgroundState().apply { start(regionReady = true) { requested += it } }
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
}
