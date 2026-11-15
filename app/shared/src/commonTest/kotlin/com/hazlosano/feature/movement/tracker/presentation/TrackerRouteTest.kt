package com.hazlosano.feature.movement.tracker.presentation

import com.hazlosano.domain.feature.movement.model.RecordingState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val SUBIDA_AL_CERRO = 7L
private const val CANADA_DEL_MOLINO = 9L

class TrackerRouteTest {

    private val grabandoLaSubida = RecordingState(isRecording = true, routeId = SUBIDA_AL_CERRO)

    @Test
    fun `una salida retomada vuelve a dibujar su ruta aunque se llegue sin destino`() {
        assertEquals(SUBIDA_AL_CERRO, routeToFollow(destinationRouteId = null, recording = grabandoLaSubida))
    }

    @Test
    fun `el destino con que se llega manda sobre la grabacion`() {
        assertEquals(CANADA_DEL_MOLINO, routeToFollow(CANADA_DEL_MOLINO, grabandoLaSubida))
    }

    @Test
    fun `sin grabacion en curso no se pinta la ruta de una salida terminada`() {
        assertNull(routeToFollow(null, RecordingState(isRecording = false, routeId = SUBIDA_AL_CERRO)))
    }

    @Test
    fun `sin destino ni ruta en la salida no hay nada que dibujar`() {
        assertNull(routeToFollow(null, RecordingState(isRecording = true)))
    }
}
