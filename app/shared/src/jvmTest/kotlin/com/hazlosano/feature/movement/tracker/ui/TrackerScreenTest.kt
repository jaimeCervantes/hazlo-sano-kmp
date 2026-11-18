package com.hazlosano.feature.movement.tracker.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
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
import com.hazlosano.feature.movement.ui.MapBackgroundState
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

    /** `features/mapa_sin_senal.feature`, slice 1: el fondo liso se explica. */
    @Test
    fun `con el fondo de respaldo se avisa que no hay senal`() = runComposeUiTest {
        val background = MapBackgroundState().apply {
            start {}
            onLoadFailed()
            onStyleLoaded()
        }
        setContent {
            TrackerScreen(
                viewModel = viewModel(),
                batteryExemption = FakeBatteryExemption(needed = false),
                mapBackground = background,
            )
        }

        onNodeWithText("Sin señal: el mapa de fondo no cargó", substring = true).assertIsDisplayed()
    }

    @Test
    fun `con el estilo de internet no hay aviso de senal`() = runComposeUiTest {
        val background = MapBackgroundState().apply {
            start {}
            onStyleLoaded()
        }
        setContent {
            TrackerScreen(
                viewModel = viewModel(),
                batteryExemption = FakeBatteryExemption(needed = false),
                mapBackground = background,
            )
        }

        onNodeWithTag(TrackerTags.MAP_OFFLINE).assertDoesNotExist()
    }

    @Test
    fun `seis minutos sin avanzar con el receptor hablando se dicen en voz alta`() = runComposeUiTest {
        controller.publish(
            RecordingState(
                isRecording = true,
                startedAtMillis = 0,
                traveledPoints = listOf(UserLocation(latitude = 18.6061, longitude = -96.6879, timestamp = 0)),
                lastReadingAtMillis = 360_000,
            ),
        )
        setContent { TrackerScreen(viewModel = viewModel(), batteryExemption = FakeBatteryExemption(needed = false)) }

        onNodeWithText("Llevas 6 min sin moverte. ¿Sigues grabando?").assertIsDisplayed()
    }
}
