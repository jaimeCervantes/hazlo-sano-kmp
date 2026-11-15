package com.hazlosano.data.sleep

import android.Manifest
import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.hazlosano.awaitOnMainLooper
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * `features/arranque_rapido.feature`, slice 2: sin el permiso de Actividad Física el monitor de sueño
 * no arranca, y con él programa su refresco.
 */
@RunWith(RobolectricTestRunner::class)
class SleepMonitorTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    private fun scheduledRefreshes(): Int =
        WorkManager.getInstance(app).getWorkInfosForUniqueWork("sleep_monitor_refresh").get().size

    @Test
    fun `sin el permiso no arranca ni programa nada`() {
        shadowOf(app).denyPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        assertFalse(SleepMonitor.hasPermission(app))
        SleepMonitor.startIfPermitted(app)

        Thread.sleep(200)
        assertEquals(0, scheduledRefreshes())
    }

    @Test
    fun `con el permiso programa el refresco cada 6 horas`() {
        shadowOf(app).grantPermissions(Manifest.permission.ACTIVITY_RECOGNITION)

        assertTrue(SleepMonitor.hasPermission(app))
        SleepMonitor.startIfPermitted(app)

        awaitOnMainLooper { scheduledRefreshes() == 1 }
    }

    @Test
    @Config(sdk = [28])
    fun `antes de Android 10 el permiso venia concedido al instalar`() {
        assertTrue(SleepMonitor.hasPermission(app))
    }
}
