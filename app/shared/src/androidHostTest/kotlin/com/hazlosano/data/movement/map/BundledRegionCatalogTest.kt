package com.hazlosano.data.movement.map

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `features/mapa_sin_senal.feature`, slice 4: el índice que trae el app, el que se usa recién
 * instalado y sin red. Tiene que coincidir con lo publicado: un tamaño que no cuadra haría fallar la
 * descarga siempre.
 */
@RunWith(RobolectricTestRunner::class)
class BundledRegionCatalogTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val regions = parseRegionCatalog(app.assets.open(BUNDLED_CATALOG_ASSET).bufferedReader().use { it.readText() })

    @Test
    fun `trae las dos regiones publicadas con sus nombres`() {
        assertEquals(
            listOf("tezonapa-cosolapa" to "Tezonapa y Cosolapa", "orizaba-perote-xalapa" to "Orizaba, Perote y Xalapa"),
            regions.map { it.id to it.name },
        )
    }

    @Test
    fun `cada archivo pesa lo publicado`() {
        val sizes = regions.associate { region ->
            region.id to (region.streets.files + region.relief?.files.orEmpty()).map { it.name to it.bytes }
        }

        assertEquals(
            mapOf(
                "tezonapa-cosolapa" to listOf(STREETS_FILE to 14_296_342L, RELIEF_FILE to 21_797_239L, CONTOURS_FILE to 3_111_608L),
                "orizaba-perote-xalapa" to listOf(STREETS_FILE to 19_183_264L, RELIEF_FILE to 24_639_572L, CONTOURS_FILE to 3_275_675L),
            ),
            sizes,
        )
    }

    // La región de antes del índice: sus archivos sueltos se mudan a la carpeta de ésta.
    @Test
    fun `la primera region es la de antes del indice`() {
        assertEquals(FIRST_REGION_ID, regions.first().id)
    }

    @Test
    fun `todo se baja de las releases de HazloSano-MapStyles`() {
        regions.flatMap { it.streets.files + it.relief?.files.orEmpty() }.forEach { file ->
            assertTrue(
                file.url.startsWith("https://github.com/jaimeCervantes/HazloSano-MapStyles/releases/download/"),
                file.url,
            )
        }
    }
}
