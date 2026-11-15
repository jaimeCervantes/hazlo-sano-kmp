package com.hazlosano.domain.feature.movement.model

/**
 * Lo que quedó escrito de una salida que no llegó a detenerse: el proceso murió a mitad.
 *
 * [points] son los puntos que el filtro ya había confirmado, los mismos que habrían acabado en la
 * sesión. El tramo que el filtro aún retenía no está, porque murió con el proceso.
 */
data class InterruptedRecording(
    val startedAtMillis: Long,
    val routeId: Long?,
    val points: List<UserLocation>,
)

/**
 * La salida tal como habría quedado al detenerla en su último punto.
 *
 * **Termina en su último punto y no en la hora en que se recupera**, por la misma razón que
 * [stopped] recorta la espera de una salida olvidada: lo que pasó después no es parte de la salida,
 * y aquí ni siquiera se sabe cuánto duró. La distancia se vuelve a sumar con [recorded], la misma
 * cuenta que hace la grabación en vivo, para que lo recuperado mida igual que lo detenido a mano.
 */
fun InterruptedRecording.finished(): RecordingState {
    val recording = points.fold(RecordingState().started(startedAtMillis)) { state, point ->
        state.recorded(point)
    }
    val endedAt = points.lastOrNull()?.timestamp ?: startedAtMillis
    return recording.elapsedAt(endedAt).copy(isRecording = false)
}
