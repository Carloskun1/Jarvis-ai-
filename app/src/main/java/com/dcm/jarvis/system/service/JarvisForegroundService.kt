package com.dcm.jarvis.system.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import com.dcm.jarvis.JarvisApplication
import com.dcm.jarvis.system.MicPermission

/**
 * Servicio en primer plano que mantiene el micrófono y el asistente activos
 * cuando el usuario lo pide explícitamente. Muestra notificación persistente
 * con acción para detenerlo. No finge escuchar si no puede usar el micrófono.
 */
class JarvisForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.dcm.jarvis.action.START"
        const val ACTION_STOP = "com.dcm.jarvis.action.STOP"
    }

    private val container get() = (application as JarvisApplication).container

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            container.engine.stopListening()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        if (!MicPermission.granted(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        val notification = JarvisNotifications.build(this, listening = true)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    JarvisNotifications.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(JarvisNotifications.NOTIFICATION_ID, notification)
            }
        }.isSuccess
        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }
        container.engine.startListening(continuous = true)
        return START_STICKY
    }

    override fun onDestroy() {
        container.engine.stopListening()
        super.onDestroy()
    }
}

/** Arranca o detiene el servicio desde la interfaz (nunca en segundo plano). */
object ForegroundServiceController {

    fun start(context: Context) {
        val intent = Intent(context, JarvisForegroundService::class.java)
            .setAction(JarvisForegroundService.ACTION_START)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val intent = Intent(context, JarvisForegroundService::class.java)
            .setAction(JarvisForegroundService.ACTION_STOP)
        runCatching { context.startService(intent) }
    }
}
