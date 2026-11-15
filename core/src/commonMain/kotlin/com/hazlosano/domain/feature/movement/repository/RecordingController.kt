package com.hazlosano.domain.feature.movement.repository

import com.hazlosano.domain.feature.movement.model.RecordingState
import kotlinx.coroutines.flow.StateFlow

/**
 * Owns the session being recorded, wherever it actually runs: on Android a foreground service keeps
 * it alive outside the app, while other targets record in process. The tracker screen observes this
 * instead of holding the recording itself, so leaving the screen cannot end a session.
 */
interface RecordingController {
    /** The session in progress. Goes back to empty once a finished session has been saved. */
    val state: StateFlow<RecordingState>

    /**
     * The session that was just saved, for the screen to confirm it, or null when there is nothing
     * pending to confirm. It is not part of [state] because a finished session no longer belongs to
     * the tracker: it belongs to the history.
     */
    val lastSavedSession: StateFlow<RecordingState?>

    /**
     * [captureTrace] asks for every reading the receiver delivers to be kept, with the filter's
     * verdict, so the thresholds can be calibrated against a real GPS. It belongs to the recording
     * being started rather than to the app, which is why it is an argument and not a setting.
     *
     * [routeId] es la ruta que esta salida va siguiendo, o `null` si se sale sin ninguna. Viaja desde
     * aquí hasta la fila de la sesión: `MovementSessionEntity.routeId` llevaba desde que existe
     * guardando siempre `null` porque nadie tenía cómo decírselo.
     *
     * **No implica seguimiento.** Con la ruta cargada se dibuja el trazado debajo del recorrido real
     * y nada más: avisar de un desvío es otra cosa, y es C3 del backlog.
     */
    fun startRecording(captureTrace: Boolean = false, routeId: Long? = null)

    fun stopRecording()

    /** Drops the confirmation once the screen has shown it. */
    fun acknowledgeSavedSession()

    /**
     * La salida que el proceso dejó a medias y se acaba de guardar al recuperarla, para que la
     * pantalla lo cuente, o `null` si no hay nada que contar. Aparte de [lastSavedSession] porque
     * decir «sesión guardada» de algo que nadie detuvo sería mentir sobre lo que pasó.
     */
    val recoveredSession: StateFlow<RecordingState?>

    /**
     * Si el proceso murió grabando, retoma esa salida cuando es reciente y la guarda en el historial
     * cuando no (ver `ResolveInterruptedRecordingUseCase`). No hace nada si hay una grabación viva:
     * esa no está interrumpida. Se llama al arrancar el app.
     */
    suspend fun recoverInterruptedRecording()

    fun acknowledgeRecoveredSession()
}
