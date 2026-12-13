package com.dcm.jarvis.system.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dcm.jarvis.JarvisApplication
import com.dcm.jarvis.system.MicPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restaura la escucha tras reiniciar el teléfono si el usuario la tenía activa.
 *
 * Android 14 y posteriores no permiten arrancar un servicio en primer plano de
 * micrófono desde el arranque del sistema: en esas versiones se publica una
 * notificación para que el usuario la reactive con un toque, en lugar de fingir
 * que el asistente volvió a escuchar.
 */
class JarvisBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!MicPermission.granted(context)) return
        val application = context.applicationContext as? JarvisApplication ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val settings = application.container.settingsRepository.settings.first()
                if (!settings.wakeWordEnabled) return@launch
                val canStartFromBoot = Build.VERSION.SDK_INT <= Build.VERSION_CODES.TIRAMISU
                if (canStartFromBoot) ForegroundServiceController.start(context)
                else JarvisNotifications.postReenable(context)
            } catch (_: Exception) {
                // Sin escucha por voz configurada: nada que restaurar.
            } finally {
                pendingResult.finish()
            }
        }
    }
}
