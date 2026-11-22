package com.hazlosano.e2e

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assume.assumeTrue
import java.util.regex.Pattern
import kotlin.test.fail

/**
 * El app instalado, manejado desde fuera: lo que hace una persona (tocar, leer la pantalla) y lo que
 * hace el sistema (`adb shell`). Lo comparten las pruebas E2E.
 *
 * **Sólo en el emulador.** [startClean] borra los datos del app (`pm clear`): en un teléfono personal
 * eso es su historial. Si no está en un emulador, la prueba se salta en vez de correr.
 */
class HazloSanoApp {

    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val notResponding = mutableListOf<String>()

    /**
     * El app como recién instalado: sin datos, sin permisos, dentro del ahorro de batería, en español.
     * Cada prueba concede después lo que su escenario da por hecho.
     */
    fun startClean() {
        assumeTrue(
            "las pruebas E2E borran los datos del app: sólo corren en el emulador",
            shell("getprop ro.kernel.qemu").trim() == "1" || shell("getprop ro.boot.qemu").trim() == "1",
        )
        waitForQuietDeviceOnce()
        shell("pm clear $APP")
        shell("dumpsys deviceidle whitelist -$APP")
        // El emulador viene en inglés; el app se prueba en el idioma en que la ve quien la usa.
        shell("cmd locale set-app-locales $APP --locales es-MX")
    }

    /**
     * La primera prueba tras arrancar el emulador llega con Play Services poniéndose al día: el hilo
     * principal del app no consigue CPU y Android lo da por colgado (ANR) aunque sólo esté dibujando.
     * Se espera, una vez, a que la carga del sistema baje del número de núcleos.
     */
    private fun waitForQuietDeviceOnce() {
        if (deviceIsQuiet) return
        val cores = shell("nproc").trim().toDoubleOrNull() ?: 4.0
        val load = awaitValue(QUIET_TIMEOUT_MS) {
            SystemClock.sleep(5_000)
            shell("cat /proc/loadavg").substringBefore(' ').toDoubleOrNull()?.takeIf { it < cores }
        }
        Log.i(TAG, "emulador en calma: carga=${load ?: "sigue alta tras ${QUIET_TIMEOUT_MS / 1_000} s"}, núcleos=$cores")
        deviceIsQuiet = true
    }

    fun grant(vararg permissions: String) {
        permissions.forEach { shell("pm grant $APP $it") }
    }

    fun grantRecordingPermissions() {
        grant(FINE_LOCATION, COARSE_LOCATION, POST_NOTIFICATIONS)
    }

    /** Lo que deja «Permitir» en el aviso de batería: el sistema ya no duerme al app. */
    fun exemptFromBatteryOptimization() {
        shell("dumpsys deviceidle whitelist +$APP")
    }

    fun isExemptFromBatteryOptimization(): Boolean =
        // Cada línea es `<tipo>,<paquete>,<uid>`, p. ej. `user,com.hazlosano,10209`.
        shell("dumpsys deviceidle whitelist").lines().any { ",$APP," in it }

    fun hasPermission(permission: String): Boolean =
        shell("dumpsys package $APP").lines().any { "$permission: granted=true" in it }

    fun shell(command: String): String = device.executeShellCommand(command)

    /**
     * Prende o apaga la red del emulador con el modo avión, y espera a que Android lo note. El GPS no
     * depende de la red y sigue igual, como en un cerro sin cobertura.
     */
    fun setNetwork(enabled: Boolean) {
        shell("cmd connectivity airplane-mode ${if (enabled) "disable" else "enable"}")
        val settled = awaitValue(NETWORK_TIMEOUT_MS) { hasNetwork().takeIf { it == enabled } }
        if (settled == null) fail("la red no quedó ${if (enabled) "prendida" else "apagada"}")
    }

    // `Active default network: none` sin red; con red, el número de la que usa.
    private fun hasNetwork(): Boolean =
        shell("dumpsys connectivity").lines().any { it.startsWith("Active default network:") && !it.endsWith("none") }

    /** Lo que el mapa anotó en el registro desde que se vació con `logcat -c`. */
    fun mapLog(): String = shell("logcat -d -s MovementMap:I")

    fun launch() {
        shell("am start -W -n $APP/.MainActivity")
        device.wait(Until.hasObject(By.pkg(APP).depth(0)), UI_TIMEOUT_MS)
    }

    /** Detiene lo que haya quedado grabando: un servicio vivo arrastraría la prueba siguiente. */
    fun stopAnyRecording() {
        launch()
        device.wait(Until.findObject(By.text("Detener")), SHORT_TIMEOUT_MS)?.click()
        device.pressHome()
    }

    fun openTracker() {
        bottomTab("Movimiento").click()
        tapUntil(By.text("Empezar una salida"), shows = By.text("Iniciar"))
    }

    /**
     * Toca «Iniciar». La respuesta es «Detener» o, la primera vez sin la excepción de batería, el aviso
     * que la ofrece: es un diálogo y tapa el botón, así que cualquiera de los dos cuenta.
     */
    fun startRecording() {
        tapUntil(By.text("Iniciar"), shows = By.text(Pattern.compile("Detener|Que tu salida no se corte")))
    }

    /**
     * Desde una pantalla con el menú ⋮, abre Ajustes y baja las calles de la región [region] (14 MB de
     * GitHub la de Tezonapa), así que hace falta red y se le da más tiempo que a un toque.
     */
    fun downloadRegionMap(region: String = HOME_REGION) {
        await(By.desc("Menú")).click()
        await(By.text("Ajustes")).click()
        await(By.text("Idioma"))
        regionButton(region, By.textStartsWith("Descargar (")).click()
        awaitInRegion(region, By.textStartsWith("Guardado. El mapa"))
    }

    /**
     * Ya en Ajustes y con las calles de [region] guardadas, baja su relieve (25 MB) y elige el estilo
     * «Relieve». Con las calles guardadas, el único «Descargar (…)» de la tarjeta es el del relieve.
     */
    fun downloadReliefAndChooseIt(region: String = HOME_REGION) {
        regionButton(region, By.textStartsWith("Descargar (")).click()
        awaitInRegion(region, By.textStartsWith("Guardado. Elige"))
        val relief = By.text("Relieve")
        device.findObject(By.scrollable(true))?.scrollUntil(Direction.DOWN, Until.findObject(relief))
        await(relief).click()
    }

    /**
     * Un botón dentro de la tarjeta de [region] en Ajustes: hay una tarjeta por región, cada una con su
     * «Descargar (…)». Se desliza hasta que el botón se ve entero.
     */
    private fun regionButton(region: String, button: BySelector): UiObject2 {
        val list = device.findObject(By.scrollable(true))
        list?.scrollUntil(Direction.DOWN, Until.findObject(By.text(region)))
        repeat(6) {
            val found = await(By.text(region)).parent?.findObject(button)
            if (found != null && found.visibleBounds.height() > MIN_VISIBLE_PX) return found
            list?.scroll(Direction.DOWN, 0.3f)
        }
        fail("no apareció $button en la tarjeta de $region. En pantalla: ${textsOnScreen()}")
    }

    /** Espera a que la tarjeta de [region] diga [what]: una descarga de decenas de megas. */
    private fun awaitInRegion(region: String, what: BySelector) {
        val shown = awaitValue(DOWNLOAD_TIMEOUT_MS) { device.findObject(By.text(region))?.parent?.findObject(what) }
        if (shown == null) fail("la tarjeta de $region no llegó a decir $what. En pantalla: ${textsOnScreen()}")
    }

    /**
     * Pone el GPS del emulador en [latitude], [longitude] con un proveedor de prueba. El emulador trae
     * de fábrica una ubicación en California, fuera de toda región, y el mapa usa la región donde se
     * está.
     */
    fun placeDeviceAt(latitude: Double, longitude: Double) {
        shell("appops set com.android.shell android:mock_location allow")
        shell("cmd location providers add-test-provider gps")
        shell("cmd location providers set-test-provider-enabled gps true")
        shell("cmd location providers set-test-provider-location gps --location $latitude,$longitude --accuracy 5")
    }

    /** Quita el proveedor de prueba: el GPS vuelve a lo de fábrica. */
    fun restoreLocation() {
        shell("cmd location providers remove-test-provider gps")
    }

    /** «Movimiento» también es el nombre de una tarjeta del inicio: la pestaña es la de más abajo. */
    fun bottomTab(label: String): UiObject2 {
        await(By.text(label))
        return device.findObjects(By.text(label)).maxBy { it.visibleBounds.bottom }
    }

    /**
     * Espera a que aparezca [selector], contestando «Wait» a los avisos de "no responde".
     *
     * El emulador recién arrancado va saturado (Play Services se pone al día, el lanzador reindexa) y
     * hasta System UI deja de responder unos segundos. Ese aviso tapa la pantalla y no dice nada del
     * app: se espera y se anota. Si el que no responde es Hazlo Sano, el fallo lleva su traza.
     */
    fun await(selector: BySelector, timeoutMs: Long = UI_TIMEOUT_MS): UiObject2 =
        find(selector, timeoutMs)
            ?: fail("no apareció en pantalla: $selector. En pantalla: ${textsOnScreen()}. Avisos: $notResponding${appAnrTrace()}")

    /** Como [await], pero sin fallar: `null` si no apareció. */
    fun find(selector: BySelector, timeoutMs: Long = UI_TIMEOUT_MS): UiObject2? {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (SystemClock.elapsedRealtime() < deadline) {
            device.findObject(selector)?.let { return it }
            waitThroughNotResponding()
            SystemClock.sleep(250)
        }
        return null
    }

    fun awaitGone(selector: BySelector, timeoutMs: Long = UI_TIMEOUT_MS): Boolean =
        device.wait(Until.gone(selector), timeoutMs)

    /**
     * En un emulador lento el primer toque puede llegar antes de que el botón responda, o mientras la
     * pantalla todavía cambia: se repite mientras no aparezca lo que el toque tenía que traer. Si el
     * botón ya no está, el toque sí llegó y la pantalla nueva sólo tarda: se sigue esperando.
     *
     * El botón también puede irse entre encontrarlo y tocarlo, si la pantalla se vuelve a dibujar
     * justo entonces (`StaleObjectException`): el siguiente intento lo busca otra vez.
     */
    fun tapUntil(target: BySelector, shows: BySelector) {
        repeat(3) { attempt ->
            val button = device.findObject(target) ?: if (attempt == 0) await(target) else null
            try {
                button?.click()
            } catch (_: StaleObjectException) {
                Log.w(TAG, "$target se fue al tocarlo: la pantalla se volvió a dibujar")
            }
            if (find(shows, UI_TIMEOUT_MS / 3) != null) return
        }
        fail("tocar $target no llevó a $shows. En pantalla: ${textsOnScreen()}")
    }

    fun pid(): String? = shell("pidof $APP").trim().ifEmpty { null }

    /** Como el *low memory killer*: `kill -9` como root, sin avisar y sin `onDestroy`. */
    fun killProcess(): String {
        val pid = pid() ?: fail("el app no estaba vivo")
        val answer = shell("su 0 kill -9 $pid")
        SystemClock.sleep(300)
        if (pid() == pid) {
            fail("no se pudo matar el proceso (hace falta una imagen con root). su respondió: «$answer»")
        }
        return pid
    }

    fun recordingServiceIsForeground(): Boolean {
        // dumpsys abrevia el nombre: `com.hazlosano/.data.movement.MovementRecordingService`.
        val dump = shell("dumpsys activity services $APP/$SERVICE")
        return dump.contains("MovementRecordingService") && dump.contains("isForeground=true")
    }

    /**
     * La duración que marca el tracker, en segundos. Hay dos cifras con forma de tiempo —la duración y
     * el tiempo en movimiento— y la duración nunca es menor: es la mayor de las dos. Sólo dentro del
     * app: el reloj de la barra de estado también tiene forma de tiempo.
     */
    fun elapsedShown(): Long =
        device.findObjects(By.pkg(APP).text(DURATION))
            .map { it.text.split(":").fold(0L) { total, part -> total * 60 + part.toLong() } }
            .maxOrNull()
            ?: fail("el tracker no muestra la duración")

    /** Las líneas del registro del sistema sobre el app y su servicio, para explicar un fallo. */
    fun systemLogAbout(killedPid: String): String =
        shell("logcat -d -v time -t 3000").lines()
            .filter { line ->
                listOf(APP, "MovementRecording", "ForegroundService", "pid $killedPid").any { it in line } &&
                    "UiDevice" !in line && TAG !in line
            }
            .takeLast(80)
            .joinToString("\n")

    fun log(message: String) {
        Log.i(TAG, message)
    }

    private fun waitThroughNotResponding() {
        val title = device.findObject(By.textContains("isn't responding")) ?: return
        notResponding += title.text
        Log.w(TAG, "${title.text}: se contesta «Wait»")
        device.findObject(By.text("Wait"))?.click()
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

    companion object {
        const val TAG = "HazloSanoE2E"
        const val APP = "com.hazlosano"
        const val SERVICE = "com.hazlosano.data.movement.MovementRecordingService"
        const val FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"
        const val COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION"
        const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
        const val ACTIVITY_RECOGNITION = "android.permission.ACTIVITY_RECOGNITION"

        // Generoso a propósito: el APK de debug, recién instalado y sin compilar, tarda en el emulador
        // más de 15 s en pintar su primera pantalla.
        const val UI_TIMEOUT_MS = 45_000L
        const val SHORT_TIMEOUT_MS = 5_000L
        private const val QUIET_TIMEOUT_MS = 240_000L
        private const val NETWORK_TIMEOUT_MS = 30_000L
        private const val DOWNLOAD_TIMEOUT_MS = 180_000L

        /** La región de antes del índice, la primera de Ajustes. */
        const val HOME_REGION = "Tezonapa y Cosolapa"

        /** Menos de esto a la vista es un botón que asoma: tocarlo puede caer fuera. */
        private const val MIN_VISIBLE_PX = 40

        /** Una vez por corrida: todas las pruebas comparten el mismo proceso de instrumentación. */
        private var deviceIsQuiet = false
        private val DURATION: Pattern = Pattern.compile("""\d{1,2}(:\d\d){1,2}""")

        /** Espera a que [read] dé un valor, o `null` si no lo dio a tiempo. */
        fun <T> awaitValue(timeoutMs: Long, read: () -> T?): T? {
            val deadline = SystemClock.elapsedRealtime() + timeoutMs
            while (SystemClock.elapsedRealtime() < deadline) {
                read()?.let { return it }
                SystemClock.sleep(500)
            }
            return null
        }
    }
}
