package com.hazlosano.buildlogic.coverage

import kotlin.test.Test
import kotlin.test.assertEquals

class KoverLinesTest {

    @Test
    fun `una linea esta cubierta si alguna de sus instrucciones se ejecuto`() {
        val xml = """
            <report name="HazloSano">
            <package name="com/hazlosano/domain/geo">
            <class name="com/hazlosano/domain/geo/GeoDistanceKt" sourcefilename="GeoDistance.kt"/>
            <sourcefile name="GeoDistance.kt">
            <line nr="12" mi="0" ci="4" mb="0" cb="0"/>
            <line nr="13" mi="3" ci="0" mb="0" cb="0"/>
            <line nr="14" mi="1" ci="2" mb="1" cb="1"/>
            <counter type="LINE" missed="1" covered="2"/>
            </sourcefile>
            </package>
            </report>
        """.trimIndent()

        assertEquals(
            mapOf(SourceKey("com/hazlosano/domain/geo", "GeoDistance.kt") to mapOf(12 to true, 13 to false, 14 to true)),
            KoverLines.fromXml(xml),
        )
    }

    @Test
    fun `si dos variantes reportan la misma linea basta con que una la cubra`() {
        val xml = """
            <package name="p"><sourcefile name="A.kt"><line nr="1" mi="2" ci="0"/></sourcefile></package>
            <package name="p"><sourcefile name="A.kt"><line nr="1" mi="0" ci="2"/></sourcefile></package>
        """.trimIndent()

        assertEquals(mapOf(SourceKey("p", "A.kt") to mapOf(1 to true)), KoverLines.fromXml(xml))
    }
}
