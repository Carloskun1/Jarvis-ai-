package com.dcm.jarvis.system.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dcm.jarvis.JarvisApplication
import com.dcm.jarvis.system.MicPermission
import com.dcm.jarvis.system.wake.WakeEngineState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano que mantiene la escucha por palabra clave.
 *
 * Solo escucha el micrófono mientras el usuario ha activado la función; el
 * audio se procesa en el dispositivo con el motor local. La notificación
 * persistente muestra el estado real del motor y permite detenerlo, y el
 * servicio no se anuncia como «escuchando» si falta la clave o el permiso.
 */
class JarvisForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.dcm.jarvis.action.START"
        const val ACTION_STOP = "com.dcm.jarvis.action.STOP"
        private const val WAKE_LOCK_TAG = "DCM:JarvisWakeWord"
        private const val SERVICE_WATCHDOG_INTERVAL_MS = 60_000L

        /** Para que el diagnóstico sepa si el servicio está vivo de verdad. */
        @Volatile
        var running: Boolean = false
            private set
    }

    private val container get() = (application as JarvisApplication).container
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var wakeLock: PowerManager.WakeLock? = null
    private var statusJob: Job? = null
    private var watchdogJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopListening()
            return START_NOT_STICKY
        }

        if (!MicPermission.granted(this)) {
            JarvisNotifications.postProblem(this, "Falta el permiso de micrófono: JARVIS no puede escuchar.")
            stopSelf()
            return START_NOT_STICKY
        }

        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    JarvisNotifications.NOTIFICATION_ID,
                    JarvisNotifications.build(this, WakeEngineState.STARTING, "Iniciando motor de palabra clave…"),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(
                    JarvisNotifications.NOTIFICATION_ID,
                    JarvisNotifications.build(this, WakeEngineState.STARTING, "Iniciando motor de palabra clave…")
                )
            }
        }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        container.engine.startWakeListening()
        observeEngine()
        startWatchdog()
        registerScreenReceiver()
        running = true
        return START_STICKY
    }

    /**
     * La pantalla apagada no detiene la escucha (modo ALWAYS READY). Solo se
     * informa al motor, que suelta el micrófono si el usuario desactivó la
     * escucha con la pantalla apagada.
     */
    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> container.engine.onScreenStateChanged(true)
                    Intent.ACTION_SCREEN_ON -> container.engine.onScreenStateChanged(false)
                    Intent.ACTION_USER_PRESENT -> container.engine.onScreenStateChanged(false)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching { registerReceiver(receiver, filter) }
        screenReceiver = receiver
    }

    private fun unregisterScreenReceiver() {
        screenReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenReceiver = null
    }

    private fun observeEngine() {
        statusJob?.cancel()
        statusJob = serviceScope.launch {
            container.wakeEngine.state
                .map { it.state to it.detail }
                .distinctUntilChanged()
                .collect { (state, detail) ->
                    if (state == WakeEngineState.LISTENING || state == WakeEngineState.STARTING) {
                        acquireWakeLock()
                    } else if (state != WakeEngineState.DOWNLOADING) {
                        releaseWakeLock()
                    }
                    if (state == WakeEngineState.MIC_ERROR) {
                        container.engine.recordServiceError("Servicio: $detail")
                    }
                    JarvisNotifications.update(this@JarvisForegroundService, state, detail)
                }
        }
    }

    /**
     * Red de seguridad: si Samsung u otra rom matan el hilo de audio sin
     * cambiar el estado, el servicio lo reintenta. El motor ya tiene su propio
     * vigilante; este cubre el caso en que el proceso quedó dormido.
     */
    private fun startWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = serviceScope.launch {
            while (isActive) {
                delay(SERVICE_WATCHDOG_INTERVAL_MS)
                val engineState = container.wakeEngine.state.value
                val requested = container.engine.state.value.wakeRequested
                val awake = engineState.state == WakeEngineState.LISTENING ||
                    engineState.state == WakeEngineState.STARTING ||
                    engineState.state == WakeEngineState.DOWNLOADING
                if (requested && !awake) {
                    acquireWakeLock()
                    container.engine.recordServiceError(
                        "Servicio: motor detenido (${engineState.state}); reiniciando escucha"
                    )
                    runCatching { container.engine.startWakeListening() }
                }
            }
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val manager = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
            runCatching { acquire(6 * 60 * 60 * 1000L) }
        }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }

    private fun stopListening() {
        running = false
        container.engine.stopWakeListening()
        serviceScope.launch { container.settingsRepository.setWakeWordEnabled(false) }
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        statusJob?.cancel()
        watchdogJob?.cancel()
        unregisterScreenReceiver()
        releaseWakeLock()
        container.engine.stopWakeListening()
        serviceScope.cancel()
        super.onDestroy()
    }
}

/** Arranca o detiene el servicio desde la interfaz o desde el arranque del teléfono. */
object ForegroundServiceController {

    fun start(context: Context) {
        val intent = Intent(context, JarvisForegroundService::class.java)
            .setAction(JarvisForegroundService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(context, intent) }
    }

    fun stop(context: Context) {
        val intent = Intent(context, JarvisForegroundService::class.java)
            .setAction(JarvisForegroundService.ACTION_STOP)
        runCatching { context.startService(intent) }
    }
}
