package com.hazlosano.baselineprofile

import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Cuánto tarda el app en pintar su primera pantalla, en frío, medido en el teléfono conectado.
 *
 * Se corre con `.\gradlew.bat :app:baselineprofile:connectedBenchmarkReleaseAndroidTest`, que
 * instala la variante `benchmarkRelease` (R8, no depurable, firmada con la llave de debug) encima del
 * app del teléfono sin borrar sus datos. Ver `docs/medir-arranque.md`, sección 8.
 *
 * Son los dos estados en que llega el app a quien la usa: sin compilar, como recién instalada por
 * `adb` o Drive, y con el perfil de arranque ya aplicado, como la deja Play o el teléfono con el tiempo.
 * El tracker es la referencia: un app más chica, en el mismo teléfono y el mismo día.
 */
@RunWith(AndroidJUnit4::class)
class StartupBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun arranqueSinCompilar() = startHazloSano(CompilationMode.None())

    @Test
    fun arranqueConPerfil() = startHazloSano(CompilationMode.Partial(BaselineProfileMode.Require))

    /**
     * Sin compilar, como Hazlo Sano en [arranqueSinCompilar]: lo justo es comparar el mismo estado.
     * Borra lo que Android había precompilado del tracker; el teléfono lo vuelve a hacer solo, inactivo
     * y cargando.
     */
    @Test
    fun arranqueDelTrackerDeReferencia() = rule.measureRepeated(
        packageName = TRACKER,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = CompilationMode.None(),
        startupMode = StartupMode.COLD,
        iterations = ITERATIONS,
    ) {
        pressHome()
        startActivityAndWait()
    }

    private fun startHazloSano(compilationMode: CompilationMode) = rule.measureRepeated(
        packageName = HAZLO_SANO,
        metrics = listOf(StartupTimingMetric()),
        compilationMode = compilationMode,
        startupMode = StartupMode.COLD,
        iterations = ITERATIONS,
    ) {
        pressHome()
        startActivityAndWait()
        // El tiempo medido acaba en el primer cuadro; esperar a Inicio sólo asegura que cada
        // arranque terminó de verdad antes de matar el proceso para el siguiente.
        device.wait(Until.hasObject(By.text("Inicio")), TIMEOUT_MILLIS)
    }

    private companion object {
        const val HAZLO_SANO = "com.hazlosano"
        const val TRACKER = "com.hazlosano.tracker"

        // Diez, no cinco: macrobenchmark da la mediana y los extremos, y con diez una corrida rara pesa
        // poco. Cada arranque en frío del teléfono lento tarda unos segundos; los tres, pocos minutos.
        const val ITERATIONS = 10
        const val TIMEOUT_MILLIS = 10_000L
    }
}
