package com.hazlosano.domain.usecase

import com.hazlosano.domain.model.CatalogPage
import com.hazlosano.domain.model.HazloProduct
import com.hazlosano.domain.model.PillarType
import com.hazlosano.domain.model.VisitorLocation
import com.hazlosano.domain.repository.CatalogRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class SearchCatalogUseCaseTest {

    private class RecordingCatalog(private val answer: CatalogPage) : CatalogRepository {
        var query: String? = null
        var pillar: PillarType? = null
        var page: Int? = null
        var pageSize: Int? = null
        var location: VisitorLocation? = null

        override suspend fun getCatalog(pillar: PillarType?, page: Int, pageSize: Int, location: VisitorLocation?): CatalogPage =
            error("buscar no debe pedir el catálogo")

        override suspend fun searchCatalog(
            query: String,
            pillar: PillarType?,
            page: Int,
            pageSize: Int,
            location: VisitorLocation?,
        ): CatalogPage {
            this.query = query
            this.pillar = pillar
            this.page = page
            this.pageSize = pageSize
            this.location = location
            return answer
        }
    }

    @Test
    fun `sin mas que el texto busca en todos los pilares desde la primera pagina`() = runTest {
        val answer = CatalogPage.Fresh(listOf(HazloProduct(id = "1", name = "Yoga")), hasMore = true)
        val catalog = RecordingCatalog(answer)

        val page = SearchCatalogUseCase(catalog)("yoga")

        assertSame(answer, page)
        assertEquals("yoga", catalog.query)
        assertNull(catalog.pillar)
        assertEquals(1, catalog.page)
        assertEquals(CatalogRepository.DEFAULT_PAGE_SIZE, catalog.pageSize)
        assertNull(catalog.location)
    }

    @Test
    fun `el pilar la pagina y la ubicacion llegan tal cual al repositorio`() = runTest {
        val catalog = RecordingCatalog(CatalogPage.Unavailable)
        val here = VisitorLocation(latitude = 19.43, longitude = -99.13)

        val page = SearchCatalogUseCase(catalog)("caminata", PillarType.MOVEMENT, here, page = 3, pageSize = 5)

        assertEquals(CatalogPage.Unavailable, page)
        assertEquals(PillarType.MOVEMENT, catalog.pillar)
        assertEquals(3, catalog.page)
        assertEquals(5, catalog.pageSize)
        assertEquals(here, catalog.location)
    }
}
