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
