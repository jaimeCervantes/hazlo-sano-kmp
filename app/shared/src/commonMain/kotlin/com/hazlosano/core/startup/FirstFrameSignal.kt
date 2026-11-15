package com.hazlosano.core.startup

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CompletableDeferred

/**
 * Avisa cuando el app ya pintó su primera pantalla, para dejar para después lo que no hace falta
 * para verla.
 *
 * Se espera al cuadro y no a un tiempo fijo: un `delay` sería demasiado en un teléfono rápido y
 * demasiado poco en uno lento, que es justo donde importa.
 */
class FirstFrameSignal {

    private val drawn = CompletableDeferred<Unit>()

    val isDrawn: Boolean get() = drawn.isCompleted

    /** Suspende hasta que [ReportFirstFrame] haya visto pintado el primer cuadro. */
    suspend fun awaitDrawn() {
        drawn.await()
    }

    internal fun markDrawn() {
        drawn.complete(Unit)
    }
}

/**
 * Marca [signal] en cuanto el primer cuadro está en pantalla.
 *
 * `LaunchedEffect` arranca cuando la primera composición ya se aplicó, y `withFrameNanos` espera al
 * siguiente cuadro: para entonces el primero ya se dibujó.
 */
@Composable
fun ReportFirstFrame(signal: FirstFrameSignal) {
    LaunchedEffect(signal) {
        withFrameNanos { }
        signal.markDrawn()
    }
}
