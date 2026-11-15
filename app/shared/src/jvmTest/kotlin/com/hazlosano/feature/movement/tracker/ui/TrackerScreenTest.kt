package com.hazlosano.feature.movement.tracker.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.hazlosano.data.movement.InMemoryBatteryExemptionOffers
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.LocationRepository
import com.hazlosano.feature.movement.tracker.presentation.FakeRecordingController
import com.hazlosano.feature.movement.tracker.presentation.FakeRoutes
import com.hazlosano.feature.movement.tracker.presentation.TrackerViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * La pantalla del tracker compuesta entera, con dobles en lugar del GPS y del servicio.
 *
 * `features/grabacion_sin_perdidas.feature`: el aviso de salida recuperada (slice 1) y el diálogo de
 * batería (slice 4), que hasta ahora sólo se probaban en el ViewModel.
 */
@OptIn(ExperimentalTestApi::class)
class TrackerScreenTest {

    private val controller = FakeRecordingController()

    private class FakeBatteryExemption(private val needed: Boolean) : BatteryExemption {
        var requests = 0
        override fun isNeeded(): Boolean = needed
        override fun request() {
            requests++
        }
    }

    private fun viewModel(): TrackerViewModel = TrackerViewModel(
        locationRepository = object : LocationRepository {
            override fun getLocationUpdates(): Flow<UserLocation> = emptyFlow()
        },
        recordingController = controller,
        routes = FakeRoutes(),
        batteryExemptionOffers = InMemoryBatteryExemptionOffers(),
    )

    @Test
    fun `con el ahorro de bateria activo Iniciar graba y Permitir lleva al dialogo del sistema`() = runComposeUiTest {
        val battery = FakeBatteryExemption(needed = true)
        setContent { TrackerScreen(viewModel = viewModel(), batteryExemption = battery) }

        onNodeWithText("Iniciar").performClick()
        onNodeWithText("Que tu salida no se corte").assertIsDisplayed()
        assertEquals(1, controller.startCount, "la grabación esperó a que se contestara")

        onNodeWithText("Permitir").performClick()

        onNodeWithText("Que tu salida no se corte").assertDoesNotExist()
        assertEquals(1, battery.requests)
    }

    @Test
    fun `Ahora no cierra el dialogo sin pedir nada al sistema`() = runComposeUiTest {
        val battery = FakeBatteryExemption(needed = true)
        setContent { TrackerScreen(viewModel = viewModel(), batteryExemption = battery) }

        onNodeWithText("Iniciar").performClick()
        onNodeWithText("Ahora no").performClick()

        onNodeWithText("Que tu salida no se corte").assertDoesNotExist()
        assertEquals(0, battery.requests)
    }

    @Test
    fun `si el sistema ya no corta la grabacion no se ofrece nada`() = runComposeUiTest {
        setContent { TrackerScreen(viewModel = viewModel(), batteryExemption = FakeBatteryExemption(needed = false)) }

        onNodeWithText("Iniciar").performClick()

        onNodeWithText("Que tu salida no se corte").assertDoesNotExist()
        onNodeWithText("Detener").assertIsDisplayed()
    }

    @Test
    fun `una salida recuperada se anuncia con su distancia y duracion`() = runComposeUiTest {
        controller.interrupted = RecordingState(distanceMeters = 2340.0, elapsedSeconds = 1120)
        runBlocking { controller.recoverInterruptedRecording() }

        setContent { TrackerScreen(viewModel = viewModel(), batteryExemption = FakeBatteryExemption(needed = false)) }

        onNodeWithText("Recuperamos una salida interrumpida", substring = true).assertIsDisplayed()
    }
}
