package com.hazlosano.buildlogic.coverage

import kotlin.test.Test
import kotlin.test.assertEquals

class ChangedLinesTest {

    @Test
    fun `cada bloque del diff aporta las lineas nuevas que dice`() {
        val diff = """
            diff --git a/core/src/commonMain/kotlin/com/hazlosano/domain/GeoDistance.kt b/core/src/commonMain/kotlin/com/hazlosano/domain/GeoDistance.kt
            --- a/core/src/commonMain/kotlin/com/hazlosano/domain/GeoDistance.kt
            +++ b/core/src/commonMain/kotlin/com/hazlosano/domain/GeoDistance.kt
            @@ -10,2 +10,3 @@ fun distance()
            +a
            +b
            +c
            @@ -40 +41 @@
            +d
        """.trimIndent()

        assertEquals(
            mapOf("core/src/commonMain/kotlin/com/hazlosano/domain/GeoDistance.kt" to setOf(10, 11, 12, 41)),
            ChangedLines.fromUnifiedDiff(diff),
        )
    }

    @Test
    fun `un bloque que solo borra no aporta lineas`() {
        val diff = """
            +++ b/core/src/commonMain/kotlin/A.kt
            @@ -5,3 +4,0 @@
        """.trimIndent()

        assertEquals(emptyMap(), ChangedLines.fromUnifiedDiff(diff))
    }

    @Test
    fun `un archivo borrado no aporta lineas`() {
        val diff = """
            --- a/app/shared/src/commonMain/kotlin/com/hazlosano/Greeting.kt
            +++ /dev/null
            @@ -1,7 +0,0 @@
        """.trimIndent()

        assertEquals(emptyMap(), ChangedLines.fromUnifiedDiff(diff))
    }

    @Test
    fun `los finales de linea de Windows no se cuelan en la ruta`() {
        val diff = "+++ b/core/src/commonMain/kotlin/A.kt\r\n@@ -1 +1 @@\r\n+x\r\n"

        assertEquals(mapOf("core/src/commonMain/kotlin/A.kt" to setOf(1)), ChangedLines.fromUnifiedDiff(diff))
    }

    @Test
    fun `un archivo que git no sigue aporta todas sus lineas`() {
        assertEquals(mapOf("A.kt" to setOf(1, 2, 3)), ChangedLines.allLinesOf("A.kt", 3))
        assertEquals(emptyMap(), ChangedLines.allLinesOf("Vacio.kt", 0))
    }
}
