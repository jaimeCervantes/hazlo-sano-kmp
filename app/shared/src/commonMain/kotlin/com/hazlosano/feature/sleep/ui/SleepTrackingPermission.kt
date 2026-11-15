package com.hazlosano.feature.sleep.ui

import androidx.compose.runtime.Composable

/** En qué punto está el permiso que necesita medir el sueño solo. */
enum class SleepPermissionState {
    /** Concedido, o este target mide el sueño sin pedir nada. */
    GRANTED,

    /** Sin conceder, y el sistema todavía deja preguntar. */
    CAN_ASK,

    /** Negado de forma que el sistema ya no vuelve a preguntar: sólo queda ir a ajustes. */
    BLOCKED,
}

/**
 * El permiso de Actividad Física, que Android pide para detectar si se duerme.
 *
 * Se pide desde el pilar de Sueño, donde se entiende para qué es, y no al abrir el app: un diálogo
 * del sistema delante de la primera pantalla tapa el app antes de verlo, y pregunta por algo que
 * todavía no tiene contexto.
 */
interface SleepTrackingPermission {
    val state: SleepPermissionState

    /** Lanza el diálogo del sistema. Al concederse, el monitor de sueño arranca. */
    fun request()

    /** Abre los ajustes del app, para cuando el sistema ya no deja preguntar. */
    fun openSettings()
}

@Composable
expect fun rememberSleepTrackingPermission(): SleepTrackingPermission

/** Para los targets que no piden permiso para medir el sueño. */
internal object NoSleepPermissionNeeded : SleepTrackingPermission {
    override val state: SleepPermissionState = SleepPermissionState.GRANTED
    override fun request() = Unit
    override fun openSettings() = Unit
}
