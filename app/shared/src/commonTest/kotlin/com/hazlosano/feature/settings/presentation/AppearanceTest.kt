package com.hazlosano.feature.settings.presentation

import com.hazlosano.domain.settings.AppSettingsRepository
import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.MapStylePreference
import com.hazlosano.domain.settings.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Un almacén que todavía no ha contestado: como la base mientras se abre. */
private class SlowAppSettingsRepository : AppSettingsRepository {
    val theme = MutableSharedFlow<ThemePreference>(replay = 1)
    val language = MutableSharedFlow<LanguagePreference>(replay = 1)
    val mapStyle = MutableSharedFlow<MapStylePreference>(replay = 1)

    override fun themePreference(): Flow<ThemePreference> = theme
    override suspend fun setThemePreference(preference: ThemePreference) = theme.emit(preference)
    override fun languagePreference(): Flow<LanguagePreference> = language
    override suspend fun setLanguagePreference(preference: LanguagePreference) = language.emit(preference)
    override fun mapStylePreference(): Flow<MapStylePreference> = mapStyle
    override suspend fun setMapStylePreference(preference: MapStylePreference) = mapStyle.emit(preference)
}

/** `features/arranque_rapido.feature`, slice 3: el app no se pinta hasta saber tema e idioma. */
class AppearanceTest {

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `mientras la base no contesta no hay apariencia que pintar`() = runTest {
        val repository = SlowAppSettingsRepository()
        val viewModel = SettingsViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.appearance.collect {} }

        assertEquals(Appearance.Loading, viewModel.appearance.value)

        repository.theme.emit(ThemePreference.DARK)
        assertEquals(Appearance.Loading, viewModel.appearance.value, "con el tema solo, el idioma aún podría cambiar")
    }

    @Test
    fun `con tema e idioma leidos la apariencia es la elegida`() = runTest {
        val repository = SlowAppSettingsRepository()
        val viewModel = SettingsViewModel(repository)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.appearance.collect {} }

        repository.theme.emit(ThemePreference.DARK)
        repository.language.emit(LanguagePreference.ENGLISH)

        assertEquals(Appearance.Ready(ThemePreference.DARK, LanguagePreference.ENGLISH), viewModel.appearance.value)
    }
}
