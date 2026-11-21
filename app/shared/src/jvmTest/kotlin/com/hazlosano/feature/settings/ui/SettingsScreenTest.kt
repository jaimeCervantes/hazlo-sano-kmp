package com.hazlosano.feature.settings.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.hazlosano.core.ui.theme.HazloSanoTheme
import com.hazlosano.data.settings.InMemoryAppSettingsRepository
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import com.hazlosano.feature.settings.presentation.SettingsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.MapStylePreference
import com.hazlosano.domain.settings.ThemePreference
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * La pantalla de ajustes: qué opción sale marcada y qué se elige al tocar.
 *
 * Se afirma por `testTag` y no por la redacción: el rótulo de cada opción vive en el catálogo de
 * cadenas y va a cambiar de idioma en el slice 5.
 */
@OptIn(ExperimentalTestApi::class)
class SettingsScreenTest {

    @Test
    fun `the stored preference is the one that shows as chosen`() = runComposeUiTest {
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.DARK,
                    language = LanguagePreference.DEFAULT,
                    onChooseTheme = {},
                    onChooseLanguage = {},
                    onBack = {},
                )
            }
        }

        onNodeWithTag(SettingsTags.themeOption(ThemePreference.DARK)).assertIsSelected()
    }

    @Test
    fun `an app that was never asked shows following the system as chosen`() = runComposeUiTest {
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.DEFAULT,
                    language = LanguagePreference.DEFAULT,
                    onChooseTheme = {},
                    onChooseLanguage = {},
                    onBack = {},
                )
            }
        }

        onNodeWithTag(SettingsTags.themeOption(ThemePreference.SYSTEM)).assertIsSelected()
    }

    @Test
    fun `each option reports itself when touched`() {
        for (preference in ThemePreference.entries) {
            runComposeUiTest {
                val chosen = mutableListOf<ThemePreference>()
                setContent {
                    HazloSanoTheme {
                        SettingsContent(
                            // Se parte de otra opción para que el toque tenga algo que cambiar.
                            theme = ThemePreference.entries.first { it != preference },
                            language = LanguagePreference.DEFAULT,
                            onChooseTheme = { chosen += it },
                            onChooseLanguage = {},
                            onBack = {},
                        )
                    }
                }

                onNodeWithTag(SettingsTags.themeOption(preference)).performClick()

                assertEquals(listOf(preference), chosen)
            }
        }
    }

    /**
     * Se toca la fila entera, no sólo el círculo. Un objetivo de 24 dp es incómodo en un teléfono y
     * no hay nada más en la fila que pueda querer el toque.
     */
    @Test
    fun `the whole row is the target, not just the radio button`() = runComposeUiTest {
        val chosen = mutableListOf<ThemePreference>()
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.SYSTEM,
                    language = LanguagePreference.DEFAULT,
                    onChooseTheme = { chosen += it },
                    onChooseLanguage = {},
                    onBack = {},
                )
            }
        }

        onNodeWithTag(SettingsTags.themeOption(ThemePreference.LIGHT)).performClick()

        assertEquals(listOf(ThemePreference.LIGHT), chosen)
    }

    @Test
    fun `the stored language is the one that shows as chosen`() = runComposeUiTest {
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.DEFAULT,
                    language = LanguagePreference.ENGLISH,
                    onChooseTheme = {},
                    onChooseLanguage = {},
                    onBack = {},
                )
            }
        }

        onNodeWithTag(SettingsTags.languageOption(LanguagePreference.ENGLISH)).assertIsSelected()
    }

    @Test
    fun `each language reports itself when touched`() {
        for (preference in LanguagePreference.entries) {
            runComposeUiTest {
                val chosen = mutableListOf<LanguagePreference>()
                setContent {
                    HazloSanoTheme {
                        SettingsContent(
                            theme = ThemePreference.DEFAULT,
                            language = LanguagePreference.entries.first { it != preference },
                            onChooseTheme = {},
                            onChooseLanguage = { chosen += it },
                            onBack = {},
                        )
                    }
                }

                onNodeWithTag(SettingsTags.languageOption(preference)).performClick()

                assertEquals(listOf(preference), chosen)
            }
        }
    }

    /**
     * Donde el idioma no se puede cambiar en caliente —iOS y web— se dice, en vez de dejar tres
     * opciones que se marcan y no hacen nada.
     */
    @Test
    fun `a platform that cannot apply the language says so`() = runComposeUiTest {
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.DEFAULT,
                    language = LanguagePreference.ENGLISH,
                    onChooseTheme = {},
                    onChooseLanguage = {},
                    onBack = {},
                    languageApplies = false,
                )
            }
        }

        onNodeWithTag(SettingsTags.LANGUAGE_NOTICE).assertExists()
    }

    @Test
    fun `a platform that can apply the language keeps quiet`() = runComposeUiTest {
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.DEFAULT,
                    language = LanguagePreference.ENGLISH,
                    onChooseTheme = {},
                    onChooseLanguage = {},
                    onBack = {},
                    languageApplies = true,
                )
            }
        }

        onNodeWithTag(SettingsTags.LANGUAGE_NOTICE).assertDoesNotExist()
    }

    // ─────── features/mapa_sin_senal.feature, slice 3: el mapa de la región ───────

    private fun ComposeUiTest.showOfflineMap(
        state: OfflineMapState,
        onDownload: () -> Unit = {},
        onDelete: () -> Unit = {},
    ) {
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.DEFAULT,
                    language = LanguagePreference.DEFAULT,
                    onChooseTheme = {},
                    onChooseLanguage = {},
                    onBack = {},
                    offlineMap = state,
                    onDownloadOfflineMap = onDownload,
                    onDeleteOfflineMap = onDelete,
                )
            }
        }
    }

    @Test
    fun `donde no hay mapa no sale la seccion`() = runComposeUiTest {
        showOfflineMap(OfflineMapState.Unavailable)

        onNodeWithTag(SettingsTags.OFFLINE_MAP).assertDoesNotExist()
    }

    @Test
    fun `sin bajar ofrece descargarlo diciendo cuanto pesa`() = runComposeUiTest {
        var downloads = 0
        showOfflineMap(OfflineMapState.Missing, onDownload = { downloads++ })

        onNodeWithTag(SettingsTags.OFFLINE_MAP_DOWNLOAD).performScrollTo()
            .assertTextEquals("Descargar (14 MB)")
            .performClick()

        assertEquals(1, downloads)
    }

    @Test
    fun `mientras baja ensena cuanto lleva y no ofrece descargar otra vez`() = runComposeUiTest {
        showOfflineMap(OfflineMapState.Downloading(downloadedBytes = 7_100_000, totalBytes = 14_296_342))

        onNodeWithTag(SettingsTags.OFFLINE_MAP_PROGRESS).performScrollTo().assertExists()
        onNodeWithText("Descargando: 7 de 14 MB").assertExists()
        onNodeWithTag(SettingsTags.OFFLINE_MAP_DOWNLOAD).assertDoesNotExist()
    }

    @Test
    fun `guardado lo dice y se puede borrar`() = runComposeUiTest {
        var deletes = 0
        showOfflineMap(OfflineMapState.Ready, onDelete = { deletes++ })

        onNodeWithTag(SettingsTags.OFFLINE_MAP_DELETE).performScrollTo().performClick()

        assertEquals(1, deletes)
        onNodeWithTag(SettingsTags.OFFLINE_MAP_DOWNLOAD).assertDoesNotExist()
    }

    @Test
    fun `si fallo lo dice y se puede reintentar`() = runComposeUiTest {
        var downloads = 0
        showOfflineMap(OfflineMapState.Failed, onDownload = { downloads++ })

        onNodeWithTag(SettingsTags.OFFLINE_MAP_DOWNLOAD).performScrollTo()
            .assertTextEquals("Reintentar")
            .performClick()

        assertEquals(1, downloads)
    }

    // ─────── features/mapa_sin_senal.feature, slice 5: el relieve y el estilo del mapa ───────

    private fun ComposeUiTest.showRelief(
        region: OfflineMapState,
        relief: OfflineMapState,
        mapStyle: MapStylePreference = MapStylePreference.DEFAULT,
        onDownload: () -> Unit = {},
        onDelete: () -> Unit = {},
        onChooseMapStyle: (MapStylePreference) -> Unit = {},
    ) {
        setContent {
            HazloSanoTheme {
                SettingsContent(
                    theme = ThemePreference.DEFAULT,
                    language = LanguagePreference.DEFAULT,
                    onChooseTheme = {},
                    onChooseLanguage = {},
                    onBack = {},
                    offlineMap = region,
                    reliefMap = relief,
                    onDownloadReliefMap = onDownload,
                    onDeleteReliefMap = onDelete,
                    mapStyle = mapStyle,
                    onChooseMapStyle = onChooseMapStyle,
                )
            }
        }
    }

    /** La lista sólo compone lo que se ve: el estilo del mapa, al final, hay que ir a buscarlo. */
    private fun ComposeUiTest.scrollTo(tag: String): SemanticsNodeInteraction {
        onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
        return onNodeWithTag(tag)
    }

    // El relieve se dibuja sobre el mapa de la región: sin él no hay sobre qué.
    @Test
    fun `sin el mapa de la region no ofrece el relieve ni el estilo`() = runComposeUiTest {
        showRelief(region = OfflineMapState.Missing, relief = OfflineMapState.Missing)

        onNodeWithTag(SettingsTags.OFFLINE_MAP).assertExists()
        onNodeWithTag(SettingsTags.RELIEF_MAP).assertDoesNotExist()
        onNodeWithTag(SettingsTags.MAP_STYLE_GROUP).assertDoesNotExist()
    }

    @Test
    fun `con el de la region guardado ofrece bajar el relieve diciendo cuanto pesa`() = runComposeUiTest {
        var downloads = 0
        showRelief(region = OfflineMapState.Ready, relief = OfflineMapState.Missing, onDownload = { downloads++ })

        onNodeWithTag(SettingsTags.RELIEF_MAP_DOWNLOAD).performScrollTo()
            .assertTextEquals("Descargar (24 MB)")
            .performClick()

        assertEquals(1, downloads)
        onNodeWithTag(SettingsTags.MAP_STYLE_GROUP).assertDoesNotExist()
    }

    @Test
    fun `mientras baja el relieve ensena cuanto lleva del total`() = runComposeUiTest {
        showRelief(
            region = OfflineMapState.Ready,
            relief = OfflineMapState.Downloading(downloadedBytes = 12_400_000, totalBytes = 24_908_847),
        )

        onNodeWithTag(SettingsTags.RELIEF_MAP_PROGRESS).performScrollTo().assertExists()
        onNodeWithText("Descargando: 12 de 24 MB").assertExists()
    }

    @Test
    fun `con el relieve guardado se puede borrar y elegir el estilo`() = runComposeUiTest {
        var deletes = 0
        val chosen = mutableListOf<MapStylePreference>()
        showRelief(
            region = OfflineMapState.Ready,
            relief = OfflineMapState.Ready,
            onDelete = { deletes++ },
            onChooseMapStyle = { chosen += it },
        )

        onNodeWithTag(SettingsTags.RELIEF_MAP_DELETE).performScrollTo().performClick()
        scrollTo(SettingsTags.mapStyleOption(MapStylePreference.STREETS)).assertIsSelected()
        scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).performClick()

        assertEquals(1, deletes)
        assertEquals(listOf(MapStylePreference.RELIEF), chosen)
    }

    // Con el ViewModel de verdad: elegir el estilo llega al almacén y vuelve marcado a la pantalla.
    @Test
    fun `elegir relieve en la pantalla se guarda y sale marcado`() = runComposeUiTest {
        val settings = InMemoryAppSettingsRepository
        try {
            setContent {
                HazloSanoTheme {
                    SettingsScreen(
                        onBack = {},
                        viewModel = SettingsViewModel(settings, offlineMap = SavedMap(), reliefMap = SavedMap()),
                    )
                }
            }

            scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).performClick()

            scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).assertIsSelected()
            assertEquals(MapStylePreference.RELIEF, runBlocking { settings.mapStylePreference().first() })
        } finally {
            runBlocking { settings.setMapStylePreference(MapStylePreference.DEFAULT) }
        }
    }

    @Test
    fun `el estilo guardado es el que sale marcado`() = runComposeUiTest {
        showRelief(region = OfflineMapState.Ready, relief = OfflineMapState.Ready, mapStyle = MapStylePreference.RELIEF)

        scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).assertIsSelected()
    }
}

/** Un mapa ya guardado en el teléfono. */
private class SavedMap : OfflineMapRepository {
    override val state: StateFlow<OfflineMapState> = MutableStateFlow(OfflineMapState.Ready)

    override fun download(): Unit = Unit

    override fun delete(): Unit = Unit
}
