package com.hazlosano.feature.movement.tracker.ui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
actual fun rememberBatteryExemption(): BatteryExemption {
    val context = LocalContext.current
    return remember(context) { AndroidBatteryExemption(context) }
}

internal class AndroidBatteryExemption(private val context: Context) : BatteryExemption {

    override fun isNeeded(): Boolean {
        val power = context.getSystemService(PowerManager::class.java) ?: return false
        return !power.isIgnoringBatteryOptimizations(context.packageName)
    }

    /**
     * El diálogo directo del sistema, que se contesta con un toque. Algunos fabricantes no lo tienen;
     * entonces la lista general de optimización de batería, donde hay que buscar el app a mano.
     *
     * Pide `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, que Google Play revisa al publicar: lo admite para
     * apps cuya función principal se rompe sin él, y grabar una salida con la pantalla apagada es eso.
     */
    @SuppressLint("BatteryLife")
    override fun request() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
            .setData(Uri.parse("package:${context.packageName}"))
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        try {
            context.startActivity(direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            runCatching { context.startActivity(fallback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
