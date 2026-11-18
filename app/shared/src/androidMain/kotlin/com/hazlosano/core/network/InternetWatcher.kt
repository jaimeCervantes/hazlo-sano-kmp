package com.hazlosano.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET
import android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext

/**
 * Avisa, en el hilo principal, cada vez que la red del teléfono pasa a tener salida a internet
 * **comprobada**.
 *
 * Comprobada (`VALIDATED`) es lo que Android dice después de probar que la red llega de verdad a
 * internet. Una antena sin datos o un Wi-Fi con portal de acceso están conectados pero no comprobados,
 * y no cuentan. Cada red avisa una vez por cada vez que vuelve: si pierde la salida y la recupera,
 * avisa otra vez.
 *
 * Android entrega estos cambios en un hilo suyo; se pasan al principal porque quien escucha suele
 * tocar la pantalla o el mapa.
 */
class InternetWatcher(
    private val connectivity: ConnectivityManager,
    private val onInternet: () -> Unit,
) {
    private val mainThread = Handler(Looper.getMainLooper())
    private val withInternet = mutableSetOf<Network>()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            val reachesInternet = capabilities.hasCapability(NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NET_CAPABILITY_VALIDATED)
            when {
                !reachesInternet -> withInternet.remove(network)
                withInternet.add(network) -> mainThread.post(onInternet)
            }
        }

        override fun onLost(network: Network) {
            withInternet.remove(network)
        }
    }

    fun start() {
        connectivity.registerDefaultNetworkCallback(callback)
    }

    fun stop() {
        connectivity.unregisterNetworkCallback(callback)
    }
}

/** Mientras esté en pantalla, llama a [onInternet] cada vez que vuelve internet. Ver [InternetWatcher]. */
@Composable
fun InternetBackEffect(onInternet: () -> Unit) {
    val context: Context = LocalContext.current
    val currentOnInternet by rememberUpdatedState(onInternet)
    DisposableEffect(context) {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val watcher = InternetWatcher(connectivity) { currentOnInternet() }
        watcher.start()
        onDispose { watcher.stop() }
    }
}
