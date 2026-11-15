package com.hazlosano.data.movement

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.hazlosano.data.currentEpochMilliseconds
import com.hazlosano.data.db.DatabaseProvider
import com.hazlosano.data.db.createSqlDriver
import com.hazlosano.domain.feature.movement.usecase.InterruptedRecordingResolution
import kotlinx.coroutines.sync.withLock
import com.hazlosano.domain.feature.movement.model.RecordingState
import com.hazlosano.domain.feature.movement.model.goneNowhereMinutes
import com.hazlosano.domain.feature.movement.usecase.SaveSessionUseCase
import com.hazlosano.domain.time.TimeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Keeps a movement session recording while the app is in the background or the screen is off.
 *
 * The service is a thin platform adapter: the recording rules live in [SessionRecording], and what it
 * records is published through [MovementRecordingStore] for the tracker screen to observe.
 */
class MovementRecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var recording: SessionRecording

    override fun onCreate() {
        super.onCreate()
        // Relanzado por Android tras morir el proceso, el servicio arranca sin MainActivity, que es
        // quien inicializa esto. Las dos llamadas no hacen nada si ya estaba inicializado.
        MovementServiceLocator.initialize(this)
        DatabaseProvider.initialize(createSqlDriver(this))
        createNotificationChannel()
        recording = SessionRecording(
            scope = scope,
            locationRepository = createLocationRepository(),
            saveSession = SaveSessionUseCase(
                movementSessionRepository(),
                TimeProvider { currentEpochMilliseconds() },
            ),
            timeProvider = TimeProvider { currentEpochMilliseconds() },
            checkpoint = recordingCheckpoint(),
        )

        scope.launch {
            recording.state.collect { state ->
                MovementRecordingStore.publish(state)
                if (state.isRecording) updateNotification(state)
            }
        }
        scope.launch {
            recording.lastSavedSession.collect(MovementRecordingStore::publishSavedSession)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(
                captureTrace = intent.getBooleanExtra(EXTRA_CAPTURE_TRACE, false),
                // -1 y no 0: `0` es un id de fila válido, así que no puede significar "ninguna".
                routeId = intent.getLongExtra(EXTRA_ROUTE_ID, NO_ROUTE).takeIf { it != NO_ROUTE },
            )
            ACTION_STOP -> stop()
            // Lo pide el app al abrirse: llegó con startForegroundService, así que tiene que pasar a
            // primer plano ya, antes de mirar si hay algo que retomar.
            ACTION_RESUME -> if (enterForeground()) resumeInterrupted() else stopSelf()
            // Sin acción: Android relanzó el servicio tras matar el proceso que grababa.
            else -> resumeInterrupted()
        }
        // Sticky para que Android lo relance si mata el proceso: lo grabado está escrito, y un
        // servicio relanzado puede seguir la misma salida. Si no hay nada que seguir, se apaga.
        return START_STICKY
    }

    private fun start(captureTrace: Boolean, routeId: Long?) {
        startForeground(NOTIFICATION_ID, buildNotification(RecordingState()))
        recording.start(captureTrace, routeId)
    }

    /**
     * Sigue la salida que el proceso dejó a medias si es reciente; si no, la guarda en el historial y
     * se apaga. Con el mismo candado que el app, que puede estar decidiendo lo mismo a la vez.
     */
    private fun resumeInterrupted() {
        scope.launch {
            MovementRecordingStore.interruptedRecordingClaim.withLock {
                if (recording.state.value.isRecording) return@launch
                when (val resolution = resolveInterruptedRecordingUseCase()()) {
                    is InterruptedRecordingResolution.Resume -> {
                        // Relanzado desde segundo plano, Android 12+ puede prohibirle pasar a primer
                        // plano con ubicación. Entonces se apaga y deja lo escrito: el app lo retoma
                        // en cuanto se abra, que es cuando sí se puede.
                        if (!enterForeground()) {
                            stopSelf()
                            return@launch
                        }
                        recording.resume(resolution.recording)
                        // Publicado aquí y no sólo por el colector: el candado se suelta al salir, y
                        // el app tiene que ver ya que hay una grabación viva.
                        MovementRecordingStore.publish(recording.state.value)
                    }
                    is InterruptedRecordingResolution.Recovered -> {
                        MovementRecordingStore.publishRecoveredSession(resolution.session)
                        shutDown()
                    }
                    InterruptedRecordingResolution.NothingPending -> shutDown()
                }
            }
        }
    }

    /** Si puede ser un servicio en primer plano; repetirlo con la notificación ya puesta no cuesta. */
    private fun enterForeground(): Boolean =
        try {
            startForeground(NOTIFICATION_ID, buildNotification(RecordingState()))
            true
        } catch (_: Exception) {
            false
        }

    private fun stop() {
        val saving = recording.stop()
        // Shut down only once the session is on disk: tearing the service down first would cancel
        // the write that the whole recording was for.
        scope.launch {
            saving?.join()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    /** Never tears down a live recording: only shuts down a service that has nothing to record. */
    private fun shutDown() {
        if (recording.state.value.isRecording) return
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateNotification(state: RecordingState) {
        getSystemService(NotificationManager::class.java)
            ?.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun buildNotification(state: RecordingState): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Grabando tu movimiento")
            .setContentText(state.summary())
            .setSmallIcon(com.hazlosano.shared.R.drawable.ic_stat_hazlo_sano)
            .setColor(NOTIFICATION_ACCENT)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Grabación de movimiento",
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "movement_recording"
        private const val NOTIFICATION_ID = 2001

        /** El verde de marca (`BrandGreen600`), con el que Android tiñe el icono y el nombre. */
        private const val NOTIFICATION_ACCENT = 0xFF538F39.toInt()
        private const val ACTION_START = "com.hazlosano.movement.START_RECORDING"
        private const val ACTION_STOP = "com.hazlosano.movement.STOP_RECORDING"
        private const val ACTION_RESUME = "com.hazlosano.movement.RESUME_RECORDING"
        private const val EXTRA_CAPTURE_TRACE = "com.hazlosano.movement.CAPTURE_TRACE"
        private const val EXTRA_ROUTE_ID = "com.hazlosano.movement.ROUTE_ID"

        /** Lo que quiere decir "sin ruta" al cruzar el Intent. Ver `onStartCommand`. */
        private const val NO_ROUTE = -1L

        fun start(context: Context, captureTrace: Boolean, routeId: Long?) {
            context.startForegroundService(
                intent(context, ACTION_START)
                    .putExtra(EXTRA_CAPTURE_TRACE, captureTrace)
                    .putExtra(EXTRA_ROUTE_ID, routeId ?: NO_ROUTE),
            )
        }

        fun stop(context: Context) {
            context.startService(intent(context, ACTION_STOP))
        }

        /** Sigue la salida que el proceso dejó a medias. Se pide con el app en primer plano. */
        fun resume(context: Context) {
            context.startForegroundService(intent(context, ACTION_RESUME))
        }

        private fun intent(context: Context, action: String): Intent =
            Intent(context, MovementRecordingService::class.java).setAction(action)
    }
}

/**
 * What the persistent notification says. This is the one place a forgotten recording is still
 * visible — the phone is in a pocket and the app is not on screen — so a recording that has gone
 * nowhere for a while says so here rather than only in the tracker.
 *
 * The text is hardcoded like the rest of this file, which predates the rule that user-visible copy
 * comes from the resource catalogue; the service is not a Composable and cannot read it the same
 * way. It is on the i18n debt with the rest of the screen.
 */
private fun RecordingState.summary(): String {
    val minutes = elapsedSeconds / 60
    val seconds = elapsedSeconds % 60
    val distance = if (distanceMeters < 1_000) {
        "${distanceMeters.roundToInt()} m"
    } else {
        "${(distanceMeters / 100).roundToInt() / 10.0} km"
    }
    val progress = "$distance · $minutes:${seconds.toString().padStart(2, '0')}"
    return goneNowhereMinutes()
        ?.let { "$progress · $it min sin moverte" }
        ?: progress
}
