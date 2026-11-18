package com.hazlosano.core.network

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET
import android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED
import android.os.Looper
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.LocalContext
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * `features/mapa_sin_senal.feature`, slice 2: el mapa escucha la red mientras está en pantalla, y
 * deja de escucharla al salir.
 *
 * Se compone sin pantalla: una composición con un [AbstractApplier] que no dibuja nada basta para que
 * corran los efectos, que es lo único que este composable hace.
 */
@RunWith(RobolectricTestRunner::class)
class InternetBackEffectTest {

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val recomposer = Recomposer(Dispatchers.Unconfined)
    private val composition = Composition(NothingToDraw, recomposer)

    @After
    fun tearDown() {
        recomposer.cancel()
    }

    private fun internetComesBack() {
        val validated = ShadowNetworkCapabilities.newInstance().also {
            shadowOf(it).addCapability(NET_CAPABILITY_INTERNET)
            shadowOf(it).addCapability(NET_CAPABILITY_VALIDATED)
        }
        shadowOf(connectivity).networkCallbacks.forEach {
            it.onCapabilitiesChanged(ShadowNetwork.newInstance(100), validated)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `en pantalla avisa cuando vuelve internet y al salir deja de escuchar`() {
        var announced = 0
        composition.setContent {
            CompositionLocalProvider(LocalContext provides app) {
                InternetBackEffect(onInternet = { announced++ })
            }
        }

        internetComesBack()
        assertEquals(1, announced)

        composition.dispose()
        assertTrue(shadowOf(connectivity).networkCallbacks.isEmpty(), "siguió escuchando la red al salir")
    }

    private object NothingToDraw : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
