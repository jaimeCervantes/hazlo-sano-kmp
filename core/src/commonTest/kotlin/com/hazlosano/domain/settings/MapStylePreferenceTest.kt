package com.hazlosano.domain.settings

import kotlin.test.Test
import kotlin.test.assertEquals

/** `features/mapa_sin_senal.feature`, slice 5: el estilo elegido se guarda y se vuelve a leer. */
class MapStylePreferenceTest {

    @Test
    fun `sin haber elegido nada el mapa sale con calles`() {
        assertEquals(MapStylePreference.STREETS, MapStylePreference.DEFAULT)
        assertEquals(MapStylePreference.STREETS, MapStylePreference.fromStoredValue(null))
    }

    @Test
    fun `cada estilo se lee como se guardo`() {
        MapStylePreference.entries.forEach { preference ->
            assertEquals(preference, MapStylePreference.fromStoredValue(preference.storedValue))
        }
    }

    // Puede llegar de una versión futura con satélite, o de una base editada a mano.
    @Test
    fun `un valor que no se reconoce vuelve a las calles`() {
        assertEquals(MapStylePreference.STREETS, MapStylePreference.fromStoredValue("SATELLITE"))
    }
}
