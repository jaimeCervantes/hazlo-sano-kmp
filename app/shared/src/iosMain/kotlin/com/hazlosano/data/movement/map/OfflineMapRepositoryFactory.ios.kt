package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.repository.OfflineRegionMaps
import com.hazlosano.domain.feature.movement.repository.RegionCatalogRepository

actual fun regionCatalogRepository(): RegionCatalogRepository = NoRegionCatalog

actual fun offlineRegionMaps(): OfflineRegionMaps = UnavailableRegionMaps
