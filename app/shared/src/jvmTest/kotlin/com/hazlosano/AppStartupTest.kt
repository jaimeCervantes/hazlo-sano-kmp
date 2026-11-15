package com.hazlosano

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import com.hazlosano.data.db.DatabaseProvider
import com.hazlosano.data.db.HazloSanoDatabase
import com.hazlosano.data.db.inMemoryDriver
import kotlin.test.Test

/**
 * El app entero, compuesto en la JVM como lo abre el escritorio: prueba de humo de que todo se arma.
 *
 * `features/arranque_rapido.feature`, slice 3: la primera pantalla sale cuando el tema y el idioma ya
 * se conocen, leídos de la base.
 *
 * Inicializa `DatabaseProvider` con un SQLite en memoria, como hace `main()` en escritorio con un
 * archivo, y lo deja como estaba al terminar: es global, y `SessionRecordingTest`, que corre después
 * en la misma JVM, empezaba a escribir en esta base y fallaba.
 */
@OptIn(ExperimentalTestApi::class)
class AppStartupTest {

    @Test
    fun `al abrir el app se pinta Inicio con su barra de pilares`() = runComposeUiTest {
        val driver = inMemoryDriver()
        HazloSanoDatabase.Schema.create(driver)
        DatabaseProvider.initialize(driver)
        try {
            setContent { App() }

            waitUntil(timeoutMillis = 10_000) { onAllNodesWithText("Inicio").fetchSemanticsNodes().isNotEmpty() }

            onAllNodesWithText("Inicio")[0].assertIsDisplayed()
            for (pillar in listOf("Sueño", "Alimentación", "Movimiento", "Mente")) {
                waitUntil { onAllNodes(hasText(pillar)).fetchSemanticsNodes().isNotEmpty() }
            }
        } finally {
            DatabaseProvider.resetForTests()
        }
    }
}
