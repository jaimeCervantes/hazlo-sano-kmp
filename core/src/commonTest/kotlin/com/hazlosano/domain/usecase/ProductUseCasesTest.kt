package com.hazlosano.domain.usecase

import com.hazlosano.domain.model.HazloProduct
import com.hazlosano.domain.repository.ProductRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Los casos de uso que buscan en lo que hay guardado en el dispositivo. */
class ProductUseCasesTest {

    private val yoga = HazloProduct(id = "1", name = "Clase de yoga", category = "mente")
    private val avena = HazloProduct(id = "2", name = "Avena", category = "nutricion", price = 45.0)

    private class RecordingProducts(private val stored: List<HazloProduct>) : ProductRepository {
        var lastQuery: String? = null
        var lastCategory: String? = null

        override suspend fun searchProducts(query: String, category: String?, limit: Int, offset: Int): List<HazloProduct> {
            lastQuery = query
            lastCategory = category
            return stored.filter { it.name.contains(query, ignoreCase = true) && (category == null || it.category == category) }
        }

        override suspend fun getByCategory(category: String, limit: Int, offset: Int): List<HazloProduct> {
            lastCategory = category
            return stored.filter { it.category == category }
        }

        override suspend fun getAll(limit: Int, offset: Int): List<HazloProduct> = stored
        override suspend fun getById(id: String): HazloProduct? = stored.firstOrNull { it.id == id }
    }

    @Test
    fun `buscar sin categoria busca en todas`() = runTest {
        val products = RecordingProducts(listOf(yoga, avena))

        val found = SearchProductsUseCase(products)("ave")

        assertEquals(listOf(avena), found)
        assertEquals("ave", products.lastQuery)
        assertNull(products.lastCategory)
    }

    @Test
    fun `buscar dentro de una categoria la pasa al repositorio`() = runTest {
        val products = RecordingProducts(listOf(yoga, avena))

        val found = SearchProductsUseCase(products)("a", category = "mente")

        assertEquals(listOf(yoga), found)
        assertEquals("mente", products.lastCategory)
    }

    @Test
    fun `por categoria trae solo las de esa categoria`() = runTest {
        val products = RecordingProducts(listOf(yoga, avena))

        assertEquals(listOf(avena), GetProductsByCategoryUseCase(products)("nutricion"))
    }
}
