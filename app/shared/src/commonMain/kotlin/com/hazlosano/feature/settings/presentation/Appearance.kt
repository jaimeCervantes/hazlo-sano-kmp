package com.hazlosano.feature.settings.presentation

import com.hazlosano.domain.settings.LanguagePreference
import com.hazlosano.domain.settings.ThemePreference

/**
 * Con qué tema e idioma se pinta el app.
 *
 * [Loading] existe para no pintar con los del sistema y cambiar un momento después a los elegidos:
 * eso se ve como un parpadeo y, con el idioma, recrea la pantalla entera. Mientras dura se ve el
 * fondo de la ventana, que ya tiene el color del modo del teléfono.
 */
sealed interface Appearance {
    data object Loading : Appearance

    data class Ready(val theme: ThemePreference, val language: LanguagePreference) : Appearance
}
