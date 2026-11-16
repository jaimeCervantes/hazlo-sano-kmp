package com.hazlosano.domain.feature.movement.usecase

import com.hazlosano.domain.feature.movement.model.Route
import com.hazlosano.domain.feature.movement.model.RouteProblem
import com.hazlosano.domain.feature.movement.model.WayPoint
import com.hazlosano.domain.feature.movement.parser.GpxFormat
import com.hazlosano.domain.feature.movement.repository.RouteRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ExportRouteAsGpxUseCaseTest {

    private val twoPoints = listOf(
        WayPoint(latitude = 19.4326, longitude = -99.1332, altitude = 2240.0),
        WayPoint(latitude = 19.4426, longitude = -99.1332, altitude = 2260.0),
    )

    private suspend fun export(route: Route?): ExportRouteAsGpxUseCase.Result =
        ExportRouteAsGpxUseCase(SingleRoute(route))(routeId = 7)

    @Test
    fun `una ruta guardada sale como GPX con su nombre como archivo`() = runTest {
        val route = Route(id = 7, name = "Subida al cerro", distance = 1100.0, elevationGain = 20.0, points = twoPoints)

        val result = assertIs<ExportRouteAsGpxUseCase.Result.Success>(export(route))

        assertEquals("Subida-al-cerro.gpx", result.fileName)
        assertEquals(GpxFormat.write(route), result.gpx)
        assertTrue(result.gpx.contains("19.4426"))
    }

    @Test
    fun `los acentos se quedan y lo que un sistema de archivos rechaza se vuelve guion`() = runTest {
        val route = Route(id = 7, name = "  Ñandú: ida/vuelta?  ", distance = 0.0, elevationGain = null, points = twoPoints)

        val result = assertIs<ExportRouteAsGpxUseCase.Result.Success>(export(route))

        assertEquals("Ñandú--ida-vuelta.gpx", result.fileName)
    }

    @Test
    fun `un nombre sin nada aprovechable se llama ruta`() = runTest {
        val route = Route(id = 7, name = "???", distance = 0.0, elevationGain = null, points = twoPoints)

        assertEquals("ruta.gpx", assertIs<ExportRouteAsGpxUseCase.Result.Success>(export(route)).fileName)
    }

    @Test
    fun `un nombre larguisimo se corta a 60 caracteres`() = runTest {
        val route = Route(id = 7, name = "a".repeat(100), distance = 0.0, elevationGain = null, points = twoPoints)

        assertEquals("a".repeat(60) + ".gpx", assertIs<ExportRouteAsGpxUseCase.Result.Success>(export(route)).fileName)
    }

    @Test
    fun `una ruta que ya no existe no se exporta`() = runTest {
        assertEquals(ExportRouteAsGpxUseCase.Result.Failed(RouteProblem.ROUTE_NOT_FOUND), export(null))
    }

    @Test
    fun `una ruta sin puntos no se exporta`() = runTest {
        val empty = Route(id = 7, name = "Vacía", distance = 0.0, elevationGain = null, points = emptyList())

        assertEquals(ExportRouteAsGpxUseCase.Result.Failed(RouteProblem.ROUTE_HAS_NO_POINTS), export(empty))
    }

    private class SingleRoute(private val route: Route?) : RouteRepository {
        override fun getAllRoutes(): Flow<List<Route>> = flowOf(listOfNotNull(route))
        override fun getRouteWithPoints(routeId: Long): Flow<Route?> = flowOf(route?.takeIf { it.id == routeId })
        override suspend fun getRouteByName(name: String): Route? = null
        override suspend fun getRouteByFingerprint(fingerprint: String): Route? = null
        override suspend fun saveRoute(route: Route): Long = error("no se usa")
        override suspend fun renameRoute(routeId: Long, name: String) = error("no se usa")
        override suspend fun deleteRoute(routeId: Long) = error("no se usa")
    }
}
