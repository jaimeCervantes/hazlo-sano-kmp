package com.hazlosano.domain.usecase

import com.hazlosano.domain.model.FeedPost
import com.hazlosano.domain.model.HazloChampion
import com.hazlosano.domain.model.HomeContent
import com.hazlosano.domain.model.PillarAction
import com.hazlosano.domain.model.PillarOverview
import com.hazlosano.domain.model.PillarType
import com.hazlosano.domain.repository.HomeRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertSame

class GetHomeContentUseCaseTest {

    @Test
    fun `el inicio es lo que da el repositorio`() = runTest {
        val content = HomeContent(
            headerTitle = "Hola",
            headerSubtitle = "Hoy",
            pillars = listOf(
                PillarOverview(PillarType.MOVEMENT, "Movimiento", "3 km", "esta semana", "", action = PillarAction.TRACKER),
            ),
            champions = listOf(HazloChampion("Ana", "Corredora", "120 km", "")),
            feedPosts = listOf(FeedPost("Ana", "hace 1 h", "ana", PillarType.SLEEP, "Dormí 8 h", null, likes = 3, comments = 1)),
        )
        val repository = object : HomeRepository {
            override suspend fun getHomeContent(): HomeContent = content
        }

        assertSame(content, GetHomeContentUseCase(repository)())
    }
}
