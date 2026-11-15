package com.hazlosano.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Recorre lo que se usa al abrir el app para que Android lo precompile desde la instalación.
 *
 * Se corre con `.\gradlew.bat :app:androidApp:generateBaselineProfile` y el teléfono conectado; el
 * resultado se guarda en `app/androidApp/src/main/generated/baselineProfiles/` y va en el repositorio.
 *
 * Abre Inicio y pasa por las pestañas de los pilares, que es lo que se toca nada más entrar. El
 * tracker queda fuera: pide permisos de ubicación y arranca un servicio, y eso no es arranque.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun abrirInicioYRecorrerLosPilares() = rule.collect(
        packageName = PACKAGE,
        includeInStartupProfile = true,
    ) {
        // Sin esto, el diálogo del permiso de Actividad Física taparía las pestañas.
        device.executeShellCommand("pm grant $PACKAGE android.permission.ACTIVITY_RECOGNITION")

        pressHome()
        startActivityAndWait()
        device.wait(Until.hasObject(By.text("Inicio")), TIMEOUT_MILLIS)

        for (pillar in listOf("Sueño", "Alimentación", "Movimiento", "Mente", "Inicio")) {
            device.findObject(By.text(pillar))?.click()
            device.waitForIdle()
        }
    }

    private companion object {
        const val PACKAGE = "com.hazlosano"
        const val TIMEOUT_MILLIS = 10_000L
    }
}
