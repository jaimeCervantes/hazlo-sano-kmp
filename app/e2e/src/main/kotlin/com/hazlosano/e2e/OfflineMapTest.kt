package com.hazlosano.e2e

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import com.hazlosano.e2e.HazloSanoApp.Companion.SHORT_TIMEOUT_MS
import com.hazlosano.e2e.HazloSanoApp.Companion.UI_TIMEOUT_MS
import com.hazlosano.e2e.HazloSanoApp.Companion.awaitValue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * `features/mapa_sin_senal.feature`, slice 1, los escenarios `@androidTest`: hace falta MapLibre de
 * verdad, que no corre en la computadora, y apagar la red del dispositivo.
 *
 * Que las capas se montaron se lee del registro del mapa: cuántas capas tiene el estilo al cargar.
 * Son las del estilo (el respaldo tiene sólo el fondo) más las ocho de `MapLayers`: recorrido, ruta,
 * sus flechas, las marcas de inicio y fin, el punto propio y su rumbo.
 */
@RunWith(AndroidJUnit4::class)
class OfflineMapTest {

    private val app = HazloSanoApp()
    private val offlineNotice = By.textStartsWith("Sin señal: el mapa de fondo no cargó")

    @Before
    fun setUp() {
        // `pm clear` borra también la copia que MapLibre guarda del estilo: como recién instalado.
        app.startClean()
        app.grantRecordingPermissions()
        app.shell("logcat -c")
    }

    @After
    fun tearDown() {
        app.setNetwork(enabled = true)
        app.stopAnyRecording()
    }

    @Test
    fun sin_senal_y_recien_instalado_el_recorrido_se_dibuja_igual() {
        app.setNetwork(enabled = false)
        app.launch()
        app.openTracker()

        app.await(offlineNotice)
        app.startRecording()
        app.find(By.text("Ahora no"), SHORT_TIMEOUT_MS)?.click()
        app.await(By.text("Detener"))

        val log = app.mapLog()
        assertTrue("se pide el estilo FALLBACK" in log, "no se pidió el estilo de respaldo:\n$log")
        val layers = LAYERS.findAll(log.substringAfter("se pide el estilo FALLBACK"))
            .map { it.groupValues[1].toInt() }
            .lastOrNull()
        assertNotNull(layers, "el estilo de respaldo no terminó de cargar:\n$log")
        assertTrue(layers > OWN_LAYERS, "el respaldo cargó con $layers capas, sin las del recorrido:\n$log")
    }

    /** Slice 2: sin salir del tracker. */
    @Test
    fun al_quitar_el_modo_avion_vuelve_el_mapa_con_calles() {
        app.setNetwork(enabled = false)
        app.launch()
        app.openTracker()
        app.await(offlineNotice)

        app.shell("logcat -c")
        app.setNetwork(enabled = true)

        assertTrue(app.awaitGone(offlineNotice, UI_TIMEOUT_MS), "el aviso de sin señal sigue con red")
        val log = awaitValue(UI_TIMEOUT_MS) {
            app.mapLog().takeIf { "se pide el estilo ONLINE" in it && LAYERS.containsMatchIn(it) }
        }
        assertNotNull(log, "al volver la red no cargó el estilo de internet:\n${app.mapLog()}")
        val layers = LAYERS.findAll(log).last().groupValues[1].toInt()
        assertTrue(layers > OWN_LAYERS, "el estilo de internet cargó con $layers capas, sin las del recorrido:\n$log")
    }

    @Test
    fun con_senal_el_mapa_sale_como_siempre() {
        app.launch()
        app.openTracker()

        val log = awaitValue(UI_TIMEOUT_MS) { app.mapLog().takeIf { LAYERS.containsMatchIn(it) } }
        assertNotNull(log, "el estilo de internet no cargó:\n${app.mapLog()}")
        assertFalse("FALLBACK" in log, "con red se usó el respaldo:\n$log")
        assertNull(app.find(offlineNotice, SHORT_TIMEOUT_MS), "con red se avisó que no hay señal")
    }

    private companion object {
        val LAYERS = Regex("""style loaded, layers=(\d+)""")
        /** Las de `MapLayers`. Con el estilo cargado debe haber más: las suyas y éstas. */
        const val OWN_LAYERS = 8
    }
}
