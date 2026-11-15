package com.hazlosano.core.startup

import androidx.compose.material3.Text
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** `features/arranque_rapido.feature`, slice 1: primero la pantalla, después lo demás. */
@OptIn(ExperimentalTestApi::class)
class ArranqueRapidoTest {

    @Test
    fun `lo diferido espera a que la primera pantalla este pintada`() = runComposeUiTest {
        val signal = FirstFrameSignal()
        val startup = CoroutineScope(Dispatchers.Unconfined)
        var monitorStarted = false
        startup.launch {
            signal.awaitDrawn()
            monitorStarted = true
        }
        mainClock.autoAdvance = false

        setContent {
            Text("Inicio")
            ReportFirstFrame(signal)
        }

        onNodeWithText("Inicio").assertIsDisplayed()
        assertFalse(monitorStarted, "el monitor arrancó antes de que se pintara el primer cuadro")

        mainClock.advanceTimeByFrame()
        waitForIdle()

        assertTrue(signal.isDrawn)
        assertTrue(monitorStarted, "pintada la pantalla, lo diferido no arrancó")
        startup.cancel()
    }
}
