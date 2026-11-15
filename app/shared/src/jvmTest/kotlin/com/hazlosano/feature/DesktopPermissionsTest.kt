package com.hazlosano.feature

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import com.hazlosano.feature.movement.tracker.ui.BatteryExemption
import com.hazlosano.feature.movement.tracker.ui.rememberBatteryExemption
import com.hazlosano.feature.sleep.ui.SleepPermissionState
import com.hazlosano.feature.sleep.ui.SleepTrackingPermission
import com.hazlosano.feature.sleep.ui.rememberSleepTrackingPermission
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** En escritorio nada corta la grabación por batería ni hace falta permiso para el sueño. */
@OptIn(ExperimentalTestApi::class)
class DesktopPermissionsTest {

    @Test
    fun `en escritorio no hay ahorro de bateria que esquivar ni permiso de sueno que pedir`() = runComposeUiTest {
        lateinit var battery: BatteryExemption
        lateinit var sleep: SleepTrackingPermission
        setContent {
            battery = rememberBatteryExemption()
            sleep = rememberSleepTrackingPermission()
        }

        assertFalse(battery.isNeeded())
        assertEquals(SleepPermissionState.GRANTED, sleep.state)
        // No hay diálogo del sistema detrás: pedirlos no hace nada ni falla.
        battery.request()
        sleep.request()
        sleep.openSettings()
    }
}
