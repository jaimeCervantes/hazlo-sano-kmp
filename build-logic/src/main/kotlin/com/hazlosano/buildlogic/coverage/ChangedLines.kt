package com.hazlosano.buildlogic.coverage

/**
 * Las líneas nuevas o modificadas de cada archivo, numeradas como quedan en el archivo nuevo.
 *
 * Lee la salida de `git diff -U0`: sin contexto, cada bloque `@@ -a,b +c,d @@` dice exactamente qué
 * líneas del archivo nuevo cambiaron (de `c` a `c + d - 1`). Un archivo borrado (`+++ /dev/null`) no
 * aporta líneas: lo borrado no se puede cubrir.
 */
object ChangedLines {

    private val newFile = Regex("""^\+\+\+ (?:b/)?(.+)$""")
    private val hunk = Regex("""^@@ -\d+(?:,\d+)? \+(\d+)(?:,(\d+))? @@""")

    fun fromUnifiedDiff(diff: String): Map<String, Set<Int>> {
        val result = linkedMapOf<String, MutableSet<Int>>()
        var current: MutableSet<Int>? = null
        for (line in diff.lineSequence().map { it.trimEnd('\r') }) {
            newFile.find(line)?.let { match ->
                val path = match.groupValues[1]
                current = if (path == "/dev/null") null else result.getOrPut(path) { linkedSetOf() }
                return@let
            }
            val target = current ?: continue
            hunk.find(line)?.let { match ->
                val start = match.groupValues[1].toInt()
                val count = match.groupValues[2].ifEmpty { "1" }.toInt()
                for (n in start until start + count) target += n
            }
        }
        return result.filterValues { it.isNotEmpty() }
    }

    /** Un archivo que git todavía no sigue: todas sus líneas son nuevas. */
    fun allLinesOf(path: String, lineCount: Int): Map<String, Set<Int>> =
        if (lineCount == 0) emptyMap() else mapOf(path to (1..lineCount).toSet())
}
