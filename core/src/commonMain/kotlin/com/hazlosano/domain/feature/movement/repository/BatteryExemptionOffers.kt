package com.hazlosano.domain.feature.movement.repository

/**
 * Si ya se ofreció excluir el app del ahorro de batería.
 *
 * Se ofrece **una sola vez**: quien dice «ahora no» ya decidió, y preguntárselo en cada salida sería
 * insistir. Aparte de los ajustes que la persona elige porque no es uno de ellos: es memoria del app
 * sobre lo que ya preguntó.
 */
interface BatteryExemptionOffers {
    suspend fun wasOffered(): Boolean

    suspend fun markOffered()
}
