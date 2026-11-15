package com.hazlosano.feature

import android.Manifest
import android.app.Application
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import com.hazlosano.feature.movement.tracker.ui.AndroidBatteryExemption
import com.hazlosano.feature.sleep.ui.AndroidSleepTrackingPermission
import com.hazlosano.feature.sleep.ui.SleepPermissionState
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Los dos permisos que el app pide a Android: que el ahorro de batería no corte la grabación
 * (`grabacion_sin_perdidas.feature`, slice 4) y Actividad Física para el sueño
 * (`arranque_rapido.feature`, slice 2). El diálogo en sí es del sistema: aquí, el estado que se lee y
 * a dónde lleva cada botón.
 */
@RunWith(RobolectricTestRunner::class)
class AndroidPermissionsTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @Test
    fun `el ahorro de bateria hace falta esquivarlo mientras el sistema optimice el app`() {
        val power = shadowOf(app.getSystemService(Context.POWER_SERVICE) as PowerManager)
        val battery = AndroidBatteryExemption(app)

        power.setIgnoringBatteryOptimizations(app.packageName, false)
        assertTrue(battery.isNeeded())

        power.setIgnoringBatteryOptimizations(app.packageName, true)
        assertFalse(battery.isNeeded())
    }

    @Test
    fun `Permitir lleva al dialogo del sistema para Hazlo Sano`() {
        AndroidBatteryExemption(app).request()

        val opened = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, opened.action)
        assertEquals("package:${app.packageName}", opened.dataString)
    }

    @Test
    fun `sin el permiso de Actividad Fisica se puede pedir, y concedido deja de hacer falta`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        val permission = AndroidSleepTrackingPermission(app)
        assertEquals(SleepPermissionState.CAN_ASK, permission.state)

        // Concedido en los ajustes del app: se nota al volver, sin pasar por el diálogo.
        shadowOf(app).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        permission.refresh()

        assertEquals(SleepPermissionState.GRANTED, permission.state)
    }

    @Test
    fun `negado sin que el sistema ofrezca explicarlo queda bloqueado`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val permission = AndroidSleepTrackingPermission(activity)

        permission.onResult(isGranted = false)

        assertEquals(SleepPermissionState.BLOCKED, permission.state)
    }

    @Test
    fun `negado una vez, si el sistema todavia lo explica, se puede volver a pedir`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        shadowOf(activity.packageManager).setShouldShowRequestPermissionRationale(
            Manifest.permission.ACTIVITY_RECOGNITION,
            true,
        )
        val permission = AndroidSleepTrackingPermission(activity)

        permission.onResult(isGranted = false)

        assertEquals(SleepPermissionState.CAN_ASK, permission.state)
    }

    @Test
    fun `concedido desde el dialogo queda concedido`() {
        val permission = AndroidSleepTrackingPermission(app)

        permission.onResult(isGranted = true)

        assertEquals(SleepPermissionState.GRANTED, permission.state)
    }

    @Test
    fun `Abrir ajustes lleva a los ajustes de Hazlo Sano`() {
        AndroidSleepTrackingPermission(app).openSettings()

        val opened = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened.action)
        assertEquals("package:${app.packageName}", opened.dataString)
    }
}
