package com.hazlosano.data.movement

import com.hazlosano.data.db.inMemoryHazloSanoDatabase
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SqlDelightBatteryExemptionOffersTest {

    @Test
    fun `que ya se ofrecio sobrevive a cerrar el app`() = runTest {
        val database = inMemoryHazloSanoDatabase()
        assertFalse(SqlDelightBatteryExemptionOffers(database).wasOffered())

        SqlDelightBatteryExemptionOffers(database).markOffered()

        assertTrue(SqlDelightBatteryExemptionOffers(database).wasOffered())
    }
}
