package com.hazlosano.domain.feature.movement.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `features/mapa_sin_senal.feature`, slice 4: qué región bajada usa el mapa según dónde se mira. */
class MapRegionTest {

    private val tezonapa = SavedRegion("tezonapa-cosolapa", GeoBounds(18.151, -97.159, 19.049, -96.211), reliefSaved = true)
    private val orizaba = SavedRegion("orizaba-perote-xalapa", GeoBounds(18.75, -97.575, 19.65, -96.625), reliefSaved = false)
    private val saved = listOf(tezonapa, orizaba)

    @Test
    fun `cada punto usa la region que lo contiene`() {
        val cases = listOf(
            Triple("Tezonapa", 18.61 to -96.69, tezonapa),
            Triple("Xalapa", 19.54 to -96.91, orizaba),
            Triple("Cofre de Perote", 19.49 to -97.15, orizaba),
            // Las dos lo contienen: gana la primera del índice.
            Triple("Orizaba", 18.85 to -97.10, tezonapa),
            // Fuera de las dos: el mapa de internet.
            Triple("Ciudad de México", 19.43 to -99.13, null),
        )

        for ((place, point, expected) in cases) {
            assertEquals(expected, saved.regionFor(point.first, point.second), place)
        }
    }

    @Test
    fun `sin saber donde se esta usa la primera bajada`() {
        assertEquals(orizaba, listOf(orizaba, tezonapa).regionFor(null, null))
    }

    @Test
    fun `sin regiones bajadas no hay region`() {
        assertNull(emptyList<SavedRegion>().regionFor(18.61, -96.69))
        assertNull(emptyList<SavedRegion>().regionFor(null, null))
    }

    @Test
    fun `la orilla cuenta como dentro`() {
        val bounds = tezonapa.bounds

        assertTrue(bounds.contains(bounds.minLatitude, bounds.minLongitude))
        assertTrue(bounds.contains(bounds.maxLatitude, bounds.maxLongitude))
        assertFalse(bounds.contains(bounds.maxLatitude + 0.001, bounds.maxLongitude))
    }

    // Lo que Ajustes dice que pesa cada descarga de una región.
    @Test
    fun `una region pesa lo de sus calles y aparte lo de su relieve`() {
        fun file(name: String, bytes: Long) = RemoteMapFile(name, "https://example.test/$name", bytes)
        val region = MapRegion(
            id = "orizaba-perote-xalapa",
            name = "Orizaba, Perote y Xalapa",
            bounds = orizaba.bounds,
            streets = MapPack(listOf(file("region.pmtiles", 19_183_264))),
            relief = MapPack(listOf(file("relieve.pmtiles", 24_639_572), file("curvas.pmtiles", 3_275_675))),
        )

        assertEquals(19_183_264, region.streets.bytes)
        assertEquals(27_915_247, region.relief?.bytes)
        assertNull(region.copy(relief = null).relief)
    }

    @Test
    fun `un paquete pesa lo que suman sus archivos`() {
        val relief = MapPack(
            listOf(
                RemoteMapFile("relieve.pmtiles", "https://example.test/relieve.pmtiles", 21_797_239),
                RemoteMapFile("curvas.pmtiles", "https://example.test/curvas.pmtiles", 3_111_608),
            ),
        )

        assertEquals(24_908_847, relief.bytes)
    }
}
