package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.model.GeoBounds
import com.hazlosano.domain.feature.movement.model.RemoteMapFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** `features/mapa_sin_senal.feature`, slice 4: el índice de regiones publicado. */
class RegionCatalogTest {

    private fun region(
        id: String = "tezonapa-cosolapa",
        url: String = "https://example.test/region.pmtiles",
        bytes: Long = 14_296_342,
        bounds: String = "[-97.159, 18.151, -96.211, 19.049]",
        relief: String = """, "relief": { "url": "https://example.test/relieve.pmtiles", "bytes": 21797239 },
            "contours": { "url": "https://example.test/curvas.pmtiles", "bytes": 3111608 }""",
    ): String = """{ "id": "$id", "name": "Tezonapa y Cosolapa", "bounds": $bounds,
        "streets": { "url": "$url", "bytes": $bytes } $relief }"""

    private fun catalog(vararg regions: String): String = """{ "version": 1, "regions": [ ${regions.joinToString(",")} ] }"""

    @Test
    fun `lee cada region con su caja sus calles y su relieve`() {
        val region = parseRegionCatalog(catalog(region())).single()

        assertEquals("tezonapa-cosolapa", region.id)
        assertEquals("Tezonapa y Cosolapa", region.name)
        assertEquals(GeoBounds(minLatitude = 18.151, minLongitude = -97.159, maxLatitude = 19.049, maxLongitude = -96.211), region.bounds)
        assertEquals(listOf(RemoteMapFile("region.pmtiles", "https://example.test/region.pmtiles", 14_296_342)), region.streets.files)
        assertEquals(listOf("relieve.pmtiles", "curvas.pmtiles"), region.relief?.files?.map { it.name })
        assertEquals(24_908_847, region.relief?.bytes)
    }

    @Test
    fun `sin relieve publicado la region no lo ofrece`() {
        assertNull(parseRegionCatalog(catalog(region(relief = ""))).single().relief)
    }

    // Las sombras sin curvas, o al revés, no son el relieve: va completo o no va.
    @Test
    fun `un relieve sin curvas no cuenta`() {
        val onlyHeight = """, "relief": { "url": "https://example.test/relieve.pmtiles", "bytes": 21797239 }"""

        assertNull(parseRegionCatalog(catalog(region(relief = onlyHeight))).single().relief)
    }

    @Test
    fun `una region que no cuadra se salta y las demas se quedan`() {
        val cases = listOf(
            "un id que sale de la carpeta" to region(id = "../datos"),
            "un id con mayúsculas" to region(id = "Tezonapa"),
            "un enlace sin https" to region(url = "http://example.test/region.pmtiles"),
            "un tamaño en cero" to region(bytes = 0),
            "una caja al revés" to region(bounds = "[-96.211, 18.151, -97.159, 19.049]"),
            "una caja incompleta" to region(bounds = "[-97.159, 18.151]"),
        )

        for ((reason, bad) in cases) {
            val regions = parseRegionCatalog(catalog(bad, region(id = "orizaba-perote-xalapa")))
            assertEquals(listOf("orizaba-perote-xalapa"), regions.map { it.id }, reason)
        }
    }

    // Una versión futura del índice puede traer más campos: los que no conoce los ignora.
    @Test
    fun `los campos que no conoce no estorban`() {
        val future = """{ "version": 2, "updated": "2027-01-01", "regions": [ ${region()} ] }"""

        assertEquals(1, parseRegionCatalog(future).size)
    }

    @Test
    fun `un indice que no se puede leer lanza`() {
        assertFailsWith<Exception> { parseRegionCatalog("<html>no encontrado</html>") }
    }
}
