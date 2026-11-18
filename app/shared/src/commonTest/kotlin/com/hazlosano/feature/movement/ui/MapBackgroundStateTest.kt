package com.hazlosano.feature.movement.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `features/mapa_sin_senal.feature`, slice 1: qué estilo muestra el mapa según lo que pase al cargar. */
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
