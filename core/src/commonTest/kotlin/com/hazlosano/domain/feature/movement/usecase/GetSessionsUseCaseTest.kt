package com.hazlosano.domain.feature.movement.usecase

import com.hazlosano.domain.feature.movement.model.MovementSession
import com.hazlosano.domain.feature.movement.model.UserLocation
import com.hazlosano.domain.feature.movement.repository.MovementSessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class GetSessionsUseCaseTest {

    private val point = UserLocation(latitude = 19.4326, longitude = -99.1332, timestamp = 1_000)
    private val session = MovementSession(
        id = 4,
        routeId = null,
        name = "Salida",
        date = 1_000,
        elapsedTime = 600,
        distanceTraveled = 1500.0,
        previewPoints = listOf(point),
    )

    private val repository = object : MovementSessionRepository {
        override fun getAllSessions(): Flow<List<MovementSession>> = flowOf(listOf(session))
        override fun getSessionPoints(sessionId: Long): Flow<List<UserLocation>> =
            flowOf(if (sessionId == session.id) listOf(point, point.copy(timestamp = 2_000)) else emptyList())
        override suspend fun saveSession(session: MovementSession, rawPoints: List<UserLocation>) = error("no se usa")
        override suspend fun updateDistance(sessionId: Long, distanceMeters: Double) = error("no se usa")
    }

    @Test
    fun `el historial lista las salidas guardadas`() = runTest {
        assertEquals(listOf(session), GetSessionsUseCase(repository)().first())
    }

    @Test
    fun `los puntos son los de la salida pedida`() = runTest {
        val useCase = GetSessionsUseCase(repository)

        assertEquals(2, useCase.getSessionPoints(4).first().size)
        assertEquals(emptyList(), useCase.getSessionPoints(5).first())
    }
}
