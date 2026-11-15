package com.hazlosano.data.movement

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.hazlosano.data.currentEpochMilliseconds
import com.hazlosano.data.db.DatabaseProvider
import com.hazlosano.data.db.createSqlDriver
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.model.UserLocation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Lo que el app le pide al servicio de grabación en Android, y cómo decide al abrirse entre retomar
 * una salida interrumpida (se lo pide al servicio) y guardarla.
 */
@RunWith(RobolectricTestRunner::class)
class ServiceRecordingControllerTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val driver = createSqlDriver(app)

    @Before
    fun setUp() {
        MovementServiceLocator.initialize(app)
        DatabaseProvider.initialize(driver)
    }

    @After
    fun tearDown() {
        MovementRecordingStore.publish(RecordingState())
        MovementRecordingStore.publishSavedSession(null)
        MovementRecordingStore.publishRecoveredSession(null)
        DatabaseProvider.resetForTests()
        driver.close()
    }

    private fun interruptedOuting(minutesAgo: Long) = runBlocking {
        val lastPointAt = currentEpochMilliseconds() - minutesAgo * 60_000
        val checkpoint = SqlDelightRecordingCheckpoint(DatabaseProvider.get())
        checkpoint.begin(startedAtMillis = lastPointAt - 600_000, routeId = null)
        checkpoint.append(UserLocation(latitude = 19.4326, longitude = -99.1332, timestamp = lastPointAt))
    }

    @Test
    fun `iniciar pide al servicio que grabe con la ruta y la traza elegidas`() {
        createRecordingController().startRecording(captureTrace = true, routeId = 7)

        val started = assertNotNull(shadowOf(app).nextStartedService)
        assertEquals("com.hazlosano.movement.START_RECORDING", started.action)
        assertEquals(7L, started.getLongExtra("com.hazlosano.movement.ROUTE_ID", -1))
        assertEquals(true, started.getBooleanExtra("com.hazlosano.movement.CAPTURE_TRACE", false))
    }

    @Test
    fun `salir sin ruta viaja como -1 porque 0 es un id valido`() {
        createRecordingController().startRecording(captureTrace = false, routeId = null)

        assertEquals(-1L, shadowOf(app).nextStartedService.getLongExtra("com.hazlosano.movement.ROUTE_ID", 0))
    }

    @Test
    fun `detener se lo pide al servicio`() {
        createRecordingController().stopRecording()

        assertEquals("com.hazlosano.movement.STOP_RECORDING", shadowOf(app).nextStartedService.action)
    }

    @Test
    fun `al abrir con una salida reciente le pide al servicio que la retome`() = runBlocking {
        interruptedOuting(minutesAgo = 2)

        createRecordingController().recoverInterruptedRecording()

        assertEquals("com.hazlosano.movement.RESUME_RECORDING", shadowOf(app).nextStartedService.action)
    }

    @Test
    fun `al abrir con una salida de hace dos horas la guarda y la anuncia`() = runBlocking {
        interruptedOuting(minutesAgo = 120)
        val controller = createRecordingController()

        controller.recoverInterruptedRecording()

        assertNull(shadowOf(app).nextStartedService, "no hay nada que retomar")
        assertNotNull(controller.recoveredSession.value)
        assertEquals(1, SqlDelightMovementSessionRepository(DatabaseProvider.get()).getAllSessions().first().size)
        controller.acknowledgeRecoveredSession()
        assertNull(controller.recoveredSession.value)
    }

    @Test
    fun `con una grabacion viva no se toca lo escrito`() = runBlocking {
        interruptedOuting(minutesAgo = 120)
        MovementRecordingStore.publish(RecordingState(isRecording = true, startedAtMillis = 0))

        createRecordingController().recoverInterruptedRecording()

        assertNull(shadowOf(app).nextStartedService)
        assertNull(MovementRecordingStore.recoveredSession.value)
    }

    @Test
    fun `la confirmacion de guardado se borra cuando la pantalla la vio`() {
        MovementRecordingStore.publishSavedSession(RecordingState(distanceMeters = 2340.0))
        val controller = createRecordingController()

        controller.acknowledgeSavedSession()

        assertNull(controller.lastSavedSession.value)
    }
}
