package com.hazlosano.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * `features/grabacion_sin_perdidas.feature`, slice 4, el escenario `@androidTest`: «Permitir» en el
 * aviso de batería lleva al diálogo del sistema, y aceptarlo saca al app del ahorro de batería.
 */
@RunWith(AndroidJUnit4::class)
class BatteryExemptionTest {

    private val app = HazloSanoApp()

    @Before
    fun setUp() {
        app.startClean()
        app.grantRecordingPermissions()
    }

    @After
    fun tearDown() {
        app.stopAnyRecording()
    }

    @Test
    fun permitir_lleva_al_dialogo_del_sistema_y_aceptarlo_exime_al_app() {
        assertFalse(app.isExemptFromBatteryOptimization())
        app.launch()
        app.openTracker()
        app.startRecording()

        app.await(By.text("Que tu salida no se corte"))
        app.await(By.text("Permitir")).click()
        // El diálogo es de Ajustes y viene en el idioma del emulador.
        app.await(By.pkg("com.android.settings").text("Allow")).click()

        assertTrue(
            HazloSanoApp.awaitValue(10_000) { app.isExemptFromBatteryOptimization().takeIf { it } } == true,
            "el sistema sigue optimizando la batería de Hazlo Sano",
        )
        // Y se vuelve al tracker, que sigue grabando.
        app.await(By.text("Detener"))
    }
}
