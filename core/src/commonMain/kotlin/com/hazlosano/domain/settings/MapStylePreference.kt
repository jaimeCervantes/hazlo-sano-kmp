package com.hazlosano.domain.settings

/**
 * Qué estilo de mapa quiere ver esta persona.
 *
 * [RELIEF] se dibuja sobre el mapa de la región y necesita el relieve bajado: sin los dos, el mapa
 * sale como con [STREETS] aunque se haya elegido. La elección se recuerda igual, para cuando estén.
 */
enum class MapStylePreference {
    /** Calles, veredas y nombres: el mapa de siempre. */
    STREETS,

    /** Lo mismo, con curvas de nivel y sombras del terreno: para ver dónde sube. */
    RELIEF,
    ;

    companion object {
        val DEFAULT: MapStylePreference = STREETS

        /** Un valor que no se reconoce vuelve a las calles en vez de tumbar el mapa. */
        fun fromStoredValue(value: String?): MapStylePreference =
            entries.firstOrNull { it.name == value } ?: DEFAULT
    }

    /** Cómo se guarda. Es el nombre del valor, estable a propósito: la base lo lee después. */
    val storedValue: String get() = name
}
