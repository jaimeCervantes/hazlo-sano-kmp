package com.hazlosano.data.movement.map

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.hazlosano.data.movement.MovementServiceLocator
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * `features/mapa_sin_senal.feature`, slice 4: el índice y las descargas de Android, uno por proceso.
 * Los ajustes piden la descarga y el mapa mira si terminó: tienen que ver la misma.
 */
@RunWith(RobolectricTestRunner::class)
class OfflineMapRepositoryFactoryTest {

    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        MovementServiceLocator.initialize(app)
    }

    @Test
    fun `el indice y las descargas son uno por proceso`() {
        assertSame(regionCatalogRepository(), regionCatalogRepository())
        assertSame(offlineRegionMaps(), offlineRegionMaps())
    }

    @Test
    fun `recien instalado el indice es el que trae el app y nada esta bajado`() {
        val regions = regionCatalogRepository().regions.value

        assertEquals(listOf("tezonapa-cosolapa", "orizaba-perote-xalapa"), regions.map { it.id })
        regions.forEach { region ->
            assertEquals(OfflineMapState.Missing, offlineRegionMaps().streets(region).state.value)
            assertSame(offlineRegionMaps().streets(region), offlineRegionMaps().streets(region))
        }
    }

    @Test
    fun `los mapas van en su carpeta dentro de los archivos del app`() {
        assertEquals(File(app.filesDir, "maps"), mapsDirectory(app))
    }
}
