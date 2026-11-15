package com.hazlosano

import android.os.Looper
import org.robolectric.Shadows.shadowOf

/**
 * Espera a que [condition] se cumpla dejando correr el hilo principal de Robolectric.
 *
 * El código Android del app escribe la base en `Dispatchers.Default` y publica en el hilo principal:
 * en una prueba, el hilo principal está en pausa hasta que se le deja avanzar (`idle`), y lo de
 * `Default` corre en hilos de verdad. Esto alterna las dos cosas hasta que se ve el resultado.
 */
fun awaitOnMainLooper(timeoutMillis: Long = 5_000, condition: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMillis
    while (true) {
        shadowOf(Looper.getMainLooper()).idle()
        if (condition()) return
        check(System.currentTimeMillis() < deadline) { "No se cumplió en $timeoutMillis ms" }
        Thread.sleep(10)
    }
}
