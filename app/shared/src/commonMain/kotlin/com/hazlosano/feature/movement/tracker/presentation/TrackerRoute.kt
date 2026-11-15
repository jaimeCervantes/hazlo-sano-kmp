package com.hazlosano.feature.movement.tracker.presentation

import com.hazlosano.domain.feature.movement.model.RecordingState

/**
 * La ruta que el tracker tiene que dibujar: la del destino con que se llegó o, si se llegó sin
 * ninguna, la de la salida que se está grabando.
 *
 * La segunda existe por las salidas retomadas tras morir el proceso: la pantalla ya no recuerda
 * desde dónde se llegó, pero la grabación sí sabe qué ruta sigue. Sin grabación en curso no cuenta:
 * una salida terminada no tiene por qué seguir pintando su ruta.
 */
fun routeToFollow(destinationRouteId: Long?, recording: RecordingState): Long? =
    destinationRouteId ?: recording.routeId.takeIf { recording.isRecording }
