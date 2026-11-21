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
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.hazlosano.core.util.map.MapConstants
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.MapStylePreference
import com.hazlosano.domain.settings.ThemePreference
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
import hazlosano.app.shared.generated.resources.settings_offline_map_delete
import hazlosano.app.shared.generated.resources.settings_offline_map_description
import hazlosano.app.shared.generated.resources.settings_offline_map_download
import hazlosano.app.shared.generated.resources.settings_offline_map_downloading
import hazlosano.app.shared.generated.resources.settings_offline_map_failed
import hazlosano.app.shared.generated.resources.settings_offline_map_ready
import hazlosano.app.shared.generated.resources.settings_offline_map_retry
import hazlosano.app.shared.generated.resources.settings_offline_map_title
import hazlosano.app.shared.generated.resources.settings_map_style_relief
import hazlosano.app.shared.generated.resources.settings_map_style_relief_description
import hazlosano.app.shared.generated.resources.settings_map_style_streets
import hazlosano.app.shared.generated.resources.settings_map_style_streets_description
import hazlosano.app.shared.generated.resources.settings_map_style_title
import hazlosano.app.shared.generated.resources.settings_relief_description
import hazlosano.app.shared.generated.resources.settings_relief_ready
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
    const val OFFLINE_MAP: String = "settings_offline_map"
    const val OFFLINE_MAP_DOWNLOAD: String = "settings_offline_map_download"
    const val OFFLINE_MAP_PROGRESS: String = "settings_offline_map_progress"
    const val OFFLINE_MAP_DELETE: String = "settings_offline_map_delete"
    const val RELIEF_MAP: String = "settings_relief_map"
    const val RELIEF_MAP_DOWNLOAD: String = "settings_relief_map_download"
    const val RELIEF_MAP_PROGRESS: String = "settings_relief_map_progress"
    const val RELIEF_MAP_DELETE: String = "settings_relief_map_delete"
    const val MAP_STYLE_GROUP: String = "settings_map_style_group"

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
    val offlineMap by viewModel.offlineMapState.collectAsState()
    val reliefMap by viewModel.reliefMapState.collectAsState()
    val mapStyle by viewModel.mapStylePreference.collectAsState()

    SettingsContent(
        theme = theme,
        language = language,
        onChooseTheme = viewModel::chooseTheme,
        onChooseLanguage = viewModel::chooseLanguage,
        onBack = onBack,
        modifier = modifier,
        offlineMap = offlineMap,
        onDownloadOfflineMap = viewModel::downloadOfflineMap,
        onDeleteOfflineMap = viewModel::deleteOfflineMap,
        reliefMap = reliefMap,
        onDownloadReliefMap = viewModel::downloadReliefMap,
        onDeleteReliefMap = viewModel::deleteReliefMap,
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
    /** El mapa para usar sin señal. Donde no hay mapa ([OfflineMapState.Unavailable]) no se enseña. */
    offlineMap: OfflineMapState = OfflineMapState.Unavailable,
    onDownloadOfflineMap: () -> Unit = {},
    onDeleteOfflineMap: () -> Unit = {},
    /** El relieve. Se dibuja sobre el mapa de la región, así que sólo se ofrece con ése guardado. */
    reliefMap: OfflineMapState = OfflineMapState.Unavailable,
    onDownloadReliefMap: () -> Unit = {},
    onDeleteReliefMap: () -> Unit = {},
    /** Se elige con el relieve guardado: antes, las calles son lo único que hay. */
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

            if (offlineMap != OfflineMapState.Unavailable) {
                item {
                    SectionHeader(
                        title = stringResource(Res.string.settings_offline_map_title),
                        modifier = Modifier.padding(horizontal = HazloSpaces.gutter),
                    )
                }
                item {
                    MapDownloadCard(
                        download = REGION_DOWNLOAD,
                        state = offlineMap,
                        onDownload = onDownloadOfflineMap,
                        onDelete = onDeleteOfflineMap,
                    )
                }
                if (offlineMap == OfflineMapState.Ready && reliefMap != OfflineMapState.Unavailable) {
                    item {
                        MapDownloadCard(
                            download = RELIEF_DOWNLOAD,
                            state = reliefMap,
                            onDownload = onDownloadReliefMap,
                            onDelete = onDeleteReliefMap,
                        )
                    }
                }
            }

            if (offlineMap == OfflineMapState.Ready && reliefMap == OfflineMapState.Ready) {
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

/** Lo que cambia entre bajar un mapa y otro: qué se dice de él, cuánto pesa y cómo se le busca en las pruebas. */
private class MapDownload(
    val description: StringResource,
    val ready: StringResource,
    val bytes: Long,
    val cardTag: String,
    val downloadTag: String,
    val progressTag: String,
    val deleteTag: String,
)

private val REGION_DOWNLOAD = MapDownload(
    description = Res.string.settings_offline_map_description,
    ready = Res.string.settings_offline_map_ready,
    bytes = MapConstants.REGION_MAP_BYTES,
    cardTag = SettingsTags.OFFLINE_MAP,
    downloadTag = SettingsTags.OFFLINE_MAP_DOWNLOAD,
    progressTag = SettingsTags.OFFLINE_MAP_PROGRESS,
    deleteTag = SettingsTags.OFFLINE_MAP_DELETE,
)

private val RELIEF_DOWNLOAD = MapDownload(
    description = Res.string.settings_relief_description,
    ready = Res.string.settings_relief_ready,
    bytes = MapConstants.RELIEF_MAP_BYTES + MapConstants.CONTOURS_MAP_BYTES,
    cardTag = SettingsTags.RELIEF_MAP,
    downloadTag = SettingsTags.RELIEF_MAP_DOWNLOAD,
    progressTag = SettingsTags.RELIEF_MAP_PROGRESS,
    deleteTag = SettingsTags.RELIEF_MAP_DELETE,
)

/** Bajar, ver cómo va y borrar un mapa para usar sin señal: el de la región o su relieve. */
@Composable
private fun MapDownloadCard(
    download: MapDownload,
    state: OfflineMapState,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(HazloShapes.card),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HazloSpaces.gutter)
            .testTag(download.cardTag),
    ) {
        Column(
            modifier = Modifier.padding(HazloSpaces.md),
            verticalArrangement = Arrangement.spacedBy(HazloSpaces.sm),
        ) {
            Text(
                text = stringResource(download.description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            when (state) {
                OfflineMapState.Missing -> Button(
                    onClick = onDownload,
                    modifier = Modifier.testTag(download.downloadTag),
                ) {
                    Text(stringResource(Res.string.settings_offline_map_download, download.bytes.megabytes()))
                }

                is OfflineMapState.Downloading -> {
                    LinearProgressIndicator(
                        progress = { state.percent / 100f },
                        modifier = Modifier.fillMaxWidth().testTag(download.progressTag),
                    )
                    Text(
                        text = stringResource(
                            Res.string.settings_offline_map_downloading,
                            state.downloadedBytes.megabytes(),
                            state.totalBytes.megabytes(),
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                OfflineMapState.Ready -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(download.ready),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag(download.deleteTag),
                    ) {
                        Text(stringResource(Res.string.settings_offline_map_delete))
                    }
                }

                OfflineMapState.Failed -> {
                    Text(
                        text = stringResource(Res.string.settings_offline_map_failed),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(
                        onClick = onDownload,
                        modifier = Modifier.testTag(download.downloadTag),
                    ) {
                        Text(stringResource(Res.string.settings_offline_map_retry))
                    }
                }

                OfflineMapState.Unavailable -> Unit
            }
        }
    }
}

/** Megas enteros, hacia abajo: «14 MB» y no «14.3 MB», que es lo que se lee en un botón. */
private fun Long.megabytes(): Int = (this / 1_000_000).toInt()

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
