package com.hazlosano.domain.feature.movement.repository

import com.hazlosano.domain.feature.movement.model.InterruptedRecording
import com.hazlosano.domain.feature.movement.model.UserLocation

/**
 * La salida en curso, escrita mientras se graba, para que sobreviva a que el proceso muera.
 *
 * Existe porque Android mata el proceso cuando otra app pide memoria —la cámara grabando video en
 * un teléfono lento basta—, aunque haya un servicio en primer plano. Sin esto, todo lo grabado vivía
 * sólo en memoria y se perdía entero.
 *
 * Guarda una sola salida a la vez: [begin] descarta cualquier otra que hubiera.
 */
interface RecordingCheckpoint {
    suspend fun begin(startedAtMillis: Long, routeId: Long?)

    /** Un punto que el filtro ya confirmó, en el orden en que se grabó. */
    suspend fun append(point: UserLocation)

    /** La salida escrita, o `null` si no hay ninguna. */
    suspend fun load(): InterruptedRecording?

    suspend fun clear()
}
