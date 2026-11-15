package com.hazlosano.feature.movement.tracker.ui

import androidx.compose.runtime.Composable

/**
 * Si el sistema puede cortar una grabación para ahorrar batería, y cómo pedirle que no.
 *
 * Existe porque algunos fabricantes matan el servicio de grabación aunque esté en primer plano. Sólo
 * Android lo necesita; en los demás targets nunca hace falta.
 */
interface BatteryExemption {
    /** Se pregunta en el momento, no se recuerda: la persona puede haberlo cambiado en ajustes. */
    fun isNeeded(): Boolean

    /** Lleva al diálogo del sistema que excluye el app del ahorro de batería. */
    fun request()
}

@Composable
expect fun rememberBatteryExemption(): BatteryExemption

/** Para los targets donde nada corta la grabación por batería. */
internal object NoBatteryExemptionNeeded : BatteryExemption {
    override fun isNeeded(): Boolean = false
    override fun request() = Unit
}
