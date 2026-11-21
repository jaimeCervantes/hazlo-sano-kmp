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
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/**
 * `features/mapa_sin_senal.feature`, slices 3 y 5: los mapas para usar sin señal de Android, uno por
 * proceso, y dónde se guardan. Los ajustes piden la descarga y el mapa mira si terminó: tienen que
 * ver el mismo.
 */
@RunWith(RobolectricTestRunner::class)
class OfflineMapRepositoryFactoryTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val maps: File get() = File(app.filesDir, "maps")

    @Before
    fun setUp() {
        MovementServiceLocator.initialize(app)
    }

    @Test
    fun `el de la region y el relieve son uno por proceso y distintos entre si`() {
        assertSame(offlineMapRepository(), offlineMapRepository())
        assertSame(reliefMapRepository(), reliefMapRepository())
        assertNotSame(offlineMapRepository(), reliefMapRepository())
    }

    @Test
    fun `los tres archivos quedan juntos en la carpeta de mapas del app`() {
        assertEquals(File(maps, "region.pmtiles"), regionMapFile(app))
        assertEquals(File(maps, "relieve.pmtiles"), reliefMapFile(app))
        assertEquals(File(maps, "curvas.pmtiles"), contoursMapFile(app))
    }

    @Test
    fun `recien instalado no hay relieve`() {
        assertEquals(OfflineMapState.Missing, reliefMapRepository().state.value)
    }
}
