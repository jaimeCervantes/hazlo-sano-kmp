package com.hazlosano.e2e

import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.hazlosano.e2e.HazloSanoApp.Companion.awaitValue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * `features/grabacion_sin_perdidas.feature`, slice 2: Android mata el proceso que grababa.
 *
 * Se mata con `kill -9` como root, que es lo que hace el *low memory killer*: sin avisar, sin
 * `onDestroy`. Por eso necesita la imagen de Google APIs del emulador y no la de Play, que no deja ser
 * root.
 */
@RunWith(AndroidJUnit4::class)
class RecordingSurvivesProcessDeathTest {

    private val app = HazloSanoApp()

    @Before
    fun setUp() {
        app.startClean()
        app.grantRecordingPermissions()
        app.grant(HazloSanoApp.ACTIVITY_RECOGNITION)
    }

    @After
    fun tearDown() {
        app.stopAnyRecording()
    }

    /** El escenario `@androidTest`: el servicio vuelve solo, sin que nadie abra el app. */
    @Test
    fun con_la_excepcion_de_bateria_android_relanza_el_servicio_por_su_cuenta() {
        // Lo que deja haber contestado «Permitir» al aviso de batería: el tracker ya no lo ofrece.
        app.exemptFromBatteryOptimization()
        app.launch()
        app.openTracker()
        app.startRecording()

        val (shownBefore, readAt) = recordFor15Seconds()
        val killedPid = goHomeAndKill()

        val revivedPid = awaitValue(RESTART_TIMEOUT_MS) { app.pid()?.takeIf { it != killedPid } }
        assertNotNull(revivedPid, "Android no volvió a levantar el proceso")
        assertTrue(
            awaitValue(RESTART_TIMEOUT_MS) { app.recordingServiceIsForeground().takeIf { it } } == true,
            "el servicio no volvió a primer plano. Lo que dijo el sistema del app:\n${app.systemLogAbout(killedPid)}",
        )

        assertSameOutingContinues(shownBefore, readAt)
    }

    /**
     * Sin la excepción, Android 12+ puede prohibir al servicio relanzado volver a primer plano con
     * ubicación: entonces se apaga y deja lo escrito. Pase lo que pase en segundo plano, abrir el app
     * tiene que encontrar la misma salida, contando desde su inicio.
     */
    @Test
    fun sin_la_excepcion_de_bateria_la_salida_sigue_al_abrir_el_app() {
        app.launch()
        app.openTracker()
        app.startRecording()
        app.await(By.text("Que tu salida no se corte"))
        app.await(By.text("Ahora no")).click()

        val (shownBefore, readAt) = recordFor15Seconds()
        val killedPid = goHomeAndKill()

        // Lo que haga Android en segundo plano se anota, no se exige: es justo lo que puede variar.
        SystemClock.sleep(BACKGROUND_WAIT_MS)
        app.log(
            "sin excepción de batería, ${BACKGROUND_WAIT_MS / 1_000} s después de matarlo: " +
                "proceso=${app.pid() ?: "ninguno"}, servicio en primer plano=${app.recordingServiceIsForeground()}",
        )

        assertSameOutingContinues(shownBefore, readAt)
    }

    private fun recordFor15Seconds(): Pair<Long, Long> {
        SystemClock.sleep(15_000)
        return app.elapsedShown() to SystemClock.elapsedRealtime()
    }

    private fun goHomeAndKill(): String {
        app.device.pressHome()
        return app.killProcess()
    }

    /** El tiempo corre desde que empezó la salida, no desde que volvió. Una que reempezara marcaría ~0. */
    private fun assertSameOutingContinues(shownBefore: Long, readAt: Long) {
        app.launch()
        app.await(By.text("Detener"))
        val shownAfter = app.elapsedShown()
        val secondsAway = (SystemClock.elapsedRealtime() - readAt) / 1_000
        assertTrue(
            shownAfter >= shownBefore + secondsAway - TOLERANCE_SECONDS,
            "la salida volvió a empezar: marcaba $shownBefore s, pasaron $secondsAway s y ahora marca $shownAfter s",
        )
    }

    private companion object {
        const val RESTART_TIMEOUT_MS = 90_000L
        const val BACKGROUND_WAIT_MS = 30_000L
        const val TOLERANCE_SECONDS = 5
    }
}
