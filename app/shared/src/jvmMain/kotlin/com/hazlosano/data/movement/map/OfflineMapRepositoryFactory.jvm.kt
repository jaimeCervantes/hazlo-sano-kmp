package com.hazlosano.data.movement.map

import com.hazlosano.domain.feature.movement.repository.OfflineMapRepository

actual fun offlineMapRepository(): OfflineMapRepository = UnavailableOfflineMap

actual fun reliefMapRepository(): OfflineMapRepository = UnavailableOfflineMap
