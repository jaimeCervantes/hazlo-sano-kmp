package com.hazlosano.buildlogic.coverage

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `features/pruebas_y_cobertura.feature`, slice 1: changeCoverage. */
class ChangeCoverageTest {

    private val measured = MeasuredCode(modules = setOf("core", "app/shared"), sourceSets = setOf("commonMain", "jvmMain"))
    private val geoPath = "core/src/commonMain/kotlin/com/hazlosano/domain/geo/GeoDistance.kt"
    private val geoKey = SourceKey("com/hazlosano/domain/geo", "GeoDistance.kt")

    /** [executable] líneas desde la 1, de las que las primeras [covered] están cubiertas. */
    private fun geo(executable: Int, covered: Int): ChangeCoverageResult = ChangeCoverage.compute(
        changes = mapOf(geoPath to (1..executable).toSet()),
        report = mapOf(geoKey to (1..executable).associateWith { it <= covered }),
        measuredCode = measured,
    )

    @Test
    fun `10 lineas con 8 cubiertas pasa con 80 por ciento`() {
        val result = geo(executable = 10, covered = 8)

        assertEquals(80.0, result.percent)
        assertTrue(result.passes(80.0))
    }

    @Test
    fun `10 lineas con 7 cubiertas falla y lista las 3 sin cubrir`() {
        val result = geo(executable = 10, covered = 7)

        assertEquals(70.0, result.percent)
        assertFalse(result.passes(80.0))
        assertEquals(listOf(8, 9, 10).map { UncoveredLine(geoPath, it) }, result.uncovered)
    }

    @Test
    fun `sin lineas ejecutables no hay nada que medir y pasa`() {
        val result = ChangeCoverage.compute(
            changes = mapOf(geoPath to setOf(1, 2)),
            // Comentarios e imports: el reporte no las trae como ejecutables.
            report = mapOf(geoKey to mapOf(30 to true)),
            measuredCode = measured,
        )

        assertNull(result.percent)
        assertTrue(result.passes(80.0))
    }

    @Test
    fun `el codigo que Kover no mide se lista aparte sin contar`() {
        val sleepMonitor = "app/shared/src/androidMain/kotlin/com/hazlosano/data/sleep/SleepMonitor.kt"
        val changes = mapOf(geoPath to (1..10).toSet(), sleepMonitor to setOf(40, 41))
        val report = mapOf(geoKey to (1..10).associateWith { it <= 9 })

        val result = ChangeCoverage.compute(changes, report, measured)

        assertEquals(90.0, result.percent)
        assertEquals(listOf(sleepMonitor), result.unmeasuredFiles)
    }

    @Test
    fun `las lineas de pruebas y las de modulos sin Kover no cuentan como medidas`() {
        val changes = mapOf(
            "core/src/commonTest/kotlin/com/hazlosano/domain/geo/GeoDistanceTest.kt" to setOf(1, 2),
            "server/src/main/kotlin/com/hazlosano/Application.kt" to setOf(5),
        )

        val result = ChangeCoverage.compute(changes, emptyMap(), measured)

        assertEquals(0, result.measured)
        assertEquals(listOf("server/src/main/kotlin/com/hazlosano/Application.kt"), result.unmeasuredFiles)
    }

    @Test
    fun `un archivo medido que el reporte no trae no cuenta`() {
        val generated = "app/shared/src/commonMain/kotlin/com/hazlosano/data/db/Interfaz.kt"

        val result = ChangeCoverage.compute(mapOf(generated to setOf(1, 2, 3)), emptyMap(), measured)

        assertEquals(0, result.measured)
        assertTrue(result.unmeasuredFiles.isEmpty())
    }
}
