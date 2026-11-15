package com.hazlosano.data.movement

import com.hazlosano.data.db.inMemoryHazloSanoDatabase
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.usecase.InterruptedRecordingResolution
import com.hazlosano.domain.time.TimeProvider
import com.hazlosano.feature.movement.tracker.presentation.createTrackerViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Cómo se arma la grabación con y sin base de datos, que es lo que distingue a Android (con base) de
 * la web (sin ella). Las piezas se prueban por separado en otros tests; aquí, que el cableado las une.
 */
class RecordingWiringTest {

    @Test
    fun `la grabacion en proceso arranca sin nada que retomar`() = runBlocking {
        val controller = InProcessRecordingController()

        controller.recoverInterruptedRecording()

        assertFalse(controller.state.value.isRecording)
        assertNull(controller.recoveredSession.value)
    }

    @Test
    fun `sin base el respaldo no guarda nada y lo ofrecido se recuerda en memoria`() = runBlocking {
        val checkpoint = recordingCheckpoint(database = null)
        checkpoint.begin(startedAtMillis = 0, routeId = 7)
        checkpoint.append(UserLocation(latitude = 19.4326, longitude = -99.1332, timestamp = 60_000))
        assertNull(checkpoint.load())
        checkpoint.clear()

        val offers = batteryExemptionOffers(database = null)
        offers.markOffered()
        assertTrue(offers.wasOffered())
    }

    @Test
    fun `el tracker se arma con las dependencias de este target`() {
        val viewModel = createTrackerViewModel()

        assertFalse(viewModel.recording.value.isRecording)
        assertFalse(viewModel.offerBatteryExemption.value)
    }

    @Test
    fun `con base una salida que murio hace dos horas se guarda en el historial`() = runBlocking {
        val database = inMemoryHazloSanoDatabase()
        val checkpoint = recordingCheckpoint(database)
        val sessions = SqlDelightMovementSessionRepository(database)
        checkpoint.begin(startedAtMillis = SEVEN_AM, routeId = null)
        checkpoint.append(UserLocation(latitude = 19.4326, longitude = -99.1332, timestamp = SEVEN_AM + 60_000))
        checkpoint.append(UserLocation(latitude = 19.4336, longitude = -99.1332, timestamp = SEVEN_AM + 120_000))

        val resolve = resolveInterruptedRecordingUseCase(
            checkpoint = checkpoint,
            sessions = sessions,
            clock = TimeProvider { SEVEN_AM + TWO_HOURS },
        )

        assertIs<InterruptedRecordingResolution.Recovered>(resolve())
        assertEquals(1, sessions.getAllSessions().first().size)
        assertNull(checkpoint.load(), "lo guardado no queda pendiente de recuperar otra vez")
    }

    @Test
    fun `con base lo ya ofrecido sobrevive a pedir el almacen otra vez`() = runBlocking {
        val database = inMemoryHazloSanoDatabase()

        batteryExemptionOffers(database).markOffered()

        assertTrue(batteryExemptionOffers(database).wasOffered())
    }

    private companion object {
        const val SEVEN_AM = 1_763_211_600_000L
        const val TWO_HOURS = 2 * 60 * 60 * 1000L
    }
}
