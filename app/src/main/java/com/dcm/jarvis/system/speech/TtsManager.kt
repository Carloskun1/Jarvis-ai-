package com.dcm.jarvis.system.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

/**
 * Síntesis de voz en español con selección de voz, velocidad y tono.
 * Reporta inicio y fin reales de la locución para que el núcleo refleje
 * el estado RESPONDIENDO solo mientras suena el audio.
 */
class TtsManager(private val context: Context) {

    var onReady: ((Boolean, List<Voice>) -> Unit)? = null
    var onSpeakingChanged: ((Boolean) -> Unit)? = null
    var onError: ((String) -> Unit)? = null

    private var tts: TextToSpeech? = null
    private var initialized = false
    private var currentUtterance: String? = null

    val isReady: Boolean get() = initialized

    fun initialize() {
        if (tts != null) return
        tts = TextToSpeech(context) { status ->
            initialized = status == TextToSpeech.SUCCESS
            val engine = tts
            if (initialized && engine != null) {
                engine.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                engine.language = Locale("es", "ES")
                engine.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        onSpeakingChanged?.invoke(true)
                    }

                    override fun onDone(utteranceId: String?) {
                        onSpeakingChanged?.invoke(false)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        onSpeakingChanged?.invoke(false)
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        onSpeakingChanged?.invoke(false)
                        onError?.invoke("La voz del sistema falló (código $errorCode).")
                    }
                })
                onReady?.invoke(true, spanishVoices(engine))
            } else {
                onReady?.invoke(false, emptyList())
                onError?.invoke("El motor de voz del sistema no está disponible.")
            }
        }
    }

    fun spanishVoices(engine: TextToSpeech? = tts): List<Voice> =
        runCatching {
            engine?.voices
                ?.filter { it.locale.language == "es" }
                ?.sortedBy { it.name }
                .orEmpty()
        }.getOrDefault(emptyList())

    fun availableVoices(): List<Voice> = spanishVoices()

    fun selectVoice(name: String?): Boolean {
        val engine = tts ?: return false
        if (name.isNullOrBlank()) return false
        val voice = engine.voices?.firstOrNull { it.name == name } ?: return false
        return engine.setVoice(voice) == TextToSpeech.SUCCESS
    }

    fun setRate(rate: Float) {
        tts?.setSpeechRate(rate.coerceIn(0.5f, 2f))
    }

    fun setPitch(pitch: Float) {
        tts?.setPitch(pitch.coerceIn(0.5f, 2f))
    }

    /** Devuelve false si el motor no está listo o el texto está vacío. */
    fun speak(text: String, rate: Float = 1f, pitch: Float = 1f, voice: String? = null): Boolean {
        val engine = tts ?: return false
        if (!initialized || text.isBlank()) return false
        setRate(rate)
        setPitch(pitch)
        if (voice != null) selectVoice(voice)
        val id = "jarvis-${System.currentTimeMillis()}"
        currentUtterance = id
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f)
        }
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, id) == TextToSpeech.SUCCESS
    }

    fun stop() {
        currentUtterance = null
        runCatching { tts?.stop() }
        onSpeakingChanged?.invoke(false)
    }

    fun shutdown() {
        runCatching { tts?.stop() }
        runCatching { tts?.shutdown() }
        tts = null
        initialized = false
    }
}
