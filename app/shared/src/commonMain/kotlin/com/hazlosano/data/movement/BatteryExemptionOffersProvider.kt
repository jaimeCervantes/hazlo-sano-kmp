package com.hazlosano.data.movement

import com.hazlosano.data.db.DatabaseProvider
import com.hazlosano.data.db.HazloSanoDatabase
import com.hazlosano.domain.feature.movement.repository.BatteryExemptionOffers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * La clave en la tabla clave/valor de ajustes. Estable: renombrarla volvería a preguntar a quien ya
 * contestó.
 */
private const val OFFERED_KEY = "battery_exemption_offered"

/** Dónde se recuerda que ya se ofreció: la base compartida, o la memoria si no está inicializada. */
internal fun batteryExemptionOffers(): BatteryExemptionOffers =
    if (DatabaseProvider.isInitialized) {
        SqlDelightBatteryExemptionOffers(DatabaseProvider.get())
    } else {
        InMemoryBatteryExemptionOffers()
    }

/** En la tabla de ajustes, que es clave/valor precisamente para sumar cosas así sin migración. */
class SqlDelightBatteryExemptionOffers(database: HazloSanoDatabase) : BatteryExemptionOffers {
    private val queries = database.appSettingQueries

    override suspend fun wasOffered(): Boolean = withContext(Dispatchers.Default) {
        queries.selectSetting(OFFERED_KEY).executeAsOneOrNull() == true.toString()
    }

    override suspend fun markOffered() {
        withContext(Dispatchers.Default) {
            queries.upsertSetting(key = OFFERED_KEY, settingValue = true.toString())
        }
    }
}

/** Recuerda mientras el app siga abierto, y nada más. */
class InMemoryBatteryExemptionOffers : BatteryExemptionOffers {
    private var offered = false

    override suspend fun wasOffered(): Boolean = offered

    override suspend fun markOffered() {
        offered = true
    }
}
