package com.dcm.jarvis.system.wake

import kotlinx.coroutines.flow.StateFlow

/**
 * Estados reales del motor de palabra clave. La app solo puede mostrar
 * «escuchando» cuando el motor tiene micrófono y licencia válidos; nunca se
 * declara escucha activa sin esas dos condiciones.
 */
enum class WakeEngineState {
    STOPPED,
    STARTING,
    LISTENING,
    KEY_MISSING,
    ACTIVATION_ERROR,
    MIC_ERROR
}

data class WakeEngineSnapshot(
    val state: WakeEngineState = WakeEngineState.STOPPED,
    val engineName: String = "Porcupine",
    val detail: String = "Escucha por palabra clave desactivada",
    val sensitivity: Float = DEFAULT_SENSITIVITY
) {
    val isListening: Boolean get() = state == WakeEngineState.LISTENING
    val isStarting: Boolean get() = state == WakeEngineState.STARTING

    companion object {
        const val DEFAULT_SENSITIVITY = 0.6f
        val SENSITIVITY_RANGE = 0.1f..0.95f
    }
}

/**
 * Motor de detección de palabra clave. El procesamiento ocurre en el propio
 * dispositivo: el audio del micrófono no se envía a ningún servidor.
 */
interface WakeWordEngine {

    val state: StateFlow<WakeEngineSnapshot>

    /**
     * Arranca la detección continua. Si falta la clave, la licencia o el
     * micrófono, el estado lo refleja y no se simula escucha.
     */
    fun start(sensitivity: Float)

    /** Detiene el motor y libera el micrófono. Es seguro llamarlo siempre. */
    fun stop()

    /** Libera recursos definitivamente (el contenedor vive mientras viva el proceso). */
    fun release()

    fun snapshot(): WakeEngineSnapshot

    companion object {
        const val KEY_NAME = "wake_word_access_key"
        const val KEYWORD = "Jarvis"
        const val KEY_HELP_URL = "https://console.picovoice.ai/"
    }
}
