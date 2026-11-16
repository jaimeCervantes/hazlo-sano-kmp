package com.hazlosano.e2e

import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * `features/grabacion_sin_perdidas.feature`, slice 2, el escenario `@androidTest`: Android mata el
 * proceso que grababa y vuelve a levantar el servicio por su cuenta, sin que nadie abra el app.
 *
 * Se mata con `kill -9` como root, que es lo que hace el *low memory killer*: sin avisar, sin
 * `onDestroy`. Por eso necesita la imagen de Google APIs del emulador y no la de Play, que no deja ser
 * root. En un teléfono normal esta prueba no puede matar el proceso, y falla diciéndolo.
 */
@RunWith(AndroidJUnit4::class)
class RecordingSurvivesProcessDeathTest {

    private val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    @Before
    fun setUp() {
        listOf(
            "android.permission.ACCESS_FINE_LOCATION",
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.ACTIVITY_RECOGNITION",
        ).forEach { shell("pm grant $APP $it") }
        // Fuera del ahorro de batería: el tracker no ofrece la tarjeta y el sistema no lo duerme.
        shell("dumpsys deviceidle whitelist +$APP")
        // El app en español, como la ve quien la usa, aunque el emulador esté en inglés.
        shell("cmd locale set-app-locales $APP --locales es-MX")
    }

    @After
    fun tearDown() {
        // Lo que haya quedado grabando se detiene, para no dejar un servicio vivo para la siguiente.
        launchApp()
        device.wait(Until.findObject(By.text("Detener")), UI_TIMEOUT_MS)?.click()
        device.pressHome()
    }

    @Test
    fun android_relanza_el_servicio_y_la_salida_sigue_con_su_hora_de_inicio() {
        launchApp()
        bottomTab("Movimiento").click()
        await(By.text("Empezar una salida")).click()
        tapUntil(By.text("Iniciar"), shows = By.text("Detener"))

        SystemClock.sleep(15_000)
        val shownBefore = elapsedShown()
        val readBeforeAt = SystemClock.elapsedRealtime()

        device.pressHome()
        val killedPid = pidOfApp() ?: fail("el app no estaba vivo")
        val answer = shell("su 0 kill -9 $killedPid")
        SystemClock.sleep(300)
        if (pidOfApp() == killedPid) {
            fail("no se pudo matar el proceso (hace falta una imagen con root). su respondió: «$answer»; id: «${shell("su 0 id")}»")
        }

        // Lo que pide el escenario: el servicio vuelve solo, en otro proceso y en primer plano.
        val revivedPid = awaitValue(RESTART_TIMEOUT_MS) { pidOfApp()?.takeIf { it != killedPid } }
        assertNotNull(revivedPid, "Android no volvió a levantar el proceso")
        assertTrue(
            awaitValue(RESTART_TIMEOUT_MS) { serviceIsForeground().takeIf { it } } == true,
            "el servicio no volvió a primer plano. Lo que dijo el sistema del app:\n${systemLogAbout(killedPid)}",
        )

        // Y sigue la misma salida: el tiempo corre desde que empezó, no desde que volvió.
        launchApp()
        await(By.text("Detener"))
        val shownAfter = elapsedShown()
        val secondsAway = (SystemClock.elapsedRealtime() - readBeforeAt) / 1_000
        assertTrue(
            shownAfter >= shownBefore + secondsAway - TOLERANCE_SECONDS,
            "la salida volvió a empezar: marcaba $shownBefore s, pasaron $secondsAway s y ahora marca $shownAfter s",
        )
        assertNotEquals(killedPid, pidOfApp())
    }

    // ─────────────── Ayudas ───────────────

    private fun shell(command: String): String = device.executeShellCommand(command)

    private fun launchApp() {
        shell("am start -W -n $APP/.MainActivity")
        device.wait(Until.hasObject(By.pkg(APP).depth(0)), UI_TIMEOUT_MS)
    }

    private fun pidOfApp(): String? = shell("pidof $APP").trim().ifEmpty { null }

    /** Las líneas del registro del sistema sobre el app y su servicio, para saber por qué no volvió. */
    private fun systemLogAbout(killedPid: String): String =
        shell("logcat -d -v time -t 3000").lines()
            .filter { line ->
                listOf(APP, "MovementRecording", "ForegroundService", "pid $killedPid").any { it in line } &&
                    "UiDevice" !in line && TAG !in line
            }
            .takeLast(80)
            .joinToString("\n")

    private fun serviceIsForeground(): Boolean {
        val dump = shell("dumpsys activity services $APP/$SERVICE")
        // dumpsys abrevia el nombre: `com.hazlosano/.data.movement.MovementRecordingService`.
        return dump.contains("MovementRecordingService") && dump.contains("isForeground=true")
    }

    /**
     * Espera a que aparezca [selector], contestando «Wait» a los avisos de "no responde".
     *
     * El emulador recién arrancado va saturado (Play Services se pone al día, el lanzador reindexa) y
     * hasta System UI deja de responder unos segundos. Ese aviso tapa la pantalla y no dice nada del
     * app: se espera y se anota. Si el que no responde es Hazlo Sano, el fallo lleva su traza.
     */
    private fun await(selector: BySelector): UiObject2 {
        val deadline = SystemClock.elapsedRealtime() + UI_TIMEOUT_MS
        while (SystemClock.elapsedRealtime() < deadline) {
            device.findObject(selector)?.let { return it }
            waitThroughNotResponding()
            SystemClock.sleep(250)
        }
        fail("no apareció en pantalla: $selector. En pantalla: ${textsOnScreen()}. Avisos: $notResponding${appAnrTrace()}")
    }

    private val notResponding = mutableListOf<String>()

    private fun waitThroughNotResponding() {
        val title = device.findObject(By.textContains("isn't responding")) ?: return
        notResponding += title.text
        Log.w(TAG, "${title.text}: se contesta «Wait»")
        device.findObject(By.text("Wait"))?.click()
    }

    /**
     * En un emulador lento el primer toque puede llegar antes de que el botón responda: se repite
     * mientras no aparezca lo que el toque tenía que traer.
     */
    private fun tapUntil(target: BySelector, shows: BySelector) {
        repeat(3) {
            device.findObject(target)?.click() ?: await(target).click()
            if (device.wait(Until.hasObject(shows), UI_TIMEOUT_MS)) return
        }
        fail("tocar $target no llevó a $shows. En pantalla: ${textsOnScreen()}")
    }

    /** Si Hazlo Sano dejó de responder, dónde estaba su hilo principal: la traza que Android guarda. */
    private fun appAnrTrace(): String {
        val traces = shell("su 0 ls -t /data/anr").lines().filter { it.startsWith("anr_") }
        val trace = traces.asSequence()
            .map { shell("su 0 cat /data/anr/$it") }
            .firstOrNull { it.contains("Cmd line: $APP\n") }
            ?: return ""
        val main = trace.substringAfter("\"main\"").substringBefore("\n\n")
        return "\nANR de Hazlo Sano, hilo main:\n\"main\"$main"
    }

    private fun textsOnScreen(): List<String> =
        device.findObjects(By.textContains("")).mapNotNull { it.text?.takeIf(String::isNotBlank) }

    /** «Movimiento» también es el nombre de una tarjeta del inicio: la pestaña es la de más abajo. */
    private fun bottomTab(label: String): UiObject2 {
        await(By.text(label))
        return device.findObjects(By.text(label)).maxBy { it.visibleBounds.bottom }
    }

    /**
     * La duración que marca el tracker, en segundos. Hay dos cifras con forma de tiempo —la duración y
     * el tiempo en movimiento— y la duración nunca es menor: es la mayor de las dos. Sólo dentro del
     * app: el reloj de la barra de estado también tiene forma de tiempo.
     */
    private fun elapsedShown(): Long =
        device.findObjects(By.pkg(APP).text(DURATION))
            .map { it.text.split(":").fold(0L) { total, part -> total * 60 + part.toLong() } }
            .maxOrNull()
            ?: fail("el tracker no muestra la duración")

    private fun <T> awaitValue(timeoutMs: Long, read: () -> T?): T? {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            read()?.let { return it }
            SystemClock.sleep(500)
        }
        return null
    }

    private companion object {
        const val TAG = "HazloSanoE2E"
        const val APP = "com.hazlosano"
        const val SERVICE = "com.hazlosano.data.movement.MovementRecordingService"
        // Generoso a propósito: el APK de debug, recién instalado y sin compilar, tarda en el emulador
        // más de 15 s en pintar su primera pantalla.
        const val UI_TIMEOUT_MS = 45_000L
        const val RESTART_TIMEOUT_MS = 90_000L
        const val TOLERANCE_SECONDS = 5
        val DURATION = java.util.regex.Pattern.compile("""\d{1,2}(:\d\d){1,2}""")
    }
}
