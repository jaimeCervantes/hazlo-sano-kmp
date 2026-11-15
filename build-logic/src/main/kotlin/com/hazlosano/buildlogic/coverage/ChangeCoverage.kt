package com.hazlosano.buildlogic.coverage

/** Una línea del cambio que ninguna prueba ejecutó. */
data class UncoveredLine(val path: String, val line: Int)

/**
 * La cobertura de un cambio: cuántas de sus líneas ejecutables se cubrieron, cuáles no, y qué
 * archivos tocó que Kover no mide.
 */
data class ChangeCoverageResult(
    val measured: Int,
    val covered: Int,
    val uncovered: List<UncoveredLine>,
    val unmeasuredFiles: List<String>,
) {
    /** `null` cuando el cambio no tiene líneas ejecutables medidas: no hay porcentaje que dar. */
    val percent: Double? get() = if (measured == 0) null else covered * 100.0 / measured

    fun passes(minimumPercent: Double): Boolean = percent?.let { it >= minimumPercent } ?: true
}

/**
 * Qué código mide Kover: los módulos que tienen el plugin y, dentro de ellos, los source sets cuyas
 * pruebas corren en la computadora. Un archivo de otro módulo o de otro source set (Android antes de
 * tener pruebas de Robolectric, iOS, web) es "sin medir": se lista aparte, sin contar como cubierto ni
 * como fallo.
 */
data class MeasuredCode(
    val modules: Set<String>,
    val sourceSets: Set<String>,
)

object ChangeCoverage {

    /** `core/src/commonMain/kotlin/com/hazlosano/x/Y.kt` → módulo, source set, paquete y archivo. */
    private val sourcePath = Regex("""^(.+)/src/([^/]+)/kotlin/(?:(.+)/)?([^/]+\.kt)$""")

    fun compute(
        changes: Map<String, Set<Int>>,
        report: Map<SourceKey, Map<Int, Boolean>>,
        measuredCode: MeasuredCode,
    ): ChangeCoverageResult {
        var measured = 0
        var covered = 0
        val uncovered = mutableListOf<UncoveredLine>()
        val unmeasured = mutableListOf<String>()

        for ((path, lines) in changes.toSortedMap()) {
            val match = sourcePath.matchEntire(path.replace('\\', '/')) ?: continue
            val (module, sourceSet, packagePath, fileName) = match.destructured
            // Las pruebas no se miden a sí mismas.
            if (sourceSet.contains("Test", ignoreCase = true)) continue

            if (module !in measuredCode.modules || sourceSet !in measuredCode.sourceSets) {
                unmeasured += path
                continue
            }
            // Un archivo medido que el reporte no trae no tiene líneas ejecutables (sólo interfaces,
            // constantes) o está excluido a propósito (código generado): no cuenta.
            val fileLines = report[SourceKey(packagePath, fileName)] ?: continue
            for (line in lines.sorted()) {
                val isCovered = fileLines[line] ?: continue
                measured++
                if (isCovered) covered++ else uncovered += UncoveredLine(path, line)
            }
        }
        return ChangeCoverageResult(measured, covered, uncovered, unmeasured)
    }
}
