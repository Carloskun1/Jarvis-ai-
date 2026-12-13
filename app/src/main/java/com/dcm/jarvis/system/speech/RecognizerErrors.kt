package com.dcm.jarvis.system.speech

import android.speech.SpeechRecognizer

/**
 * Traduce los códigos de error del reconocedor de Android a mensajes en
 * español y decide si conviene reintentar. Vive fuera del gestor para poder
 * probarse sin el servicio de voz del teléfono.
 */
object RecognizerErrors {

    /** El servicio de voz rechazó la petición por saturación (código 10). */
    const val TOO_MANY_REQUESTS = 10

    // Las constantes 11, 12 y 13 solo existen en Android 12+/13+; se escriben
    // como números para que la app no falle en teléfonos con API 26-32.
    private const val SERVER_DISCONNECTED = 11
    private const val LANGUAGE_NOT_SUPPORTED = 12
    private const val LANGUAGE_UNAVAILABLE = 13

    fun describe(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Error de audio del micrófono."
        SpeechRecognizer.ERROR_CLIENT -> "El reconocedor se interrumpió."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta el permiso de micrófono."
        SpeechRecognizer.ERROR_NETWORK -> "Sin red para el reconocimiento en línea."
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "El reconocimiento tardó demasiado."
        SpeechRecognizer.ERROR_NO_MATCH -> "No entendí lo que dijiste."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El reconocedor estaba ocupado; vuelvo a escuchar."
        TOO_MANY_REQUESTS -> "El servicio de voz estaba saturado; espero un momento y vuelvo a escuchar."
        SpeechRecognizer.ERROR_SERVER -> "El servidor de voz no respondió."
        SERVER_DISCONNECTED -> "Se cortó la conexión con el servicio de voz."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se detectó voz."
        LANGUAGE_NOT_SUPPORTED -> "El idioma del reconocedor no está disponible."
        LANGUAGE_UNAVAILABLE -> "El idioma del reconocedor no está descargado."
        else -> "Error de reconocimiento ($code)."
    }

    fun isRecoverable(code: Int): Boolean = when (code) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS,
        LANGUAGE_NOT_SUPPORTED -> false
        else -> true
    }

    /**
     * Espera antes de abrir otra sesión de micrófono. Tras una saturación el
     * servicio necesita aire; reintentar de inmediato devuelve el mismo error.
     */
    fun cooldownMillis(code: Int): Long = when (code) {
        TOO_MANY_REQUESTS -> 4_000L
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 2_000L
        SpeechRecognizer.ERROR_SERVER, SERVER_DISCONNECTED -> 2_000L
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> 1_500L
        else -> 0L
    }
}
