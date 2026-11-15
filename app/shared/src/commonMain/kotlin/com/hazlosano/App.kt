package com.hazlosano

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.hazlosano.core.ui.HazloLanguage
import com.hazlosano.core.ui.image.HazloImageLoader
import com.hazlosano.core.ui.theme.HazloSanoTheme
import com.hazlosano.domain.usecase.GetHomeContentUseCase
import com.hazlosano.feature.main.ui.MainScreen
import com.hazlosano.feature.home.presentation.HomeViewModel
import com.hazlosano.feature.sleep.presentation.SleepViewModel
import com.hazlosano.data.movement.createRecordingController
import com.hazlosano.data.repository.MockHomeRepository
import com.hazlosano.data.sleep.SleepSessionRepositoryImpl
import com.hazlosano.data.sleep.createSleepDataSource
import com.hazlosano.domain.usecase.GetSleepAnalysisUseCase
import com.hazlosano.domain.repository.SleepSessionRepository
import com.hazlosano.domain.settings.resolvesToDark
import com.hazlosano.feature.settings.presentation.Appearance
import com.hazlosano.feature.settings.presentation.rememberSettingsViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun App() {
    val viewModel = remember {
        HomeViewModel(GetHomeContentUseCase(MockHomeRepository()))
    }
    val sleepSessionRepository: SleepSessionRepository = remember {
        SleepSessionRepositoryImpl(createSleepDataSource())
    }
    val getSleepAnalysisUseCase = remember {
        GetSleepAnalysisUseCase(sleepSessionRepository)
    }
    val sleepViewModel = remember {
        SleepViewModel(
            getSleepAnalysisUseCase,
            sleepSessionRepository,
        )
    }
    // El estado entero y no el análisis aplanado: `SleepUiState` distingue «todavía se está
    // leyendo» de «no se pudo», y el Inicio necesita esa diferencia para saber si reservar el hueco
    // del resumen o no reservar nada.
    val sleepState by sleepViewModel.uiState.collectAsState()

    val scope = rememberCoroutineScope()

    // Si el proceso murió grabando una salida, se guarda ahora hasta donde llegó. Al arrancar y no
    // al abrir el tracker, para que el historial la tenga aunque no se pase por él.
    LaunchedEffect(Unit) {
        createRecordingController().recoverInterruptedRecording()
    }

    // El catálogo ya no se siembra aquí: cada pestaña de pilar lo pide al sitio cuando se abre, y
    // guarda lo leído para poder abrirse sin red la próxima vez.
    LaunchedEffect(Unit) {
        delay(3000L)
        sleepViewModel.refresh()
        delay(5000L)
        sleepViewModel.refresh()
    }

    val onRefreshSleep: () -> Unit = {
        scope.launch { sleepViewModel.refresh() }
    }

    // Los dos ajustes se leen aquí arriba, que es donde el app entero puede repintarse al cambiarlos.
    // Hasta que la base los dé no se pinta nada —se ve el fondo de la ventana, del color del modo del
    // teléfono—, para no pintar con los del sistema y cambiar a los elegidos un instante después.
    val settingsViewModel = rememberSettingsViewModel()
    val appearance by settingsViewModel.appearance.collectAsState()
    val ready = appearance as? Appearance.Ready ?: return

    HazloSanoTheme(darkTheme = ready.theme.resolvesToDark(isSystemInDarkTheme())) {
        HazloLanguage(ready.language) {
            HazloImageLoader {
                MainScreen(
                    homeViewModel = viewModel,
                    sleepViewModel = sleepViewModel,
                    sleepState = sleepState,
                    onRefreshSleep = onRefreshSleep,
                    sleepSessionRepository = sleepSessionRepository,
                )
            }
        }
    }
}
