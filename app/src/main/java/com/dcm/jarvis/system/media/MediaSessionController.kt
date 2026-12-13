package com.dcm.jarvis.system.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat
import com.dcm.jarvis.domain.media.MediaCapability
import com.dcm.jarvis.domain.media.MediaControlAction
import com.dcm.jarvis.domain.media.MediaControlPlanner
import com.dcm.jarvis.domain.media.MediaPlan
import com.dcm.jarvis.domain.media.MediaSessionSnapshot

/**
 * Controla el reproductor multimedia que suena en el teléfono, sea cual sea:
 * Spotify, YouTube Music, el reproductor de Samsung o cualquier app que
 * publique una sesión multimedia.
 *
 * Con el permiso de acceso a notificaciones se leen las sesiones reales y se
 * comprueba qué acciones admite cada reproductor. Sin ese permiso se envía la
 * tecla multimedia del sistema (lo mismo que pulsar el botón de los auriculares)
 * y el resultado se informa como no verificado, nunca como éxito confirmado.
 */
class MediaSessionController(private val context: Context) {

    sealed interface Result {
        /** La sesión declaraba la acción y la recibió (`exact` = sin sustituto). */
        data class Done(val label: String, val exact: Boolean) : Result

        /** Hay reproductor, pero no permite esa operación. */
        data class Unsupported(val label: String) : Result

        /** Sin permiso de notificaciones: se envió la tecla multimedia del sistema. */
        data class SystemKey(val sent: Boolean) : Result

        data object NoSession : Result

        data object Failed : Result
    }

    private val sessionManager =
        context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val listenerComponent = ComponentName(context, JarvisNotificationListener::class.java)

    fun hasNotificationAccess(): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun notificationAccessIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Resumen legible para Ajustes: qué está sonando y en qué app. */
    fun activeSummary(): String {
        if (!hasNotificationAccess()) return "Sin permiso de acceso a notificaciones"
        val snapshots = snapshots()
        if (snapshots.isEmpty()) return "Ningún reproductor activo"
        return snapshots.joinToString(" · ") { snapshot ->
            if (snapshot.playing) "${snapshot.label} (reproduciendo)" else "${snapshot.label} (en pausa)"
        }
    }

    fun snapshots(): List<MediaSessionSnapshot> {
        val sessions = activeSessions()
        if (sessions.isEmpty()) return emptyList()
        return sessions.mapIndexed { index, controller -> snapshot(controller, index) }
    }

    fun execute(action: MediaControlAction): Result {
        val sessions = activeSessions()
        if (sessions.isEmpty()) {
            if (hasNotificationAccess()) return Result.NoSession
            return Result.SystemKey(dispatchSystemKey(action))
        }

        val snapshots = sessions.mapIndexed { index, controller -> snapshot(controller, index) }
        return when (val plan = MediaControlPlanner.plan(action, snapshots)) {
            is MediaPlan.NoSession -> Result.NoSession
            is MediaPlan.Unsupported -> Result.Unsupported(plan.label)
            is MediaPlan.Target -> {
                val controller = sessions[plan.index]
                if (send(controller, action, plan.exact)) {
                    Result.Done(plan.label, plan.exact)
                } else {
                    Result.Unsupported(plan.label)
                }
            }
        }
    }

    private fun activeSessions(): List<MediaController> {
        if (!hasNotificationAccess()) return emptyList()
        val manager = sessionManager ?: return emptyList()
        return try {
            manager.getActiveSessions(listenerComponent)
        } catch (denied: SecurityException) {
            emptyList()
        } catch (unavailable: Throwable) {
            emptyList()
        }
    }

    private fun snapshot(controller: MediaController, index: Int): MediaSessionSnapshot {
        val state = controller.playbackState
        val actions = state?.actions ?: 0L
        val capabilities = buildSet {
            if (actions and PlaybackState.ACTION_PLAY != 0L) add(MediaCapability.PLAY)
            if (actions and PlaybackState.ACTION_PAUSE != 0L) add(MediaCapability.PAUSE)
            if (actions and PlaybackState.ACTION_STOP != 0L) add(MediaCapability.STOP)
            if (actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L) add(MediaCapability.NEXT)
            if (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L) add(MediaCapability.PREVIOUS)
            if (actions and PlaybackState.ACTION_PLAY_PAUSE != 0L) add(MediaCapability.TOGGLE)
        }
        return MediaSessionSnapshot(
            label = labelOf(controller),
            playing = state?.state == PlaybackState.STATE_PLAYING,
            capabilities = capabilities,
            lastActiveAt = (sessionsPriority - index).toLong()
        )
    }

    private fun labelOf(controller: MediaController): String {
        val app = try {
            val info = context.packageManager.getApplicationInfo(controller.packageName, 0)
            context.packageManager.getApplicationLabel(info).toString()
        } catch (missing: Throwable) {
            controller.packageName
        }
        val title = controller.metadata?.description?.title?.toString()?.takeIf { it.isNotBlank() }
        return if (title == null) app else "$app · $title"
    }

    private fun send(
        controller: MediaController,
        action: MediaControlAction,
        exact: Boolean
    ): Boolean = try {
        val controls = controller.transportControls
        when (action) {
            MediaControlAction.NEXT -> controls.skipToNext()
            MediaControlAction.PREVIOUS -> controls.skipToPrevious()
            MediaControlAction.PLAY ->
                if (exact) controls.play() else controller.dispatchMediaButtonEvent(toggleKey())
            MediaControlAction.PAUSE ->
                if (exact) controls.pause() else controller.dispatchMediaButtonEvent(toggleKey())
            MediaControlAction.STOP ->
                if (exact) controls.stop() else controls.pause()
        }
        true
    } catch (unsupported: Throwable) {
        false
    }

    private fun toggleKey(): KeyEvent =
        KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)

    private fun dispatchSystemKey(action: MediaControlAction): Boolean {
        val code = when (action) {
            MediaControlAction.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaControlAction.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            MediaControlAction.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaControlAction.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaControlAction.STOP -> KeyEvent.KEYCODE_MEDIA_STOP
        }
        val manager = audioManager ?: return false
        return try {
            manager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            manager.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
            true
        } catch (failure: Throwable) {
            false
        }
    }

    private companion object {
        const val sessionsPriority = 1000
    }
}
