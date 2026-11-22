package com.hazlosano.feature.settings.presentation

import com.hazlosano.data.movement.map.UnavailableOfflineMap
import com.hazlosano.domain.feature.movement.model.GeoBounds
import com.hazlosano.domain.feature.movement.model.MapPack
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.model.RemoteMapFile
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.feature.movement.repository.RegionCatalogRepository
import com.hazlosano.domain.settings.AppSettingsRepository
import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.MapStylePreference
import com.hazlosano.domain.settings.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

private class FakeAppSettingsRepository(
    initial: ThemePreference = ThemePreference.DEFAULT,
) : AppSettingsRepository {
    private val theme = MutableStateFlow(initial)
    private val language = MutableStateFlow(LanguagePreference.DEFAULT)
    val written = mutableListOf<ThemePreference>()
    val languagesWritten = mutableListOf<LanguagePreference>()

    override fun themePreference(): Flow<ThemePreference> = theme.asStateFlow()

    override suspend fun setThemePreference(preference: ThemePreference) {
        written += preference
        theme.value = preference
    }

    override fun languagePreference(): Flow<LanguagePreference> = language.asStateFlow()

    override suspend fun setLanguagePreference(preference: LanguagePreference) {
        languagesWritten += preference
        language.value = preference
    }

    private val mapStyle = MutableStateFlow(MapStylePreference.DEFAULT)

    override fun mapStylePreference(): Flow<MapStylePreference> = mapStyle.asStateFlow()

    override suspend fun setMapStylePreference(preference: MapStylePreference) {
        mapStyle.value = preference
    }
}

class SettingsViewModelTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `it starts on what the phone already decided`() = runTest {
        val viewModel = SettingsViewModel(FakeAppSettingsRepository())

        assertEquals(ThemePreference.SYSTEM, viewModel.themePreference.value)
    }

    @Test
    fun `it reports the preference that was already stored`() = runTest {
        val viewModel = SettingsViewModel(FakeAppSettingsRepository(ThemePreference.DARK))

        assertEquals(ThemePreference.DARK, viewModel.themePreference.first { it == ThemePreference.DARK })
    }

    @Test
    fun `choosing a theme stores it`() = runTest {
        val repository = FakeAppSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.chooseTheme(ThemePreference.LIGHT)

        assertEquals(listOf(ThemePreference.LIGHT), repository.written)
    }

    @Test
    fun `choosing a language stores it and reaches whoever is watching`() = runTest {
        val repository = FakeAppSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.chooseLanguage(LanguagePreference.ENGLISH)

        assertEquals(listOf(LanguagePreference.ENGLISH), repository.languagesWritten)
        assertEquals(
            LanguagePreference.ENGLISH,
            viewModel.languagePreference.first { it == LanguagePreference.ENGLISH },
        )
    }

    /** Los dos ajustes van por flujos distintos: elegir uno no toca el otro. */
    @Test
    fun `choosing a language leaves the theme alone`() = runTest {
        val repository = FakeAppSettingsRepository(ThemePreference.DARK)
        val viewModel = SettingsViewModel(repository)

        viewModel.chooseLanguage(LanguagePreference.ENGLISH)

        assertEquals(emptyList(), repository.written)
    }

    /**
     * Lo que hace que el ajuste no sea decorativo: elegir repinta lo que ya está en pantalla, porque
     * quien observa el tema lee del mismo flujo que la pantalla de ajustes escribe.
     */
    @Test
    fun `choosing a theme reaches whoever is watching`() = runTest {
        val repository = FakeAppSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.chooseTheme(ThemePreference.DARK)

        assertEquals(ThemePreference.DARK, viewModel.themePreference.first { it == ThemePreference.DARK })
    }

    // ─────── features/mapa_sin_senal.feature, slices 3 a 5: las regiones y sus descargas ───────

    private val tezonapa = region("tezonapa-cosolapa", withRelief = true)
    private val orizaba = region("orizaba-perote-xalapa", withRelief = false)

    @Test
    fun `sin mapa en la plataforma no hay regiones que ofrecer`() = runTest {
        val viewModel = SettingsViewModel(FakeAppSettingsRepository())

        viewModel.refreshRegions()

        assertEquals(emptyList(), viewModel.regions.first())
    }

    @Test
    fun `cada region del indice sale con el estado de sus dos descargas`() = runTest {
        val viewModel = SettingsViewModel(FakeAppSettingsRepository(), FakeCatalog(tezonapa, orizaba), FakeRegionMaps())

        assertEquals(
            listOf(
                RegionDownloads(tezonapa, OfflineMapState.Missing, OfflineMapState.Missing),
                RegionDownloads(orizaba, OfflineMapState.Missing, OfflineMapState.Unavailable),
            ),
            viewModel.regions.first { it.isNotEmpty() },
        )
    }

    @Test
    fun `bajar y borrar llegan a la descarga de esa region y no a las otras`() = runTest {
        val viewModel = SettingsViewModel(FakeAppSettingsRepository(), FakeCatalog(tezonapa, orizaba), FakeRegionMaps())

        viewModel.downloadStreets(orizaba)
        viewModel.downloadRelief(tezonapa)
        var regions = viewModel.regions.first { it.isNotEmpty() }
        assertEquals(OfflineMapState.Ready, regions[1].streets)
        assertEquals(OfflineMapState.Missing, regions[0].streets)
        assertEquals(OfflineMapState.Ready, regions[0].relief)

        viewModel.deleteStreets(orizaba)
        viewModel.deleteRelief(tezonapa)
        regions = viewModel.regions.first { it.isNotEmpty() && it[1].streets == OfflineMapState.Missing }
        assertEquals(OfflineMapState.Missing, regions[0].relief)
    }

    @Test
    fun `al pedirlo pone al dia el indice`() = runTest {
        val catalog = FakeCatalog(tezonapa)
        val viewModel = SettingsViewModel(FakeAppSettingsRepository(), catalog, FakeRegionMaps())

        viewModel.refreshRegions()

        assertEquals(1, catalog.refreshes)
    }

    @Test
    fun `sin haber elegido el mapa sale con calles y elegir relieve se guarda`() = runTest {
        val repository = FakeAppSettingsRepository()
        val viewModel = SettingsViewModel(repository)
        assertEquals(MapStylePreference.STREETS, viewModel.mapStylePreference.value)

        viewModel.chooseMapStyle(MapStylePreference.RELIEF)

        assertEquals(MapStylePreference.RELIEF, repository.mapStylePreference().first())
    }
}

private fun region(id: String, withRelief: Boolean): MapRegion {
    val file = RemoteMapFile("region.pmtiles", "https://example.test/$id.pmtiles", 14_296_342)
    return MapRegion(id, id, GeoBounds(18.0, -97.0, 19.0, -96.0), MapPack(listOf(file)), if (withRelief) MapPack(listOf(file)) else null)
}

private class FakeCatalog(vararg regions: MapRegion) : RegionCatalogRepository {
    override val regions: StateFlow<List<MapRegion>> = MutableStateFlow(regions.toList())
    var refreshes = 0

    override suspend fun refresh() {
        refreshes++
    }
}

private class FakeOfflineMapRepository : OfflineMapRepository {
    private val mutableState = MutableStateFlow<OfflineMapState>(OfflineMapState.Missing)
    override val state: StateFlow<OfflineMapState> = mutableState.asStateFlow()

    override fun download() {
        mutableState.value = OfflineMapState.Ready
    }

    override fun delete() {
        mutableState.value = OfflineMapState.Missing
    }
}

/** Una descarga por región y paquete, como la de verdad: las dos pantallas ven la misma. */
private class FakeRegionMaps : OfflineRegionMaps {
    private val downloads = mutableMapOf<String, OfflineMapRepository>()

    override fun streets(region: MapRegion): OfflineMapRepository = downloads.getOrPut("${region.id}/streets") { FakeOfflineMapRepository() }

    override fun relief(region: MapRegion): OfflineMapRepository =
        if (region.relief == null) UnavailableOfflineMap else downloads.getOrPut("${region.id}/relief") { FakeOfflineMapRepository() }
}
