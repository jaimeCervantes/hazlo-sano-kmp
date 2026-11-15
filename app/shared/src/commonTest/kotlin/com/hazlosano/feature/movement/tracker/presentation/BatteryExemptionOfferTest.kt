package com.hazlosano.feature.movement.tracker.presentation

import com.hazlosano.data.movement.InMemoryBatteryExemptionOffers
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.LocationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `features/grabacion_sin_perdidas.feature`, slice 4: ofrecer, una vez, que no se corte por batería. */
class BatteryExemptionOfferTest {

    private val dispatcher = StandardTestDispatcher()
    private val controller = FakeRecordingController()
    private val offers = InMemoryBatteryExemptionOffers()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(): TrackerViewModel = TrackerViewModel(
        locationRepository = object : LocationRepository {
            override fun getLocationUpdates(): Flow<UserLocation> = emptyFlow()
        },
        recordingController = controller,
        routes = FakeRoutes(),
        batteryExemptionOffers = offers,
    )

    @Test
    fun `con el ahorro de bateria activo la primera salida lo ofrece y ya graba`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.startRecording(batteryExemptionNeeded = true)
        advanceUntilIdle()

        assertTrue(viewModel.offerBatteryExemption.value)
        assertEquals(1, controller.startCount, "la grabación esperó a que se contestara")
    }

    @Test
    fun `si el app ya esta excluido no se ofrece`() = runTest(dispatcher) {
        val viewModel = viewModel()

        viewModel.startRecording(batteryExemptionNeeded = false)
        advanceUntilIdle()

        assertFalse(viewModel.offerBatteryExemption.value)
        assertFalse(offers.wasOffered(), "se gastó el único ofrecimiento sin enseñarlo")
    }

    @Test
    fun `contestado una vez no se vuelve a ofrecer en la siguiente salida`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.startRecording(batteryExemptionNeeded = true)
        advanceUntilIdle()
        viewModel.dismissBatteryExemption()
        viewModel.stopRecording()

        viewModel.startRecording(batteryExemptionNeeded = true)
        advanceUntilIdle()

        assertFalse(viewModel.offerBatteryExemption.value)
        assertEquals(2, controller.startCount)
    }
}
