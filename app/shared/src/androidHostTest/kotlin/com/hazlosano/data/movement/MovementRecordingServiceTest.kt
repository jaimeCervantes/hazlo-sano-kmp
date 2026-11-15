package com.hazlosano.data.movement

import android.Manifest
import android.app.Application
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.hazlosano.awaitOnMainLooper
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * El servicio de grabación de verdad, con Robolectric: lo que hace cuando Android lo relanza sin
 * acción tras matar el proceso, y al iniciar y detener una salida.
 *
 * `features/grabacion_sin_perdidas.feature`, slices 1 y 2. Que Android lo relance *de verdad* tras
 * matar el proceso sigue siendo cosa de una prueba instrumentada; aquí se le entrega el mismo
 * `Intent` sin acción con el que llega.
 */
@RunWith(RobolectricTestRunner::class)
class MovementRecordingServiceTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var checkpoint: SqlDelightRecordingCheckpoint
    private lateinit var sessions: SqlDelightMovementSessionRepository
    private var controller: ServiceController<MovementRecordingService>? = null
    private val driver = createSqlDriver(app)

    @Before
    fun setUp() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        MovementServiceLocator.initialize(app)
        DatabaseProvider.initialize(driver)
        checkpoint = SqlDelightRecordingCheckpoint(DatabaseProvider.get())
        sessions = SqlDelightMovementSessionRepository(DatabaseProvider.get())
    }

    @After
    fun tearDown() {
        controller?.destroy()
        MovementRecordingStore.publish(RecordingState())
        MovementRecordingStore.publishSavedSession(null)
        MovementRecordingStore.publishRecoveredSession(null)
        DatabaseProvider.resetForTests()
        driver.close()
    }

    private fun startService(intent: Intent): MovementRecordingService {
        val built = Robolectric.buildService(MovementRecordingService::class.java, intent).create().startCommand(0, 1)
        controller = built
        return built.get()
    }

    /** Lo que deja escrito una salida que siguió "Subida al cerro" (ruta 7) hasta hace [minutesAgo]. */
    private fun interruptedOuting(minutesAgo: Long): Long = runBlocking {
        val lastPointAt = currentEpochMilliseconds() - minutesAgo * 60_000
        val startedAt = lastPointAt - 18 * 60_000
        checkpoint.begin(startedAtMillis = startedAt, routeId = 7)
        checkpoint.append(UserLocation(latitude = 19.4326, longitude = -99.1332, timestamp = startedAt + 60_000))
        checkpoint.append(UserLocation(latitude = 19.4426, longitude = -99.1332, timestamp = lastPointAt))
        startedAt
    }

    @Test
    fun `relanzado por Android sigue la salida de hace dos minutos con su inicio y su ruta`() {
        val startedAt = interruptedOuting(minutesAgo = 2)

        val service = startService(Intent(app, MovementRecordingService::class.java))

        awaitOnMainLooper { MovementRecordingStore.state.value.isRecording }
        val state = MovementRecordingStore.state.value
        assertEquals(startedAt, state.startedAtMillis)
        assertEquals(7L, state.routeId)
        assertEquals(2, state.traveledPoints.size)
        assertNotNull(shadowOf(service).lastForegroundNotification, "sin notificación, Android lo mataría")
    }

    @Test
    fun `relanzado tras dos horas guarda la salida en el historial y se apaga`() {
        interruptedOuting(minutesAgo = 120)

        val service = startService(Intent(app, MovementRecordingService::class.java))

        awaitOnMainLooper { MovementRecordingStore.recoveredSession.value != null }
        assertFalse(MovementRecordingStore.state.value.isRecording)
        assertEquals(1, runBlocking { sessions.getAllSessions().first() }.size)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test
    fun `relanzado sin nada pendiente se apaga sin grabar`() {
        val service = startService(Intent(app, MovementRecordingService::class.java))

        awaitOnMainLooper { shadowOf(service).isStoppedBySelf }
        assertFalse(MovementRecordingStore.state.value.isRecording)
        assertNull(MovementRecordingStore.recoveredSession.value)
    }

    @Test
    fun `Iniciar graba en primer plano y Detener apaga el servicio`() {
        val service = startService(
            Intent(app, MovementRecordingService::class.java)
                .setAction("com.hazlosano.movement.START_RECORDING")
                .putExtra("com.hazlosano.movement.ROUTE_ID", 7L),
        )

        awaitOnMainLooper { MovementRecordingStore.state.value.isRecording }
        assertEquals(7L, MovementRecordingStore.state.value.routeId)
        val notification = assertNotNull(shadowOf(service).lastForegroundNotification)
        assertEquals("Grabando tu movimiento", shadowOf(notification).contentTitle)

        service.onStartCommand(Intent(app, MovementRecordingService::class.java).setAction("com.hazlosano.movement.STOP_RECORDING"), 0, 2)

        awaitOnMainLooper { shadowOf(service).isStoppedBySelf }
        assertFalse(MovementRecordingStore.state.value.isRecording)
    }

    @Test
    fun `pedido por el app al abrirse retoma en primer plano`() {
        interruptedOuting(minutesAgo = 2)

        val service = startService(
            Intent(app, MovementRecordingService::class.java).setAction("com.hazlosano.movement.RESUME_RECORDING"),
        )

        awaitOnMainLooper { MovementRecordingStore.state.value.isRecording }
        assertNotNull(shadowOf(service).lastForegroundNotification)
    }
}
