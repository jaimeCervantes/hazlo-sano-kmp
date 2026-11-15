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
 * Cuánto puede llevar una salida interrumpida sin dar señales y seguir siendo la misma.
 *
 * Media hora cubre de sobra una foto, un video o contestar un mensaje. Más que eso ya es una salida
 * olvidada: retomarla sumaría la espera a su duración, así que se guarda tal como quedó.
 */
const val MILLIS_RESUMABLE_AFTER_INTERRUPTION = 30 * 60 * 1_000L

/** Cuándo dio la salida su última señal: su último punto, o su arranque si no llegó a tener ninguno. */
val InterruptedRecording.lastActivityAtMillis: Long
    get() = points.lastOrNull()?.timestamp ?: startedAtMillis

fun InterruptedRecording.isResumableAt(nowMillis: Long): Boolean =
    nowMillis - lastActivityAtMillis <= MILLIS_RESUMABLE_AFTER_INTERRUPTION

/**
 * La salida tal como habría quedado al detenerla en su último punto.
 *
 * **Termina en su último punto y no en la hora en que se recupera**, por la misma razón que
 * [stopped] recorta la espera de una salida olvidada: lo que pasó después no es parte de la salida,
 * y aquí ni siquiera se sabe cuánto duró.
 */
fun InterruptedRecording.finished(): RecordingState =
    replayed().elapsedAt(lastActivityAtMillis).copy(isRecording = false)

/**
 * La salida grabándose otra vez, con todo lo de antes, para seguir sumándole puntos.
 *
 * Conserva la hora de inicio original, así que el tiempo que el proceso estuvo muerto cuenta en la
 * duración: la salida siguió mientras tanto. El siguiente punto se une al último en línea recta.
 */
fun InterruptedRecording.resumed(nowMillis: Long): RecordingState = replayed().elapsedAt(nowMillis)

/**
 * La distancia se vuelve a sumar con [recorded], la misma cuenta que hace la grabación en vivo, para
 * que lo recuperado mida igual que lo grabado sin interrupciones.
 */
private fun InterruptedRecording.replayed(): RecordingState =
    points.fold(RecordingState().started(startedAtMillis, routeId)) { state, point ->
        state.recorded(point)
    }
