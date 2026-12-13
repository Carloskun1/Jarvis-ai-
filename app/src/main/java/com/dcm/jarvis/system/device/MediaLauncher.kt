package com.dcm.jarvis.system.device

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.MediaStore
import android.view.KeyEvent

/** Reproducción de música delegada a las apps y servicios del sistema. */
class MediaLauncher(private val context: Context) {

    fun play(query: String?): Boolean {
        val searchIntent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
            if (!query.isNullOrBlank()) {
                putExtra(MediaStore.EXTRA_MEDIA_TITLE, query)
                putExtra(MediaStore.EXTRA_MEDIA_ALBUM, query)
                putExtra(MediaStore.EXTRA_MEDIA_ARTIST, query)
                putExtra(android.app.SearchManager.QUERY, query)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val played = runCatching {
            context.startActivity(searchIntent)
            true
        }.getOrDefault(false)
        if (played) return true

        val fallback = context.packageManager.getLaunchIntentForPackage("com.spotify.music")
            ?: context.packageManager.getLaunchIntentForPackage("com.google.android.apps.youtube.music")
            ?: context.packageManager.getLaunchIntentForPackage("com.google.android.music")
        fallback?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return fallback?.let {
            runCatching { context.startActivity(it) }.isSuccess
        } ?: false
    }

    fun openWebSearch(query: String): Boolean {
        val intent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(android.app.SearchManager.QUERY, query)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching { context.startActivity(intent) }.isSuccess
        if (opened) return true
        val browser = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/search?q=${android.net.Uri.encode(query)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(browser) }.isSuccess
    }

    fun openUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Sube o baja el volumen multimedia y devuelve el nivel resultante (0-100). */
    fun adjustVolume(raise: Boolean): Int? = runCatching {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            if (raise) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
            AudioManager.FLAG_SHOW_UI
        )
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        if (max <= 0) null
        else (audio.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / max
    }.getOrNull()

    /** Pausa el reproductor activo con una tecla multimedia; no cierra su sesión. */
    fun pauseMusic(): Boolean {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        return true
    }

    /**
     * Reanuda o alterna la reproducción con la tecla multimedia del sistema.
     * Devuelve si la orden llegó a AudioManager; el reproductor decide si la aplica.
     */
    fun resumeMusic(): Boolean = runCatching {
        dispatchMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        true
    }.getOrDefault(false)

    private fun dispatchMediaKey(keyCode: Int) {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }
}
