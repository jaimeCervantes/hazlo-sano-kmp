package com.hazlosano.domain.feature.movement.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `features/mapa_sin_senal.feature`, slice 3: cuándo se puede bajar y el avance que se enseña. */
class OfflineMapStateTest {

    @Test
    fun `se puede empezar a bajar sin bajar o tras una falla`() {
        assertTrue(OfflineMapState.Missing.acceptsDownload)
        assertTrue(OfflineMapState.Failed.acceptsDownload)
    }

    @Test
    fun `no se empieza otra descarga mientras baja ni guardado ni donde no hay mapa`() {
        assertFalse(OfflineMapState.Downloading(0, 14_296_342).acceptsDownload)
        assertFalse(OfflineMapState.Ready.acceptsDownload)
        assertFalse(OfflineMapState.Unavailable.acceptsDownload)
    }

    @Test
    fun `el avance va de 0 a 100 redondeando hacia abajo`() {
        assertEquals(0, OfflineMapState.Downloading(0, 14_296_342).percent)
        assertEquals(49, OfflineMapState.Downloading(7_100_000, 14_296_342).percent)
        assertEquals(100, OfflineMapState.Downloading(14_296_342, 14_296_342).percent)
    }

    // Sin el tamaño, o si el servidor manda más de lo dicho, no se enseña un avance imposible.
    @Test
    fun `sin tamano conocido o pasado de el el avance se queda entre 0 y 100`() {
        assertEquals(0, OfflineMapState.Downloading(5_000, 0).percent)
        assertEquals(100, OfflineMapState.Downloading(20_000, 10_000).percent)
    }
}
