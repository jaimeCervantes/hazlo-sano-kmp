package com.hazlosano.feature.movement.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hazlosano.domain.settings.MapStylePreference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** De dónde sale el fondo del mapa. */
enum class MapStyle {
    /** El de la región con el relieve encima: sombras del terreno y curvas de nivel, del teléfono. */
    RELIEF,

    /** El mapa de la región, guardado en el teléfono: calles y veredas sin necesitar red. */
    REGION,

    /** El estilo con calles, que se descarga de internet (o sale de la copia que guarda MapLibre). */
    ONLINE,

    /** Un fondo liso que viene dentro del app: no necesita red. */
    FALLBACK,
}

/**
 * Qué estilo muestra el mapa, y cuándo pasar al de respaldo.
 *
 * **Sin estilo no se dibuja nada**: las capas del recorrido, la ruta y el punto propio se montan sobre
 * el estilo cuando termina de cargar. Sin señal y sin copia del estilo de internet, la pantalla quedaba
 * en blanco aunque la grabación siguiera bien. Por eso, si el estilo de internet falla **antes** de
 * haber cargado, se pide el de respaldo, y las mismas capas se montan encima.
 *
 * Una falla que llega **después** de cargar no cambia nada: es la copia de la caché que ya se ve y,
 * detrás, una revalidación que no tuvo red.
 *
 * **Al volver internet** con el respaldo en pantalla, se reintenta el de internet ([onInternetBack]).
 * Pedir un estilo quita el anterior, así que si el reintento falla se vuelve a pedir el respaldo: el
 * mapa nunca se queda sin estilo. El aviso sigue hasta que el de internet carga de verdad.
 *
 * **Con el mapa de la región guardado, se pide primero ése**, haya señal o no. En el cerro la red
 * puede decir que hay internet y no traer nada, y con la copia del estilo de internet en la caché el
 * mapa cargaría sin calles; el archivo de la región no depende de eso. Si no carga, se sigue como sin
 * él: el de internet y luego el respaldo.
 *
 * **Con el relieve también guardado y elegido, se pide el de relieve** ([firstMapStyle]). Si no carga,
 * quedan las calles: se pide el de la región, y de ahí sigue igual.
 *
 * **Cada estilo pedido tiene [LOAD_TIMEOUT] para cargar**, y si no, cuenta como falla. Sin red,
 * MapLibre no avisa que falló: guarda la petición hasta que vuelva la red, y el mapa se quedaba sin
 * estilo y sin aviso. El plazo cubre también la red que dice tener internet y no trae nada. El estilo
 * de la región, que se lee del teléfono, carga en menos de un segundo; el de internet, con señal, en
 * dos.
 *
 * La plataforma que dibuja el mapa llama a [start] con la forma de cargar un estilo y de esperar un
 * plazo, y avisa con [onStyleLoaded], [onLoadFailed] y [onInternetBack]. Las demás no la usan y el
 * estado se queda cargando, sin aviso.
 */
@Stable
class MapBackgroundState {

    /** El estilo que el mapa ya muestra, o `null` mientras carga el primero. */
    var shown: MapStyle? by mutableStateOf(null)
        private set

    val showsOfflineNotice: Boolean get() = shown == MapStyle.FALLBACK

    private var requested: MapStyle? = null
    private var load: (MapStyle) -> Unit = {}
    private var scheduleTimeout: (after: Duration, onTimeout: () -> Unit) -> Unit = { _, _ -> }

    /** Cuántos estilos se han pedido: el plazo de uno que ya se reemplazó no debe cortar al siguiente. */
    private var requests = 0

    /**
     * @param first el estilo que se pide primero; ver [firstMapStyle].
     * @param scheduleTimeout corre `onTimeout` pasado `after`, en el hilo del mapa, mientras el mapa
     *   siga en pantalla.
     */
    fun start(
        first: MapStyle = MapStyle.ONLINE,
        scheduleTimeout: (after: Duration, onTimeout: () -> Unit) -> Unit = { _, _ -> },
        load: (MapStyle) -> Unit,
    ) {
        this.load = load
        this.scheduleTimeout = scheduleTimeout
        shown = null
        request(first)
    }

    fun onStyleLoaded() {
        shown = requested
    }

    /** MapLibre no pudo cargar el estilo, o no cargó a tiempo. */
    fun onLoadFailed() {
        val next = when (requested) {
            MapStyle.RELIEF -> MapStyle.REGION
            MapStyle.REGION -> MapStyle.ONLINE
            MapStyle.ONLINE -> MapStyle.FALLBACK
            MapStyle.FALLBACK, null -> return
        }
        if (shown == requested) return
        request(next)
    }

    /** Android dice que hay salida a internet comprobada. */
    fun onInternetBack() {
        if (shown != MapStyle.FALLBACK || requested != MapStyle.FALLBACK) return
        request(MapStyle.ONLINE)
    }

    private fun request(style: MapStyle) {
        requested = style
        val request = ++requests
        load(style)
        scheduleTimeout(LOAD_TIMEOUT) { if (request == requests) onLoadFailed() }
    }

    companion object {
        val LOAD_TIMEOUT: Duration = 10.seconds
    }
}

@Composable
fun rememberMapBackgroundState(): MapBackgroundState = remember { MapBackgroundState() }

/**
 * El estilo que el mapa pide primero, según lo guardado en el teléfono y lo elegido en ajustes.
 *
 * El relieve se dibuja sobre el mapa de la región: sin él, elegirlo no cambia nada.
 */
fun firstMapStyle(regionReady: Boolean, reliefReady: Boolean, preference: MapStylePreference): MapStyle = when {
    regionReady && reliefReady && preference == MapStylePreference.RELIEF -> MapStyle.RELIEF
    regionReady -> MapStyle.REGION
    else -> MapStyle.ONLINE
}

/**
 * La forma de esperar un plazo de [MapBackgroundState.start] sobre un alcance de corrutinas: corre
 * [onTimeout] pasado [after], salvo que el alcance se cancele antes. Con el alcance de la pantalla del
 * mapa, un plazo que se vence cuando el mapa ya se fue no lo toca.
 */
fun CoroutineScope.scheduleTimeout(after: Duration, onTimeout: () -> Unit) {
    launch {
        delay(after)
        onTimeout()
    }
}
