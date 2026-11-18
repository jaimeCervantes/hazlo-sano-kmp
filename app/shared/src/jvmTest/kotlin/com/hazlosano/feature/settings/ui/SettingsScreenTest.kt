package com.hazlosano.feature.settings.ui

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import com.hazlosano.core.ui.theme.HazloSanoTheme
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.settings.LanguagePreference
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
}
