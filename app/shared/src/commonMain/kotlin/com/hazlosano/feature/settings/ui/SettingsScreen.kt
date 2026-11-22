package com.hazlosano.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.hazlosano.core.ui.components.atomic.HazloTopAppBar
import com.hazlosano.core.ui.components.atomic.SectionHeader
import com.hazlosano.core.ui.platformAppliesLanguage
import com.hazlosano.core.ui.theme.HazloShapes
import com.hazlosano.core.ui.theme.HazloSpaces
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.MapStylePreference
import com.hazlosano.domain.settings.ThemePreference
import com.hazlosano.feature.settings.presentation.RegionDownloads
import com.hazlosano.feature.settings.presentation.SettingsViewModel
import com.hazlosano.feature.settings.presentation.rememberSettingsViewModel
import hazlosano.app.shared.generated.resources.Res
import hazlosano.app.shared.generated.resources.settings_appearance_title
import hazlosano.app.shared.generated.resources.settings_language_english
import hazlosano.app.shared.generated.resources.settings_language_needs_restart
import hazlosano.app.shared.generated.resources.settings_language_spanish
import hazlosano.app.shared.generated.resources.settings_language_system
import hazlosano.app.shared.generated.resources.settings_language_system_description
import hazlosano.app.shared.generated.resources.settings_language_title
import hazlosano.app.shared.generated.resources.settings_map_style_relief
import hazlosano.app.shared.generated.resources.settings_map_style_relief_description
import hazlosano.app.shared.generated.resources.settings_map_style_streets
import hazlosano.app.shared.generated.resources.settings_map_style_streets_description
import hazlosano.app.shared.generated.resources.settings_map_style_title
import hazlosano.app.shared.generated.resources.settings_theme_dark
import hazlosano.app.shared.generated.resources.settings_theme_light
import hazlosano.app.shared.generated.resources.settings_theme_system
import hazlosano.app.shared.generated.resources.settings_theme_system_description
import hazlosano.app.shared.generated.resources.settings_title
import hazlosano.app.shared.generated.resources.top_app_bar_back
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Etiquetas de prueba: la pantalla se afirma por aquí y no por su redacción. */
object SettingsTags {
    const val THEME_GROUP: String = "settings_theme_group"
    const val LANGUAGE_GROUP: String = "settings_language_group"
    const val LANGUAGE_NOTICE: String = "settings_language_notice"
    const val MAP_STYLE_GROUP: String = "settings_map_style_group"

    /** La tarjeta de una región en «Mapa sin señal». */
    fun region(regionId: String): String = "settings_region_$regionId"

    /** Los controles de una descarga de la región: `streets` (sus calles) o `relief` (su relieve). */
    fun download(regionId: String, pack: String): String = "settings_region_${regionId}_${pack}_download"

    fun progress(regionId: String, pack: String): String = "settings_region_${regionId}_${pack}_progress"

    fun delete(regionId: String, pack: String): String = "settings_region_${regionId}_${pack}_delete"

    fun themeOption(preference: ThemePreference): String = "settings_theme_${preference.name}"

    fun mapStyleOption(preference: MapStylePreference): String = "settings_map_style_${preference.name}"

    fun languageOption(preference: LanguagePreference): String =
        "settings_language_${preference.name}"
}

/** Los ajustes, cableados a su ViewModel. */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = rememberSettingsViewModel(),
) {
    val theme by viewModel.themePreference.collectAsState()
    val language by viewModel.languagePreference.collectAsState()
    val regions by viewModel.regions.collectAsState()
    val mapStyle by viewModel.mapStylePreference.collectAsState()
    // Al abrir Ajustes se pone al día el índice de regiones: es donde se ven.
    LaunchedEffect(viewModel) { viewModel.refreshRegions() }

    SettingsContent(
        theme = theme,
        language = language,
        onChooseTheme = viewModel::chooseTheme,
        onChooseLanguage = viewModel::chooseLanguage,
        onBack = onBack,
        modifier = modifier,
        regions = regions,
        regionActions = remember(viewModel) {
            RegionActions(
                downloadStreets = viewModel::downloadStreets,
                deleteStreets = viewModel::deleteStreets,
                downloadRelief = viewModel::downloadRelief,
                deleteRelief = viewModel::deleteRelief,
            )
        },
        mapStyle = mapStyle,
        onChooseMapStyle = viewModel::chooseMapStyle,
    )
}

/** Sin ViewModel, para poder componerla en un test con cualquier preferencia. */
@Composable
fun SettingsContent(
    theme: ThemePreference,
    language: LanguagePreference,
    onChooseTheme: (ThemePreference) -> Unit,
    onChooseLanguage: (LanguagePreference) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Si en esta plataforma elegir idioma cambia algo. Es parámetro y no una lectura directa para
     * poder componer en un test los dos casos, incluido el que la JVM del test nunca produce.
     */
    languageApplies: Boolean = platformAppliesLanguage,
    /** Las regiones que se pueden bajar para usar sin señal. Donde no hay mapa, ninguna: no se enseña. */
    regions: List<RegionDownloads> = emptyList(),
    regionActions: RegionActions = RegionActions(),
    mapStyle: MapStylePreference = MapStylePreference.DEFAULT,
    onChooseMapStyle: (MapStylePreference) -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        HazloTopAppBar(
            title = stringResource(Res.string.settings_title),
            showBackButton = true,
            onBackClick = onBack,
            backContentDescription = stringResource(Res.string.top_app_bar_back),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = HazloSpaces.md, bottom = HazloSpaces.xl),
            verticalArrangement = Arrangement.spacedBy(HazloSpaces.sm),
        ) {
            settingSection(
                titleRes = Res.string.settings_appearance_title,
                groupTag = SettingsTags.THEME_GROUP,
            ) {
                ThemePreference.entries.forEach { preference ->
                    SettingOption(
                        labelRes = preference.labelRes(),
                        descriptionRes = preference.descriptionRes(),
                        selected = theme == preference,
                        tag = SettingsTags.themeOption(preference),
                        onSelect = { onChooseTheme(preference) },
                    )
                }
            }

            settingSection(
                titleRes = Res.string.settings_language_title,
                groupTag = SettingsTags.LANGUAGE_GROUP,
            ) {
                LanguagePreference.entries.forEach { preference ->
                    SettingOption(
                        labelRes = preference.labelRes(),
                        descriptionRes = preference.descriptionRes(),
                        selected = language == preference,
                        tag = SettingsTags.languageOption(preference),
                        onSelect = { onChooseLanguage(preference) },
                    )
                }
            }

            // Se dice en la pantalla en vez de dejar tres opciones que se marcan y no hacen nada.
            if (!languageApplies) {
                item {
                    Text(
                        text = stringResource(Res.string.settings_language_needs_restart),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = HazloSpaces.gutter)
                            .testTag(SettingsTags.LANGUAGE_NOTICE),
                    )
                }
            }

            offlineMapsSection(regions, regionActions)

            // El relieve se elige donde haya alguno bajado: antes, las calles son lo único que hay.
            if (regions.any { it.streets == OfflineMapState.Ready && it.relief == OfflineMapState.Ready }) {
                settingSection(
                    titleRes = Res.string.settings_map_style_title,
                    groupTag = SettingsTags.MAP_STYLE_GROUP,
                ) {
                    MapStylePreference.entries.forEach { preference ->
                        SettingOption(
                            labelRes = preference.labelRes(),
                            descriptionRes = preference.descriptionRes(),
                            selected = mapStyle == preference,
                            tag = SettingsTags.mapStyleOption(preference),
                            onSelect = { onChooseMapStyle(preference) },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Un bloque de ajuste: su encabezado y su grupo de opciones excluyentes.
 *
 * Existe para que el idioma no fuera un segundo copiar-pegar del tema. El `selectableGroup` es lo
 * que hace que un lector de pantalla anuncie «1 de 3» en vez de tres interruptores sueltos.
 */
private fun LazyListScope.settingSection(
    titleRes: StringResource,
    groupTag: String,
    options: @Composable () -> Unit,
) {
    item {
        SectionHeader(
            title = stringResource(titleRes),
            modifier = Modifier.padding(horizontal = HazloSpaces.gutter),
        )
    }
    item {
        Surface(
            shape = RoundedCornerShape(HazloShapes.card),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = HazloSpaces.gutter)
                .selectableGroup()
                .testTag(groupTag),
        ) {
            Column { options() }
        }
    }
}

@Composable
private fun SettingOption(
    labelRes: StringResource,
    descriptionRes: StringResource?,
    selected: Boolean,
    tag: String,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // Toda la fila selecciona, no sólo el círculo: un objetivo de 24 dp es incómodo en un
            // teléfono y no hay nada más en la fila que pueda querer el toque.
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = HazloSpaces.md, vertical = HazloSpaces.sm)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.padding(start = HazloSpaces.sm)) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = MaterialTheme.colorScheme.onSurface,
            )
            descriptionRes?.let {
                Text(
                    text = stringResource(it),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun ThemePreference.labelRes(): StringResource = when (this) {
    ThemePreference.SYSTEM -> Res.string.settings_theme_system
    ThemePreference.LIGHT -> Res.string.settings_theme_light
    ThemePreference.DARK -> Res.string.settings_theme_dark
}

private fun ThemePreference.descriptionRes(): StringResource? = when (this) {
    ThemePreference.SYSTEM -> Res.string.settings_theme_system_description
    else -> null
}

private fun LanguagePreference.labelRes(): StringResource = when (this) {
    LanguagePreference.SYSTEM -> Res.string.settings_language_system
    LanguagePreference.SPANISH -> Res.string.settings_language_spanish
    LanguagePreference.ENGLISH -> Res.string.settings_language_english
}

private fun LanguagePreference.descriptionRes(): StringResource? = when (this) {
    LanguagePreference.SYSTEM -> Res.string.settings_language_system_description
    else -> null
}

private fun MapStylePreference.labelRes(): StringResource = when (this) {
    MapStylePreference.STREETS -> Res.string.settings_map_style_streets
    MapStylePreference.RELIEF -> Res.string.settings_map_style_relief
}

private fun MapStylePreference.descriptionRes(): StringResource = when (this) {
    MapStylePreference.STREETS -> Res.string.settings_map_style_streets_description
    MapStylePreference.RELIEF -> Res.string.settings_map_style_relief_description
}
