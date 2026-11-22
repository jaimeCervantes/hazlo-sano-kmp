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
 * `features/mapa_sin_senal.feature`, slices 1 a 5, los escenarios `@androidTest`: hace falta MapLibre
 * de verdad, que no corre en la computadora, y apagar la red del dispositivo.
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
        app.restoreLocation()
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

    /**
     * Slice 3: con el mapa de la región bajado, sin señal el mapa sale de él, sin aviso. Se cierra el
     * app entre la descarga y el mapa: que siga guardado al volver a abrirlo es parte del escenario.
     *
     * Que MapLibre de verdad lea el PMTiles y las fuentes de los assets sólo se ve aquí: en la
     * computadora MapLibre no corre. Si algo de eso falla, lo anota en su registro (`Mbgl`).
     */
    @Test
    fun con_el_mapa_de_la_region_bajado_sin_senal_el_mapa_sale_de_el() {
        app.placeDeviceAt(TEZONAPA.first, TEZONAPA.second)
        app.launch()
        app.openTracker()
        app.downloadRegionMap()

        app.shell("am force-stop ${HazloSanoApp.APP}")
        app.setNetwork(enabled = false)
        app.shell("logcat -c")
        app.launch()
        app.openTracker()

        val log = awaitValue(UI_TIMEOUT_MS) { app.mapLog().takeIf { LAYERS.containsMatchIn(it) } }
        assertNotNull(log, "el mapa de la región no terminó de cargar:\n${app.mapLog()}")
        assertTrue("se pide el estilo REGION" in log, "no se pidió el mapa de la región:\n$log")
        assertFalse("se pide el estilo ONLINE" in log, "el de la región falló y se pidió el de internet:\n$log")
        val layers = LAYERS.findAll(log).last().groupValues[1].toInt()
        assertTrue(layers > REGION_LAYERS, "el de la región cargó con $layers capas:\n$log")
        assertNull(app.find(offlineNotice, SHORT_TIMEOUT_MS), "con el mapa de la región se avisó que no hay señal")

        // Las teselas y las fuentes se piden al dibujar, después de cargar el estilo.
        Thread.sleep(MAP_DRAW_MS)
        val mapLibreProblems = app.shell("logcat -d -s Mbgl:W").lines()
            .filter { line -> listOf("pmtiles", "protomaps", "glyph", "asset://").any { it in line.lowercase() } }
        assertTrue(mapLibreProblems.isEmpty(), "MapLibre se quejó del mapa de la región:\n${mapLibreProblems.joinToString("\n")}")
    }

    /**
     * Slice 5: con la región y el relieve bajados y «Relieve» elegido, sin señal el mapa dibuja las
     * sombras y las curvas. Que MapLibre lea la altura (WebP, «terrarium») y las curvas de los dos
     * PMTiles sólo se ve aquí.
     */
    @Test
    fun con_el_relieve_bajado_y_elegido_sin_senal_el_mapa_lo_dibuja() {
        app.placeDeviceAt(TEZONAPA.first, TEZONAPA.second)
        app.launch()
        app.openTracker()
        app.downloadRegionMap()
        app.downloadReliefAndChooseIt()

        app.shell("am force-stop ${HazloSanoApp.APP}")
        app.setNetwork(enabled = false)
        app.shell("logcat -c")
        app.launch()
        app.openTracker()

        val log = awaitValue(UI_TIMEOUT_MS) { app.mapLog().takeIf { LAYERS.containsMatchIn(it) } }
        assertNotNull(log, "el estilo de relieve no terminó de cargar:\n${app.mapLog()}")
        assertTrue("se pide el estilo RELIEF" in log, "no se pidió el de relieve:\n$log")
        assertFalse("se pide el estilo REGION" in log, "el de relieve falló y se pidió el de la región:\n$log")
        val layers = LAYERS.findAll(log).last().groupValues[1].toInt()
        assertTrue(layers > REGION_LAYERS + RELIEF_LAYERS, "el de relieve cargó con $layers capas:\n$log")
        assertNull(app.find(offlineNotice, SHORT_TIMEOUT_MS), "con el relieve se avisó que no hay señal")

        Thread.sleep(MAP_DRAW_MS)
        val mapLibreProblems = app.shell("logcat -d -s Mbgl:W").lines()
            .filter { line -> listOf("pmtiles", "relieve", "curvas", "dem", "glyph").any { it in line.lowercase() } }
        assertTrue(mapLibreProblems.isEmpty(), "MapLibre se quejó del relieve:\n${mapLibreProblems.joinToString("\n")}")
    }

    /**
     * Slice 4: con la región bajada pero estando lejos de ella, el mapa usa el de internet, que sí tiene
     * calles ahí. Antes del índice, el de la región salía en cualquier lado, sin calles.
     */
    @Test
    fun con_la_region_bajada_pero_lejos_de_ella_el_mapa_usa_el_de_internet() {
        app.placeDeviceAt(CDMX.first, CDMX.second)
        app.launch()
        app.openTracker()
        app.downloadRegionMap()

        app.shell("am force-stop ${HazloSanoApp.APP}")
        app.shell("logcat -c")
        app.launch()
        app.openTracker()

        // Sin ubicación todavía se pide el de la región; al llegar la ubicación, el de internet.
        val log = awaitValue(UI_TIMEOUT_MS) {
            app.mapLog().takeIf { LAYERS.containsMatchIn(it.substringAfterLast("se pide el estilo ONLINE", "")) }
        }
        assertNotNull(log, "lejos de la región no se pasó al de internet:\n${app.mapLog()}")
        val lastRequest = log.lines().last { "se pide el estilo" in it }
        assertTrue("ONLINE" in lastRequest, "lo último que se pidió no fue el de internet:\n$log")
    }

    private companion object {
        val LAYERS = Regex("""style loaded, layers=(\d+)""")

        /** Un punto dentro de la región de Tezonapa y Cosolapa, y otro fuera de toda región. */
        val TEZONAPA = 18.61 to -96.69
        val CDMX = 19.43 to -99.13

        /** Las de `assets/map/relief_layers.json`: sombras, dos de curvas y sus alturas. */
        const val RELIEF_LAYERS = 4

        /** Las de `assets/map/region_style.json`. Con las propias montadas encima debe haber más. */
        const val REGION_LAYERS = 68

        const val MAP_DRAW_MS = 5_000L
        /** Las de `MapLayers`. Con el estilo cargado debe haber más: las suyas y éstas. */
        const val OWN_LAYERS = 8
    }
}
