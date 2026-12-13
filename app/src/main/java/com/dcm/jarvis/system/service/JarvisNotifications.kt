package com.dcm.jarvis.system.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dcm.jarvis.MainActivity
import com.dcm.jarvis.R
import com.dcm.jarvis.system.wake.WakeEngineState

object JarvisNotifications {

    const val CHANNEL_ID = "jarvis_assistant"
    const val NOTIFICATION_ID = 4201
    private const val NOTICE_ID = 4202

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.notification_channel_description)
            setShowBadge(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun openPending(context: Context): PendingIntent {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun stopPending(context: Context): PendingIntent {
        val stopIntent = Intent(context, JarvisForegroundService::class.java).apply {
            action = JarvisForegroundService.ACTION_STOP
        }
        return PendingIntent.getService(
            context, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Notificación persistente del servicio con el estado real del motor. */
    fun build(context: Context, state: WakeEngineState, detail: String): android.app.Notification {
        ensureChannel(context)
        val title = when (state) {
            WakeEngineState.LISTENING -> "JARVIS te escucha · di «Jarvis»"
            WakeEngineState.STARTING -> "JARVIS · iniciando escucha"
            WakeEngineState.KEY_MISSING -> "JARVIS · falta la clave del motor"
            WakeEngineState.ACTIVATION_ERROR -> "JARVIS · licencia sin validar"
            WakeEngineState.MIC_ERROR -> "JARVIS · micrófono no disponible"
            WakeEngineState.STOPPED -> context.getString(R.string.notification_title)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending(context))
            .addAction(0, "Detener escucha", stopPending(context))
            .build()
    }

    /** Aviso puntual: el motor no pudo arrancar y conviene revisar los ajustes. */
    @android.annotation.SuppressLint("MissingPermission")
    fun postProblem(context: Context, detail: String) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("DCM JARVIS · activación por voz")
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(openPending(context))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTICE_ID, notification) }
    }

    /** Actualiza la notificación persistente con el estado real del motor. */
    @android.annotation.SuppressLint("MissingPermission")
    fun update(context: Context, state: WakeEngineState, detail: String) {
        if (!canNotify(context)) return
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, build(context, state, detail))
        }
    }

    /** En Android 13+ el usuario puede haber denegado las notificaciones. */
    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    /** Tras reiniciar en Android 14+ el usuario debe reactivar la escucha con un toque. */
    fun postReenable(context: Context) {
        postProblem(
            context,
            "Android no permite reactivar el micrófono desde el arranque. Toca para volver a activar «Jarvis»."
        )
    }
}
