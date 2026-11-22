package com.hazlosano.feature.movement.ui

import com.hazlosano.data.movement.map.UnavailableOfflineMap
import com.hazlosano.domain.feature.movement.model.GeoBounds
import com.hazlosano.domain.feature.movement.model.MapPack
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.model.RemoteMapFile
import com.hazlosano.domain.feature.movement.model.SavedRegion
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.settings.MapStylePreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** `features/mapa_sin_senal.feature`, slices 4 y 5: con qué región y qué estilo empieza el mapa. */
class MapChoiceTest {

    private val tezonapaBounds = GeoBounds(18.151, -97.159, 19.049, -96.211)
    private val orizabaBounds = GeoBounds(18.75, -97.575, 19.65, -96.625)
    private val tezonapa = SavedRegion("tezonapa-cosolapa", tezonapaBounds, reliefSaved = true)
    private val orizaba = SavedRegion("orizaba-perote-xalapa", orizabaBounds, reliefSaved = false)

    @Test
    fun `que estilo y que region segun lo bajado donde se mira y lo elegido`() {
        val inTezonapa = 18.61 to -96.69
        val inXalapa = 19.54 to -96.91
        val inCdmx = 19.43 to -99.13
        data class Case(val saved: List<SavedRegion>, val point: Pair<Double, Double>?, val preference: MapStylePreference, val expected: MapChoice)
        val cases = listOf(
            Case(listOf(tezonapa), inTezonapa, MapStylePreference.RELIEF, MapChoice(MapStyle.RELIEF, "tezonapa-cosolapa")),
            Case(listOf(tezonapa), inTezonapa, MapStylePreference.STREETS, MapChoice(MapStyle.REGION, "tezonapa-cosolapa")),
            // Xalapa está en la otra región, que no tiene el relieve bajado.
            Case(listOf(tezonapa, orizaba), inXalapa, MapStylePreference.RELIEF, MapChoice(MapStyle.REGION, "orizaba-perote-xalapa")),
            // Fuera de las regiones bajadas, el de internet: el de la región no tendría calles ahí.
            Case(listOf(tezonapa, orizaba), inCdmx, MapStylePreference.RELIEF, MapChoice(MapStyle.ONLINE, null)),
            Case(emptyList(), inTezonapa, MapStylePreference.STREETS, MapChoice(MapStyle.ONLINE, null)),
            // Sin saber dónde se está, la primera bajada.
            Case(listOf(orizaba, tezonapa), null, MapStylePreference.STREETS, MapChoice(MapStyle.REGION, "orizaba-perote-xalapa")),
        )

        for ((saved, point, preference, expected) in cases) {
            assertEquals(
                expected,
                chooseMap(saved, point?.first, point?.second, preference),
                "bajadas=${saved.map { it.id }}, punto=$point, elegido $preference",
            )
        }
    }

    private fun location(latitude: Double, longitude: Double, timestamp: Long = 0): UserLocation =
        UserLocation(latitude = latitude, longitude = longitude, timestamp = timestamp)

    @Test
    fun `al encuadrar un recorrido se mira su centro`() {
        val path = listOf(location(18.60, -96.70), location(18.62, -96.68))

        val focus = mapFocus(path, fitPathInView = true, userLocation = location(19.54, -96.91))!!

        assertEquals(18.61, focus.first, 1e-9)
        assertEquals(-96.69, focus.second, 1e-9)
    }

    @Test
    fun `en el tracker se mira donde esta la persona`() {
        val path = listOf(location(18.60, -96.70), location(18.62, -96.68))

        assertEquals(19.54 to -96.91, mapFocus(path, fitPathInView = false, userLocation = location(19.54, -96.91)))
        assertEquals(19.54 to -96.91, mapFocus(emptyList(), fitPathInView = true, userLocation = location(19.54, -96.91)))
        assertNull(mapFocus(emptyList(), fitPathInView = false, userLocation = null))
    }

    // ─────── Qué regiones cuentan como bajadas ───────

    private fun region(id: String, bounds: GeoBounds, withRelief: Boolean = true): MapRegion {
        val file = RemoteMapFile("region.pmtiles", "https://example.test/$id.pmtiles", 1)
        return MapRegion(id, id, bounds, MapPack(listOf(file)), if (withRelief) MapPack(listOf(file)) else null)
    }

    private class FixedMap(state: OfflineMapState) : OfflineMapRepository {
        override val state: StateFlow<OfflineMapState> = MutableStateFlow(state)
        override fun download(): Unit = Unit
        override fun delete(): Unit = Unit
    }

    private class Maps(val streets: Map<String, OfflineMapState>, val relief: Map<String, OfflineMapState>) : OfflineRegionMaps {
        override fun streets(region: MapRegion): OfflineMapRepository = FixedMap(streets.getValue(region.id))
        override fun relief(region: MapRegion): OfflineMapRepository =
            relief[region.id]?.let(::FixedMap) ?: UnavailableOfflineMap
    }

    @Test
    fun `cuentan las regiones con sus calles bajadas en el orden del indice`() = runTest {
        val catalog = listOf(region("tezonapa-cosolapa", tezonapaBounds), region("orizaba-perote-xalapa", orizabaBounds, withRelief = false), region("cdmx-sur", tezonapaBounds))
        val maps = Maps(
            streets = mapOf("tezonapa-cosolapa" to OfflineMapState.Ready, "orizaba-perote-xalapa" to OfflineMapState.Ready, "cdmx-sur" to OfflineMapState.Missing),
            relief = mapOf("tezonapa-cosolapa" to OfflineMapState.Ready),
        )

        val saved = maps.savedRegions(MutableStateFlow(catalog)).first()

        assertEquals(listOf(tezonapa, orizaba), saved)
    }

    @Test
    fun `sin regiones en el indice no hay ninguna bajada`() = runTest {
        val maps = Maps(emptyMap(), emptyMap())

        assertEquals(emptyList(), maps.savedRegions(MutableStateFlow(emptyList())).first())
    }
}
