package com.hazlosano.feature.settings.presentation

import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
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

    // ─────── features/mapa_sin_senal.feature, slice 3 ───────

    @Test
    fun `sin mapa en la plataforma la seccion no tiene nada que ofrecer`() = runTest {
        val viewModel = SettingsViewModel(FakeAppSettingsRepository())

        viewModel.downloadOfflineMap()
        viewModel.deleteOfflineMap()

        assertEquals(OfflineMapState.Unavailable, viewModel.offlineMapState.value)
    }

    @Test
    fun `bajar y borrar el mapa sin senal llegan al repositorio y su estado se ve`() = runTest {
        val offlineMap = FakeOfflineMapRepository()
        val viewModel = SettingsViewModel(FakeAppSettingsRepository(), offlineMap)

        viewModel.downloadOfflineMap()
        assertEquals(OfflineMapState.Ready, viewModel.offlineMapState.value)

        viewModel.deleteOfflineMap()
        assertEquals(OfflineMapState.Missing, viewModel.offlineMapState.value)
    }

    // ─────── features/mapa_sin_senal.feature, slice 5 ───────

    @Test
    fun `bajar y borrar el relieve llegan a su repositorio y no tocan el de la region`() = runTest {
        val offlineMap = FakeOfflineMapRepository()
        val reliefMap = FakeOfflineMapRepository()
        val viewModel = SettingsViewModel(FakeAppSettingsRepository(), offlineMap, reliefMap)

        viewModel.downloadReliefMap()
        assertEquals(OfflineMapState.Ready, viewModel.reliefMapState.value)
        assertEquals(OfflineMapState.Missing, viewModel.offlineMapState.value)

        viewModel.deleteReliefMap()
        assertEquals(OfflineMapState.Missing, viewModel.reliefMapState.value)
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
