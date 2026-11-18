package com.hazlosano.core.network

import android.app.Application
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET
import android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** `features/mapa_sin_senal.feature`, slice 2: cuándo dice Android que volvió internet. */
@RunWith(RobolectricTestRunner::class)
class InternetWatcherTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val wlan0: Network = ShadowNetwork.newInstance(100)
    private var announced = 0
    private val watcher = InternetWatcher(connectivity) { announced++ }.apply { start() }

    private fun report(vararg capabilities: Int) {
        val reported = ShadowNetworkCapabilities.newInstance().also { caps ->
            capabilities.forEach { shadowOf(caps).addCapability(it) }
        }
        callbacks().forEach { it.onCapabilitiesChanged(wlan0, reported) }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun lose() {
        callbacks().forEach { it.onLost(wlan0) }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun callbacks(): Set<ConnectivityManager.NetworkCallback> = shadowOf(connectivity).networkCallbacks

    @Test
    fun `con salida a internet comprobada avisa`() {
        report(NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED)

        assertEquals(1, announced)
    }

    @Test
    fun `conectado sin salida comprobada no avisa`() {
        report(NET_CAPABILITY_INTERNET)

        assertEquals(0, announced)
    }

    @Test
    fun `la misma red comprobada dos veces seguidas avisa una sola vez`() {
        report(NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED)
        report(NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED)

        assertEquals(1, announced)
    }

    @Test
    fun `si la pierde y la recupera avisa otra vez`() {
        report(NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED)
        lose()
        report(NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED)

        assertEquals(2, announced)
    }

    // Una red que sigue conectada pero deja de llegar a internet (la antena se queda sin datos).
    @Test
    fun `si deja de estar comprobada y vuelve a estarlo avisa otra vez`() {
        report(NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED)
        report(NET_CAPABILITY_INTERNET)
        report(NET_CAPABILITY_INTERNET, NET_CAPABILITY_VALIDATED)

        assertEquals(2, announced)
    }

    @Test
    fun `al parar deja de escuchar`() {
        watcher.stop()

        assertTrue(callbacks().isEmpty())
    }
}
