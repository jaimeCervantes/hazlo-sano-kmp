package com.hazlosano.data.db

import app.cash.sqldelight.db.SqlDriver

object DatabaseProvider {

    private var database: HazloSanoDatabase? = null

    val isInitialized: Boolean get() = database != null

    fun initialize(driver: SqlDriver) {
        if (database == null) {
            database = HazloSanoDatabase(driver)
        }
    }

    /** La base si este target la inicializó, o `null`: la web no tiene. */
    fun getOrNull(): HazloSanoDatabase? = database

    /**
     * Sólo para pruebas: deja el proveedor como al arrancar el proceso. Es global, y una prueba que lo
     * inicializa cambiaría lo que ven las que corren después en la misma JVM.
     */
    internal fun resetForTests() {
        database = null
    }

    fun get(): HazloSanoDatabase =
        database ?: error("DatabaseProvider not initialized. Call initialize(driver) first.")
}
