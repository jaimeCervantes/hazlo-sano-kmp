package com.hazlosano.feature.sleep.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.hazlosano.core.ui.components.atomic.LeafCard
import com.hazlosano.core.ui.theme.HazloSpaces
import hazlosano.app.shared.generated.resources.Res
import hazlosano.app.shared.generated.resources.sleep_permission_activate
import hazlosano.app.shared.generated.resources.sleep_permission_blocked_body
import hazlosano.app.shared.generated.resources.sleep_permission_body
import hazlosano.app.shared.generated.resources.sleep_permission_open_settings
import hazlosano.app.shared.generated.resources.sleep_permission_title
import org.jetbrains.compose.resources.stringResource

object SleepPermissionTags {
    const val CARD: String = "sleep_permission_card"
    const val ACTION: String = "sleep_permission_action"
}

/**
 * Explica para qué hace falta el permiso de Actividad Física y lo pide desde aquí.
 *
 * Con el permiso concedido no se pinta nada. Bloqueado, el botón lleva a los ajustes del app, porque
 * pedirlo otra vez no haría aparecer ningún diálogo.
 */
@Composable
fun SleepPermissionCard(
    state: SleepPermissionState,
    onActivate: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state == SleepPermissionState.GRANTED) return
    val blocked = state == SleepPermissionState.BLOCKED

    LeafCard(modifier = modifier.fillMaxWidth().testTag(SleepPermissionTags.CARD)) {
        Column(
            modifier = Modifier.padding(HazloSpaces.md),
            verticalArrangement = Arrangement.spacedBy(HazloSpaces.sm),
        ) {
            Text(
                text = stringResource(Res.string.sleep_permission_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(
                    if (blocked) Res.string.sleep_permission_blocked_body else Res.string.sleep_permission_body,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = if (blocked) onOpenSettings else onActivate,
                modifier = Modifier.testTag(SleepPermissionTags.ACTION),
            ) {
                Text(
                    stringResource(
                        if (blocked) Res.string.sleep_permission_open_settings else Res.string.sleep_permission_activate,
                    ),
                )
            }
        }
    }
}
