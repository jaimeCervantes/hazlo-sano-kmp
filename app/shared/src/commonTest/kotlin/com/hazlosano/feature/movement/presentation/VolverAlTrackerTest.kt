package com.hazlosano.feature.movement.presentation

import androidx.compose.runtime.saveable.SaverScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

private const val SUBIDA_AL_CERRO = 7L

/** `features/grabacion_sin_perdidas.feature`, slice 3: volver al app es volver al tracker. */
class VolverAlTrackerTest {

    private val anyValueIsSaveable = SaverScope { true }

    @Test
    fun `abrir el app con una salida en marcha lleva al tracker`() {
        val nav = MovementNavState()

        nav.onRecordingChanged(isRecording = true)

        assertEquals(MovementDestination.Tracker(), nav.destination)
    }

    @Test
    fun `cerrar el tracker con la salida en marcha no lo vuelve a abrir`() {
        val nav = MovementNavState()
        nav.onRecordingChanged(isRecording = true)

        nav.close()
        nav.onRecordingChanged(isRecording = true)

        assertFalse(nav.isOpen, "el tracker se reabrió contra la voluntad de quien lo cerró")
    }

    @Test
    fun `si ya se estaba en otra pantalla del pilar no se mueve de ahi`() {
        val nav = MovementNavState()
        nav.openRouteDetail(SUBIDA_AL_CERRO)

        nav.onRecordingChanged(isRecording = true)

        assertEquals(MovementDestination.RouteDetail(SUBIDA_AL_CERRO), nav.destination)
    }

    @Test
    fun `la siguiente salida se vuelve a ensenar`() {
        val nav = MovementNavState()
        nav.onRecordingChanged(isRecording = true)
        nav.close()

        nav.onRecordingChanged(isRecording = false)
        nav.onRecordingChanged(isRecording = true)

        assertEquals(MovementDestination.Tracker(), nav.destination)
    }

    @Test
    fun `recrear la pantalla no cierra el tracker ni olvida la ruta`() {
        val nav = MovementNavState()
        nav.openRoutes()
        nav.openRouteDetail(SUBIDA_AL_CERRO)
        nav.openTrackerFollowing(SUBIDA_AL_CERRO)

        val restored = recreated(nav)

        assertEquals(MovementDestination.Tracker(followRouteId = SUBIDA_AL_CERRO), restored.destination)
        restored.back()
        assertEquals(MovementDestination.RouteDetail(SUBIDA_AL_CERRO), restored.destination)
        restored.back()
        assertEquals(MovementDestination.Routes, restored.destination)
    }

    @Test
    fun `recreada con el tracker ya ensenado no lo reabre al cerrarlo`() {
        val nav = MovementNavState()
        nav.onRecordingChanged(isRecording = true)
        nav.close()

        val restored = recreated(nav)
        restored.onRecordingChanged(isRecording = true)

        assertFalse(restored.isOpen)
    }

    @Test
    fun `cada destino sobrevive a guardarse como texto`() {
        listOf(
            MovementDestination.Tracker(),
            MovementDestination.Tracker(followRouteId = SUBIDA_AL_CERRO),
            MovementDestination.History,
            MovementDestination.Routes,
            MovementDestination.SessionDetail(sessionId = 42),
            MovementDestination.RouteDetail(routeId = SUBIDA_AL_CERRO),
        ).forEach { destination ->
            assertEquals(destination, MovementDestinationCodec.decode(MovementDestinationCodec.encode(destination)))
        }
    }

    @Test
    fun `lo que no se entiende al volver se descarta en vez de fallar`() {
        assertNull(MovementDestinationCodec.decode("perfil:3"))
        assertNull(MovementDestinationCodec.decode("session:"))
    }

    private fun recreated(nav: MovementNavState): MovementNavState {
        val saved = with(MovementNavState.Saver) { anyValueIsSaveable.save(nav) }
        return MovementNavState.Saver.restore(checkNotNull(saved)) ?: error("no se restauró")
    }
}
