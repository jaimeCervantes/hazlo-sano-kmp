package com.hazlosano.feature.sleep.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.hazlosano.data.sleep.SleepMonitor

private const val PERMISSION = Manifest.permission.ACTIVITY_RECOGNITION

@Composable
actual fun rememberSleepTrackingPermission(): SleepTrackingPermission {
    val context = LocalContext.current
    val permission = remember(context) { AndroidSleepTrackingPermission(context) }

    permission.launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> permission.onResult(granted) }

    // Al volver de los ajustes del app, el permiso puede haber cambiado sin pasar por el diálogo.
    LifecycleResumeEffect(permission) {
        permission.refresh()
        onPauseOrDispose { }
    }
    return permission
}

internal class AndroidSleepTrackingPermission(private val context: Context) : SleepTrackingPermission {

    lateinit var launcher: ManagedActivityResultLauncher<String, Boolean>

    /**
     * Android no dice si un permiso está bloqueado: un permiso nunca pedido y uno negado para siempre
     * se ven igual (`shouldShowRequestPermissionRationale` es falso en los dos). Sólo se distingue
     * tras pedirlo: si se niega y el sistema ya no ofrece explicarlo, está bloqueado. Por eso se
     * recuerda mientras el app sigue abierta; tras reiniciarla, el primer «Activar» vuelve a probar.
     */
    private var deniedForGood by mutableStateOf(false)
    private var granted by mutableStateOf(isGranted())

    override val state: SleepPermissionState
        get() = when {
            granted -> SleepPermissionState.GRANTED
            deniedForGood -> SleepPermissionState.BLOCKED
            else -> SleepPermissionState.CAN_ASK
        }

    override fun request() {
        launcher.launch(PERMISSION)
    }

    override fun openSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun onResult(isGranted: Boolean) {
        granted = isGranted
        if (isGranted) {
            SleepMonitor.start(context)
        } else {
            deniedForGood = context.findActivity()?.shouldShowRequestPermissionRationale(PERMISSION) == false
        }
    }

    fun refresh() {
        val now = isGranted()
        if (now && !granted) SleepMonitor.start(context)
        granted = now
    }

    private fun isGranted(): Boolean = SleepMonitor.hasPermission(context)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
