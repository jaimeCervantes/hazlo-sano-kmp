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
import com.hazlosano.domain.feature.movement.model.GeoBounds
import com.hazlosano.domain.feature.movement.model.MapPack
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.model.RemoteMapFile
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.feature.movement.repository.RegionCatalogRepository
import com.hazlosano.feature.settings.presentation.RegionDownloads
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

    // ─────── features/mapa_sin_senal.feature, slices 3 a 5: las regiones, su relieve y el estilo ───────

    private val tezonapa = region("tezonapa-cosolapa", "Tezonapa y Cosolapa", streets = 14_296_342, relief = 24_908_847)
    private val orizaba = region("orizaba-perote-xalapa", "Orizaba, Perote y Xalapa", streets = 19_183_264, relief = null)

    private fun ComposeUiTest.showRegions(
        vararg regions: RegionDownloads,
        mapStyle: MapStylePreference = MapStylePreference.DEFAULT,
        actions: RegionActions = RegionActions(),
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
                    regions = regions.toList(),
                    regionActions = actions,
                    mapStyle = mapStyle,
                    onChooseMapStyle = onChooseMapStyle,
                )
            }
        }
    }

    /** La lista sólo compone lo que se ve: lo que va al final hay que ir a buscarlo. */
    private fun ComposeUiTest.scrollTo(tag: String): SemanticsNodeInteraction {
        onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag(tag))
        return onNodeWithTag(tag)
    }

    @Test
    fun `donde no hay mapa no sale la seccion`() = runComposeUiTest {
        showRegions()

        onNodeWithText("Mapa sin señal").assertDoesNotExist()
    }

    @Test
    fun `cada region sale con su nombre y ofrece bajarla diciendo cuanto pesa`() = runComposeUiTest {
        val asked = mutableListOf<String>()
        showRegions(
            RegionDownloads(tezonapa, OfflineMapState.Missing, OfflineMapState.Missing),
            RegionDownloads(orizaba, OfflineMapState.Missing, OfflineMapState.Unavailable),
            actions = RegionActions(downloadStreets = { asked += it.id }),
        )

        scrollTo(SettingsTags.region("orizaba-perote-xalapa"))
        onNodeWithText("Orizaba, Perote y Xalapa").assertExists()
        scrollTo(SettingsTags.download("orizaba-perote-xalapa", "streets")).assertTextEquals("Descargar (19 MB)").performClick()
        scrollTo(SettingsTags.download("tezonapa-cosolapa", "streets")).assertTextEquals("Descargar (14 MB)")

        assertEquals(listOf("orizaba-perote-xalapa"), asked)
    }

    @Test
    fun `mientras baja ensena cuanto lleva y no ofrece descargar otra vez`() = runComposeUiTest {
        showRegions(RegionDownloads(tezonapa, OfflineMapState.Downloading(7_100_000, 14_296_342), OfflineMapState.Missing))

        scrollTo(SettingsTags.progress("tezonapa-cosolapa", "streets")).assertExists()
        onNodeWithText("Descargando: 7 de 14 MB").assertExists()
        onNodeWithTag(SettingsTags.download("tezonapa-cosolapa", "streets")).assertDoesNotExist()
    }

    @Test
    fun `guardada lo dice y se puede borrar`() = runComposeUiTest {
        val deleted = mutableListOf<String>()
        showRegions(
            RegionDownloads(tezonapa, OfflineMapState.Ready, OfflineMapState.Missing),
            actions = RegionActions(deleteStreets = { deleted += it.id }),
        )

        scrollTo(SettingsTags.delete("tezonapa-cosolapa", "streets")).performClick()

        assertEquals(listOf("tezonapa-cosolapa"), deleted)
    }

    @Test
    fun `si fallo lo dice y se puede reintentar`() = runComposeUiTest {
        val asked = mutableListOf<String>()
        showRegions(
            RegionDownloads(tezonapa, OfflineMapState.Failed, OfflineMapState.Missing),
            actions = RegionActions(downloadStreets = { asked += it.id }),
        )

        scrollTo(SettingsTags.download("tezonapa-cosolapa", "streets")).assertTextEquals("Reintentar").performClick()

        assertEquals(listOf("tezonapa-cosolapa"), asked)
    }

    // El relieve se dibuja sobre las calles de su región: sin ellas no hay sobre qué.
    @Test
    fun `sin las calles de la region no ofrece su relieve ni el estilo`() = runComposeUiTest {
        showRegions(RegionDownloads(tezonapa, OfflineMapState.Missing, OfflineMapState.Missing))

        scrollTo(SettingsTags.region("tezonapa-cosolapa"))
        onNodeWithTag(SettingsTags.download("tezonapa-cosolapa", "relief")).assertDoesNotExist()
        onNodeWithTag(SettingsTags.MAP_STYLE_GROUP).assertDoesNotExist()
    }

    @Test
    fun `una region sin relieve publicado no lo ofrece`() = runComposeUiTest {
        showRegions(RegionDownloads(orizaba, OfflineMapState.Ready, OfflineMapState.Unavailable))

        scrollTo(SettingsTags.delete("orizaba-perote-xalapa", "streets"))
        onNodeWithTag(SettingsTags.download("orizaba-perote-xalapa", "relief")).assertDoesNotExist()
    }

    @Test
    fun `con las calles guardadas ofrece bajar el relieve diciendo cuanto pesa`() = runComposeUiTest {
        val asked = mutableListOf<String>()
        showRegions(
            RegionDownloads(tezonapa, OfflineMapState.Ready, OfflineMapState.Missing),
            actions = RegionActions(downloadRelief = { asked += it.id }),
        )

        scrollTo(SettingsTags.download("tezonapa-cosolapa", "relief")).assertTextEquals("Descargar (24 MB)").performClick()

        assertEquals(listOf("tezonapa-cosolapa"), asked)
        onNodeWithTag(SettingsTags.MAP_STYLE_GROUP).assertDoesNotExist()
    }

    @Test
    fun `mientras baja el relieve ensena cuanto lleva del total`() = runComposeUiTest {
        showRegions(RegionDownloads(tezonapa, OfflineMapState.Ready, OfflineMapState.Downloading(12_400_000, 24_908_847)))

        scrollTo(SettingsTags.progress("tezonapa-cosolapa", "relief")).assertExists()
        onNodeWithText("Descargando: 12 de 24 MB").assertExists()
    }

    @Test
    fun `con el relieve guardado se puede borrar y elegir el estilo`() = runComposeUiTest {
        val deleted = mutableListOf<String>()
        val chosen = mutableListOf<MapStylePreference>()
        showRegions(
            RegionDownloads(tezonapa, OfflineMapState.Ready, OfflineMapState.Ready),
            actions = RegionActions(deleteRelief = { deleted += it.id }),
            onChooseMapStyle = { chosen += it },
        )

        scrollTo(SettingsTags.delete("tezonapa-cosolapa", "relief")).performClick()
        scrollTo(SettingsTags.mapStyleOption(MapStylePreference.STREETS)).assertIsSelected()
        scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).performClick()

        assertEquals(listOf("tezonapa-cosolapa"), deleted)
        assertEquals(listOf(MapStylePreference.RELIEF), chosen)
    }

    @Test
    fun `el estilo guardado es el que sale marcado`() = runComposeUiTest {
        showRegions(RegionDownloads(tezonapa, OfflineMapState.Ready, OfflineMapState.Ready), mapStyle = MapStylePreference.RELIEF)

        scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).assertIsSelected()
    }

    // Con el ViewModel de verdad: abrir la pantalla pone al día el índice, y elegir el estilo llega al
    // almacén y vuelve marcado.
    @Test
    fun `con el viewmodel abrir pone al dia el indice y elegir relieve se guarda`() = runComposeUiTest {
        val settings = InMemoryAppSettingsRepository
        val catalog = OneRegionCatalog(tezonapa)
        try {
            setContent {
                HazloSanoTheme {
                    SettingsScreen(onBack = {}, viewModel = SettingsViewModel(settings, catalog, SavedRegionMaps))
                }
            }

            scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).performClick()

            scrollTo(SettingsTags.mapStyleOption(MapStylePreference.RELIEF)).assertIsSelected()
            assertEquals(MapStylePreference.RELIEF, runBlocking { settings.mapStylePreference().first() })
            assertEquals(1, catalog.refreshes)
        } finally {
            runBlocking { settings.setMapStylePreference(MapStylePreference.DEFAULT) }
        }
    }
}

private fun region(id: String, name: String, streets: Long, relief: Long?): MapRegion = MapRegion(
    id = id,
    name = name,
    bounds = GeoBounds(18.0, -97.0, 19.0, -96.0),
    streets = MapPack(listOf(RemoteMapFile("region.pmtiles", "https://example.test/$id/region.pmtiles", streets))),
    relief = relief?.let { MapPack(listOf(RemoteMapFile("relieve.pmtiles", "https://example.test/$id/relieve.pmtiles", it))) },
)

private class OneRegionCatalog(region: MapRegion) : RegionCatalogRepository {
    override val regions: StateFlow<List<MapRegion>> = MutableStateFlow(listOf(region))
    var refreshes = 0

    override suspend fun refresh() {
        refreshes++
    }
}

/** Un mapa ya guardado en el teléfono. */
private object SavedMap : OfflineMapRepository {
    override val state: StateFlow<OfflineMapState> = MutableStateFlow(OfflineMapState.Ready)

    override fun download(): Unit = Unit

    override fun delete(): Unit = Unit
}

/** Todas las regiones con sus calles y su relieve ya bajados. */
private object SavedRegionMaps : OfflineRegionMaps {
    override fun streets(region: MapRegion): OfflineMapRepository = SavedMap

    override fun relief(region: MapRegion): OfflineMapRepository = SavedMap
}
