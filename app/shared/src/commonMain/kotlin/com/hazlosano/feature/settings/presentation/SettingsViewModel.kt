package com.hazlosano.feature.settings.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hazlosano.data.movement.map.NoRegionCatalog
import com.hazlosano.data.movement.map.UnavailableRegionMaps
import com.hazlosano.domain.feature.movement.model.MapRegion
import com.hazlosano.domain.feature.movement.model.OfflineMapState
import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.feature.movement.repository.RegionCatalogRepository
import com.hazlosano.domain.settings.AppSettingsRepository
import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.MapStylePreference
import com.hazlosano.domain.settings.ThemePreference
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Una región del índice y en qué van sus dos descargas: sus calles y su relieve. */
data class RegionDownloads(
    val region: MapRegion,
    val streets: OfflineMapState,
    val relief: OfflineMapState,
)

/**
 * Los ajustes de la persona.
 *
 * No hay estado de carga ni de error, y es una decisión: el tema tiene siempre una respuesta —seguir
 * al sistema, si nunca se eligió otra cosa— así que una pantalla que dijera "cargando ajustes" o
 * "no se pudieron leer" estaría inventando dos situaciones que no existen.
 */
class SettingsViewModel(
    private val repository: AppSettingsRepository,
    private val catalog: RegionCatalogRepository = NoRegionCatalog,
    private val regionMaps: OfflineRegionMaps = UnavailableRegionMaps,
) : ViewModel() {

    /**
     * Las regiones que se pueden bajar para usar sin señal, cada una con sus dos descargas. Una
     * descarga no depende de esta pantalla: sigue si se sale.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val regions: StateFlow<List<RegionDownloads>> = catalog.regions
        .flatMapLatest { list ->
            if (list.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(
                    list.map { region ->
                        combine(regionMaps.streets(region).state, regionMaps.relief(region).state) { streets, relief ->
                            RegionDownloads(region, streets, relief)
                        }
                    },
                ) { it.toList() }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    /** Pone al día el índice de regiones. Sin red se queda con el que había. */
    fun refreshRegions() {
        viewModelScope.launch { catalog.refresh() }
    }

    fun downloadStreets(region: MapRegion) {
        regionMaps.streets(region).download()
    }

    fun deleteStreets(region: MapRegion) {
        regionMaps.streets(region).delete()
    }

    fun downloadRelief(region: MapRegion) {
        regionMaps.relief(region).download()
    }

    fun deleteRelief(region: MapRegion) {
        regionMaps.relief(region).delete()
    }

    val mapStylePreference: StateFlow<MapStylePreference> = repository.mapStylePreference()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = MapStylePreference.DEFAULT,
        )

    fun chooseMapStyle(preference: MapStylePreference) {
        viewModelScope.launch { repository.setMapStylePreference(preference) }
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
