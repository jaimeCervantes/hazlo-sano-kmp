package com.hazlosano.feature.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hazlosano.data.movement.map.UnavailableOfflineMap
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository
import com.hazlosano.domain.settings.AppSettingsRepository
import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.ThemePreference
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Los ajustes de la persona.
 *
 * No hay estado de carga ni de error, y es una decisión: el tema tiene siempre una respuesta —seguir
 * al sistema, si nunca se eligió otra cosa— así que una pantalla que dijera "cargando ajustes" o
 * "no se pudieron leer" estaría inventando dos situaciones que no existen.
 */
class SettingsViewModel(
    private val repository: AppSettingsRepository,
    private val offlineMap: OfflineMapRepository = UnavailableOfflineMap,
) : ViewModel() {

    /** El mapa para usar sin señal. Su descarga no depende de esta pantalla: sigue si se sale. */
    val offlineMapState: StateFlow<OfflineMapState> = offlineMap.state

    fun downloadOfflineMap() {
        offlineMap.download()
    }

    fun deleteOfflineMap() {
        offlineMap.delete()
    }

    val themePreference: StateFlow<ThemePreference> = repository.themePreference()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = ThemePreference.DEFAULT,
        )

    val languagePreference: StateFlow<LanguagePreference> = repository.languagePreference()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = LanguagePreference.DEFAULT,
        )

    /** Los dos ajustes juntos, y [Appearance.Loading] hasta que la base haya contestado ambos. */
    val appearance: StateFlow<Appearance> =
        combine(repository.themePreference(), repository.languagePreference()) { theme, language ->
            Appearance.Ready(theme, language)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = Appearance.Loading,
        )

    fun chooseTheme(preference: ThemePreference) {
        viewModelScope.launch { repository.setThemePreference(preference) }
    }

    fun chooseLanguage(preference: LanguagePreference) {
        viewModelScope.launch { repository.setLanguagePreference(preference) }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
