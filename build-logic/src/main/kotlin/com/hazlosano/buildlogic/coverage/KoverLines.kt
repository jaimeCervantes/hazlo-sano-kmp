package com.hazlosano.buildlogic.coverage

/** Un archivo fuente como lo nombra el reporte: su paquete en forma de ruta y su nombre. */
data class SourceKey(val packagePath: String, val fileName: String)

/**
 * Qué líneas ejecutables de cada archivo cubrieron las pruebas, según el XML de Kover.
 *
 * El XML sigue el formato de JaCoCo: cada `<sourcefile>` lista sus líneas ejecutables como
 * `<line nr="12" mi="0" ci="3" …/>`, con las instrucciones perdidas (`mi`) y cubiertas (`ci`). Una
 * línea cuenta como cubierta si alguna de sus instrucciones se ejecutó. Las líneas que no aparecen no
 * son ejecutables (blancos, comentarios, `import`, firmas) y no cuentan.
 */
object KoverLines {

    private val packageBlock = Regex("""<package name="([^"]*)">(.*?)</package>""", RegexOption.DOT_MATCHES_ALL)
    private val sourceBlock = Regex("""<sourcefile name="([^"]+)">(.*?)</sourcefile>""", RegexOption.DOT_MATCHES_ALL)
    private val lineTag = Regex("""<line nr="(\d+)" mi="(\d+)" ci="(\d+)"""")

    fun fromXml(xml: String): Map<SourceKey, Map<Int, Boolean>> {
        val result = mutableMapOf<SourceKey, MutableMap<Int, Boolean>>()
        for (pkg in packageBlock.findAll(xml)) {
            val packagePath = pkg.groupValues[1]
            for (source in sourceBlock.findAll(pkg.groupValues[2])) {
                val lines = result.getOrPut(SourceKey(packagePath, source.groupValues[1])) { mutableMapOf() }
                for (line in lineTag.findAll(source.groupValues[2])) {
                    val nr = line.groupValues[1].toInt()
                    val covered = line.groupValues[3].toInt() > 0
                    // Si dos variantes (jvm, android) reportan la misma línea, basta con que una la cubra.
                    lines[nr] = (lines[nr] ?: false) || covered
                }
            }
        }
        return result
    }
}
