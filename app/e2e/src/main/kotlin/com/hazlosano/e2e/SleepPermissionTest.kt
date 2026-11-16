package com.hazlosano.e2e

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.hazlosano.e2e.HazloSanoApp.Companion.ACTIVITY_RECOGNITION
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * `features/arranque_rapido.feature`, slice 2, como lo vive una persona: abrir el app no pregunta
 * nada, y el permiso de Actividad Física se pide desde la tarjeta de Sueño.
 *
 * El diálogo es del sistema y viene en el idioma del emulador (inglés): se reconoce por el id de sus
 * botones, que es el mismo en cualquier idioma.
 */
@RunWith(AndroidJUnit4::class)
class SleepPermissionTest {

    private val app = HazloSanoApp()
    private val cardTitle = By.text("Mide tu sueño sin hacer nada")
    private val permissionDialog = By.pkg(Pattern.compile(".*permissioncontroller"))
    private val allow = By.res(Pattern.compile(".*:id/permission_allow_button"))
    private val deny = By.res(Pattern.compile(".*:id/permission_deny(_and_dont_ask_again)?_button"))

    @Before
    fun setUp() {
        app.startClean()
    }

    @After
    fun tearDown() {
        app.device.pressHome()
    }

    @Test
    fun abrir_no_pregunta_nada_y_activar_desde_suenio_concede_el_permiso() {
        app.launch()
        app.bottomTab("Inicio")
        // Antes, el app pedía el permiso al abrir. Ahora no: se da un margen por si llegara tarde.
        SystemClock.sleep(3_000)
        assertNull(app.device.findObject(permissionDialog), "el app pidió un permiso al abrirse")

        app.bottomTab("Sueño").click()
        app.await(cardTitle)
        app.await(By.text("Activar")).click()
        app.await(allow).click()

        assertTrue(app.awaitGone(cardTitle), "la tarjeta sigue ahí con el permiso concedido")
        assertTrue(app.hasPermission(ACTIVITY_RECOGNITION))
    }

    @Test
    fun negado_dos_veces_queda_bloqueado_y_abrir_ajustes_lleva_a_los_del_app() {
        app.launch()
        app.bottomTab("Sueño").click()
        app.await(cardTitle)

        // Desde Android 11, la segunda negativa ya no deja volver a preguntar.
        repeat(2) {
            app.await(By.text("Activar")).click()
            app.await(deny).click()
            app.awaitGone(permissionDialog)
        }

        app.await(By.text("Abrir ajustes")).click()
        app.await(By.pkg("com.android.settings"))
        assertTrue(app.device.findObject(By.pkg("com.android.settings").text("Hazlo Sano")) != null, "los ajustes no son los de Hazlo Sano")
        assertFalse(app.hasPermission(ACTIVITY_RECOGNITION))
    }
}
