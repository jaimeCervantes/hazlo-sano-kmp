package com.hazlosano.feature.sleep.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import com.hazlosano.feature.catalog.presentation.PillarCatalogUiState
import com.hazlosano.feature.pillar.presentation.PillarHighlightsUiState
import com.hazlosano.feature.sleep.presentation.SleepUiState
import com.hazlosano.feature.sleep.presentation.SleepViewModel
import com.hazlosano.domain.model.SleepSession
import com.hazlosano.domain.repository.SleepSessionRepository
import com.hazlosano.domain.usecase.GetSleepAnalysisUseCase
import kotlin.test.Test
import kotlin.test.assertEquals

/** `features/arranque_rapido.feature`, slice 2: el permiso de Actividad Física se pide en Sueño. */
@OptIn(ExperimentalTestApi::class)
class PermisoEnSuenoTest {

    private var activated = 0
    private var settingsOpened = 0

    @Test
    fun `con el permiso concedido no hay tarjeta`() = runComposeUiTest {
        setContent { card(SleepPermissionState.GRANTED) }

        onNodeWithTag(SleepPermissionTags.CARD).assertDoesNotExist()
    }

    @Test
    fun `sin conceder explica para que es y Activar lo pide`() = runComposeUiTest {
        setContent { card(SleepPermissionState.CAN_ASK) }

        onNodeWithText("No graba audio ni video", substring = true).assertIsDisplayed()
        onNodeWithText("Activar").performClick()

        assertEquals(1, activated)
        assertEquals(0, settingsOpened)
    }

    @Test
    fun `negado sin poder volver a pedirlo lleva a los ajustes`() = runComposeUiTest {
        setContent { card(SleepPermissionState.BLOCKED) }

        onNodeWithText("Actívalo en los ajustes del teléfono", substring = true).assertIsDisplayed()
        onNodeWithText("Abrir ajustes").performClick()

        assertEquals(0, activated, "pedirlo bloqueado no enseñaría ningún diálogo")
        assertEquals(1, settingsOpened)
    }

    @Test
    fun `el pilar de Sueno pone la tarjeta arriba de todo cuando falta el permiso`() = runComposeUiTest {
        setContent {
            SleepDashboardContent(
                state = SleepUiState.Loading,
                highlights = PillarHighlightsUiState.Loading,
                catalogState = PillarCatalogUiState.Loading,
                onRetryCatalog = {},
                onRefresh = null,
                onCardClick = {},
                permissionState = SleepPermissionState.CAN_ASK,
                onActivatePermission = { activated++ },
            )
        }

        onNodeWithTag(SleepPermissionTags.CARD).assertIsDisplayed()
        onNodeWithTag(SleepPermissionTags.ACTION).performClick()
        assertEquals(1, activated)
    }

    @Test
    fun `el pilar de Sueno de escritorio no pide permiso`() = runComposeUiTest {
        val repository = object : SleepSessionRepository {
            override suspend fun getSleepSessions(from: Long, to: Long): List<SleepSession> = emptyList()
            override suspend fun saveSleepSession(session: SleepSession) = Unit
        }
        setContent {
            SleepScreen(
                viewModel = SleepViewModel(GetSleepAnalysisUseCase(repository), repository),
                highlights = PillarHighlightsUiState.Loading,
                catalogState = PillarCatalogUiState.Loading,
                onRetryCatalog = {},
                onOpenInfo = {},
            )
        }

        onNodeWithTag(SleepPermissionTags.CARD).assertDoesNotExist()
    }

    @Composable
    private fun card(state: SleepPermissionState) {
        SleepPermissionCard(
            state = state,
            onActivate = { activated++ },
            onOpenSettings = { settingsOpened++ },
        )
    }
}
