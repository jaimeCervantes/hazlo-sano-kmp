package com.hazlosano.feature.movement.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue

/**
 * Where the movement pillar currently is. A sealed hierarchy (instead of an enum) so a destination
 * can carry what it needs — the session detail needs the session it shows.
 */
sealed interface MovementDestination {
    data object Closed : MovementDestination

    /**
     * El tracker, opcionalmente ya con una ruta cargada.
     *
     * [followRouteId] lo trae quien abre el tracker desde el detalle de una ruta: la intención de
     * seguirla es parte de a dónde se va, no un estado suelto que la pantalla tenga que recoger de
     * otro sitio y alguien tenga que acordarse de limpiar.
     */
    data class Tracker(val followRouteId: Long? = null) : MovementDestination
    data object History : MovementDestination
    data object Routes : MovementDestination
    data class SessionDetail(val sessionId: Long) : MovementDestination
    data class RouteDetail(val routeId: Long) : MovementDestination
}

/**
 * Por dónde va el pilar de Movimiento, con memoria de por dónde se llegó.
 *
 * Antes era un solo destino y cada pantalla decidía a mano a cuál volvía: el *volver* de «Mis
 * salidas» iba siempre al tracker y el de «Mis rutas» siempre al historial. Mientras la única puerta
 * al pilar fuera el tracker eso coincidía con la verdad; desde que se llega también desde la pestaña
 * del pilar, deja de coincidir — se entra desde el pilar y se sale al tracker, que es un sitio en el
 * que no se había estado.
 *
 * Con una pila, «volver» significa lo mismo desde cualquier camino y ninguna pantalla tiene que
 * saber quién la abrió. Vive fuera de los Composables para poder probarla sin levantar una pantalla.
 */
class MovementNavState {

    private val backStack = mutableStateListOf<MovementDestination>()

    val destination: MovementDestination
        get() = backStack.lastOrNull() ?: MovementDestination.Closed

    /**
     * El ultimo sitio donde se estuvo, que sobrevive a cerrar el pilar.
     *
     * Hace falta porque el pilar tarda en irse de la pantalla: mientras la transicion corre, la
     * pantalla que sale sigue compuesta, y `destination` ya dice `Closed`. Sin esto se veria un
     * panel en blanco deslizandose en lugar de la pantalla de la que se viene.
     *
     * Es informacion de navegacion —donde estabamos— y no un apaño de la animacion: la pregunta
     * «de donde vengo» la tiene que contestar quien lleva la cuenta de por donde se ha ido.
     *
     * **Es estado de Compose, y tiene que serlo.** Fue un `var` corriente durante meses y funcionaba
     * de carambola: la pantalla leía además `depth`, que sale de `backStack` y sí es observable, así
     * que cualquier navegación la recomponía y de paso se releía esto. El día que esa lectura
     * desapareció, tocar una ruta dejó de abrir nada — la pila cambiaba y nadie se enteraba. Lo que
     * la interfaz lee para decidir qué pintar se observa; si no, funciona hasta que deja de hacerlo
     * por un cambio en otro archivo.
     */
    var lastPlace: MovementDestination by mutableStateOf(MovementDestination.Tracker())
        private set

    /**
     * El último de **los tres sitios** en el que se estuvo, que sobrevive a abrir un detalle.
     *
     * [lastPlace] no sirve para esto: al abrir el detalle de una ruta pasa a ser ese detalle, y la
     * mitad del pilar que se está yendo —los tres sitios, con su cromo— se quedaría pintando nada
     * mientras se desliza. Es el mismo problema que [lastPlace] resuelve un nivel más afuera, una
     * vez que los sitios y los detalles se animan por separado.
     */
    var lastVisitedPlace: MovementDestination by mutableStateOf(MovementDestination.Tracker())
        private set

    val isOpen: Boolean
        get() = backStack.isNotEmpty()

    /**
     * Cuantas pantallas se llevan abiertas dentro del pilar.
     *
     * Lo pregunta la transicion para saber si se esta yendo mas adentro o volviendo. Es la misma
     * pila que recorre el gesto de atras, asi que el movimiento no puede contradecir a la
     * navegacion: si la pila crece, se entra; si mengua, se sale.
     */
    val depth: Int
        get() = backStack.size

    fun openTracker() {
        push(MovementDestination.Tracker())
    }

    /**
     * Empieza una salida siguiendo una ruta, desde donde se estaba mirando.
     *
     * Es un destino distinto de [openTracker] a propósito: abrir el tracker a secas y abrirlo con la
     * ruta de la que se viene no son el mismo sitio, así que la pila no los confunde ni corta uno
     * creyendo que llega al otro.
     */
    fun openTrackerFollowing(routeId: Long) {
        push(MovementDestination.Tracker(followRouteId = routeId))
    }

    fun openHistory() {
        push(MovementDestination.History)
    }

    fun openRoutes() {
        push(MovementDestination.Routes)
    }

    fun openSessionDetail(sessionId: Long) {
        push(MovementDestination.SessionDetail(sessionId))
    }

    fun openRouteDetail(routeId: Long) {
        push(MovementDestination.RouteDetail(routeId))
    }

    /** Vuelve a donde se estaba. Desde la primera pantalla, sale del pilar. */
    fun back() {
        backStack.removeLastOrNull()
        // Al salir del pilar no se toca: `lastPlace` tiene que seguir siendo la pantalla de la que
        // se viene mientras esta se va de la pantalla.
        backStack.lastOrNull()?.let { remember(it) }
    }

    /**
     * Deja constancia de dónde estamos, para que las dos animaciones sepan de dónde se viene.
     *
     * Son dos memorias y no una porque son dos niveles: [lastPlace] es la pantalla anterior sea cual
     * sea, y [lastVisitedPlace] sólo cambia al pisar uno de los tres sitios.
     */
    private fun remember(destination: MovementDestination) {
        lastPlace = destination
        if (movementPlaceOf(destination) != null) lastVisitedPlace = destination
    }

    /** Sale del pilar de una vez, sin recorrer la pila hacia atrás. */
    fun close() {
        backStack.clear()
    }

    /**
     * Volver a un sitio donde ya se estuvo no apila una segunda copia: corta la pila hasta él.
     *
     * Sin esto, ir y venir entre «Mis rutas» y el detalle de una ruta dejaría la pila creciendo, y
     * salir del pilar costaría un *volver* por cada visita.
     */
    private fun push(destination: MovementDestination) {
        remember(destination)
        val existing = backStack.indexOf(destination)
        if (existing >= 0) {
            while (backStack.size > existing + 1) backStack.removeLast()
            return
        }
        backStack.add(destination)
    }

    /**
     * Si la grabación en curso ya se enseñó, para no volver a abrir el tracker cada vez que se cierra.
     * Se olvida cuando la grabación termina, para que la siguiente se enseñe otra vez.
     */
    private var liveRecordingShown = false

    /**
     * Lleva al tracker la primera vez que se ve una grabación viva con el pilar cerrado.
     *
     * Es lo que pasa al volver al app después de que Android la matara a mitad de una salida: la
     * salida se retoma sola, y quien vuelve espera encontrarla, no el Inicio. **Una vez por
     * grabación**: quien cierra el tracker a propósito con la salida en marcha quiere estar en otro
     * sitio, y reabrírselo sería pelear con él.
     */
    fun onRecordingChanged(isRecording: Boolean) {
        if (!isRecording) {
            liveRecordingShown = false
            return
        }
        if (liveRecordingShown) return
        liveRecordingShown = true
        if (!isOpen) openTracker()
    }

    companion object {
        /**
         * Guarda la pila para que sobreviva a que Android recree la pantalla —girar el teléfono con
         * la cámara, cambiar el tema— o la reconstruya tras matar el proceso. Sin esto, volver al app
         * cerraba el pilar aunque la grabación siguiera viva.
         */
        val Saver: Saver<MovementNavState, Any> = listSaver(
            save = { nav -> listOf(nav.liveRecordingShown.toString()) + nav.backStack.map(MovementDestinationCodec::encode) },
            restore = { saved ->
                MovementNavState().apply {
                    liveRecordingShown = saved.first().toBoolean()
                    saved.drop(1).mapNotNull(MovementDestinationCodec::decode).forEach(::push)
                }
            },
        )
    }
}

/**
 * Cada destino como texto, para guardarlo donde Android guarda el estado de la pantalla. Lo que no
 * se entiende al volver —una versión anterior del app que guardó otra cosa— se descarta en vez de
 * fallar.
 */
internal object MovementDestinationCodec {
    private const val SEPARATOR = ':'

    fun encode(destination: MovementDestination): String = when (destination) {
        MovementDestination.Closed -> "closed"
        is MovementDestination.Tracker -> "tracker$SEPARATOR${destination.followRouteId ?: ""}"
        MovementDestination.History -> "history"
        MovementDestination.Routes -> "routes"
        is MovementDestination.SessionDetail -> "session$SEPARATOR${destination.sessionId}"
        is MovementDestination.RouteDetail -> "route$SEPARATOR${destination.routeId}"
    }

    fun decode(encoded: String): MovementDestination? {
        val kind = encoded.substringBefore(SEPARATOR)
        val argument = encoded.substringAfter(SEPARATOR, missingDelimiterValue = "")
        return when (kind) {
            "tracker" -> MovementDestination.Tracker(followRouteId = argument.toLongOrNull())
            "history" -> MovementDestination.History
            "routes" -> MovementDestination.Routes
            "session" -> argument.toLongOrNull()?.let(MovementDestination::SessionDetail)
            "route" -> argument.toLongOrNull()?.let(MovementDestination::RouteDetail)
            else -> null
        }
    }
}
