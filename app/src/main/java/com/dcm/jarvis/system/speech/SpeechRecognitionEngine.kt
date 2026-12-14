package com.dcm.jarvis.system.speech

/**
 * Contrato del motor de reconocimiento de voz. La implementación actual usa el
 * servicio de Android; puede sustituirse por un motor local como Vosk sin tocar
 * el motor del asistente ni sus pantallas.
 */
interface SpeechRecognitionEngine {

    val isAvailable: Boolean

    /** El teléfono tiene un reconocedor que trabaja en el dispositivo (API 31+). */
    val isOnDeviceAvailable: Boolean

    fun start(localeTag: String, preferOffline: Boolean, listener: Listener)

    /**
     * Arranca una sesión ajustando cuánto silencio marca el final de la frase.
     * Un valor menor responde antes; uno mayor deja respirar frases largas.
     */
    fun start(
        localeTag: String,
        preferOffline: Boolean,
        endOfSpeechSilenceMillis: Long,
        listener: Listener
    ) = start(localeTag, preferOffline, listener)

    /** Medidor del estado real del servicio, para el panel de diagnóstico. */
    fun stats(): Stats = Stats()

    data class Stats(
        val active: Boolean = false,
        val onDevice: Boolean = false,
        val sessions: Int = 0,
        val silenceMillis: Long = 0,
        val lastError: String? = null,
        val lastStartAtMs: Long = 0
    )

    fun cancel()

    interface Listener {
        fun onReadyForSpeech()
        fun onRmsChanged(level: Float)
        fun onPartialResult(text: String)
        fun onEndOfSpeech()
        fun onFinalResult(text: String)
        fun onError(message: String, recoverable: Boolean)
    }
}
