package com.dcm.jarvis.system.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build

/**
 * Gestiona el foco de audio mientras JARVIS escucha una orden.
 *
 * Se pide foco transitorio con permiso de atenuación (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK),
 * que es la estrategia oficial de Android: el reproductor (Spotify, YouTube Music…)
 * baja su volumen él mismo y conserva su sesión. JARVIS nunca pausa ni detiene
 * el reproductor de otra app.
 */
class AudioFocusController(context: Context) : AudioSessionManager {

    private val audioManager =
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var held = false
    private var request: AudioFocusRequest? = null

    /** Pide foco con atenuación. Devuelve true si el sistema lo concedió. */
    override fun holdForWake(duckMedia: Boolean): Boolean {
        if (held) return true
        if (!duckMedia) return true
        val listener = AudioManager.OnAudioFocusChangeListener { }
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val built = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(listener)
                .build()
            request = built
            audioManager.requestAudioFocus(built)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                listener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
        held = granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return held
    }

    /** Devuelve el foco para que el reproductor vuelva a su volumen normal. */
    override fun release() {
        if (!held) return
        held = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            request?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(null)
        }
        request = null
    }

    override val isHolding: Boolean get() = held
}
