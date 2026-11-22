package com.hazlosano.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import com.hazlosano.core.ui.components.atomic.SectionHeader
import com.hazlosano.core.ui.theme.HazloShapes
import com.hazlosano.core.ui.theme.HazloSpaces
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.feature.settings.presentation.RegionDownloads
import hazlosano.app.shared.generated.resources.Res
import hazlosano.app.shared.generated.resources.settings_offline_map_delete
import hazlosano.app.shared.generated.resources.settings_offline_map_description
import hazlosano.app.shared.generated.resources.settings_offline_map_download
import hazlosano.app.shared.generated.resources.settings_offline_map_downloading
import hazlosano.app.shared.generated.resources.settings_offline_map_failed
import hazlosano.app.shared.generated.resources.settings_offline_map_ready
import hazlosano.app.shared.generated.resources.settings_offline_map_retry
import hazlosano.app.shared.generated.resources.settings_offline_map_title
import hazlosano.app.shared.generated.resources.settings_relief_description
import hazlosano.app.shared.generated.resources.settings_relief_ready
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Qué se le puede hacer a cada región desde Ajustes. */
class RegionActions(
    val downloadStreets: (MapRegion) -> Unit = {},
    val deleteStreets: (MapRegion) -> Unit = {},
    val downloadRelief: (MapRegion) -> Unit = {},
    val deleteRelief: (MapRegion) -> Unit = {},
)

/**
 * La sección «Mapa sin señal»: una tarjeta por región del índice, con sus calles y, ya bajadas
 * ellas, su relieve (que se dibuja encima). Donde no hay mapa el índice viene vacío y no sale.
 */
internal fun LazyListScope.offlineMapsSection(regions: List<RegionDownloads>, actions: RegionActions) {
    if (regions.isEmpty()) return
    item {
        SectionHeader(
            title = stringResource(Res.string.settings_offline_map_title),
            modifier = Modifier.padding(horizontal = HazloSpaces.gutter),
        )
    }
    item {
        Text(
            text = stringResource(Res.string.settings_offline_map_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = HazloSpaces.gutter),
        )
    }
    regions.forEach { item -> item(key = item.region.id) { RegionCard(item, actions) } }
}

@Composable
private fun RegionCard(item: RegionDownloads, actions: RegionActions) {
    val region = item.region
    Surface(
        shape = RoundedCornerShape(HazloShapes.card),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HazloSpaces.gutter)
            .testTag(SettingsTags.region(region.id)),
    ) {
        Column(
            modifier = Modifier.padding(HazloSpaces.md),
            verticalArrangement = Arrangement.spacedBy(HazloSpaces.sm),
        ) {
            Text(
                text = region.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            DownloadControls(
                state = item.streets,
                bytes = region.streets.bytes,
                ready = Res.string.settings_offline_map_ready,
                tags = DownloadTags(region.id, "streets"),
                onDownload = { actions.downloadStreets(region) },
                onDelete = { actions.deleteStreets(region) },
            )
            val relief = region.relief
            if (item.streets == OfflineMapState.Ready && relief != null && item.relief != OfflineMapState.Unavailable) {
                HorizontalDivider()
                Text(
                    text = stringResource(Res.string.settings_relief_description),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DownloadControls(
                    state = item.relief,
                    bytes = relief.bytes,
                    ready = Res.string.settings_relief_ready,
                    tags = DownloadTags(region.id, "relief"),
                    onDownload = { actions.downloadRelief(region) },
                    onDelete = { actions.deleteRelief(region) },
                )
            }
        }
    }
}

/** Cómo encuentran las pruebas cada control de una descarga: por región y por paquete. */
internal class DownloadTags(regionId: String, pack: String) {
    val download: String = SettingsTags.download(regionId, pack)
    val progress: String = SettingsTags.progress(regionId, pack)
    val delete: String = SettingsTags.delete(regionId, pack)
}

/** Bajar, ver cómo va y borrar una descarga: las calles de una región o su relieve. */
@Composable
private fun DownloadControls(
    state: OfflineMapState,
    bytes: Long,
    ready: StringResource,
    tags: DownloadTags,
    onDownload: () -> Unit,
    onDelete: () -> Unit,
) {
    when (state) {
        OfflineMapState.Missing -> Button(onClick = onDownload, modifier = Modifier.testTag(tags.download)) {
            Text(stringResource(Res.string.settings_offline_map_download, bytes.megabytes()))
        }

        is OfflineMapState.Downloading -> {
            LinearProgressIndicator(
                progress = { state.percent / 100f },
                modifier = Modifier.fillMaxWidth().testTag(tags.progress),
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
                text = stringResource(ready),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDelete, modifier = Modifier.testTag(tags.delete)) {
                Text(stringResource(Res.string.settings_offline_map_delete))
            }
        }

        OfflineMapState.Failed -> {
            Text(
                text = stringResource(Res.string.settings_offline_map_failed),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Button(onClick = onDownload, modifier = Modifier.testTag(tags.download)) {
                Text(stringResource(Res.string.settings_offline_map_retry))
            }
        }

        OfflineMapState.Unavailable -> Unit
    }
}

/** Megas enteros, hacia abajo: «14 MB» y no «14.3 MB», que es lo que se lee en un botón. */
private fun Long.megabytes(): Int = (this / 1_000_000).toInt()
