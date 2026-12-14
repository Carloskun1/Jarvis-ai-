package com.dcm.jarvis.system.wake

import kotlinx.coroutines.flow.StateFlow

/**
 * Estados reales del motor de palabra clave. La app solo puede mostrar
 * «escuchando» cuando el motor tiene micrófono y modelo listos; nunca se
 * declara escucha activa sin esas dos condiciones.
 */
enum class WakeEngineState {
    STOPPED,
    STARTING,
    DOWNLOADING,
    MODEL_MISSING,
    LISTENING,
    MIC_ERROR
}

data class WakeEngineSnapshot(
    val state: WakeEngineState = WakeEngineState.STOPPED,
    val engineName: String = "Vosk (local)",
    val detail: String = "Escucha por palabra clave desactivada",
    val sensitivity: Float = DEFAULT_SENSITIVITY,
    /** Procesado real del micrófono: AEC, NS, AGC… vacío si aún no se abrió. */
    val audioPath: String = "",
    val microphoneOpen: Boolean = false
) {
    val isListening: Boolean get() = state == WakeEngineState.LISTENING
    val isStarting: Boolean get() = state == WakeEngineState.STARTING
    val isPreparing: Boolean get() = state == WakeEngineState.DOWNLOADING

    companion object {
        const val DEFAULT_SENSITIVITY = 0.6f
        val SENSITIVITY_RANGE = 0.1f..0.95f
    }
}

/**
 * Motor de detección de palabra clave. El procesamiento ocurre en el propio
 * dispositivo: el audio del micrófono no se envía a ningún servidor y no hace
 * falta ninguna clave, licencia ni cuenta.
 */
interface WakeWordEngine {

    val state: StateFlow<WakeEngineSnapshot>

    /**
     * Arranca la detección continua. Si falta el modelo o el micrófono, el
     * estado lo refleja y no se simula escucha.
     */
    fun start(sensitivity: Float)

    /** Vuelve a preparar el modelo tras un fallo, sin cambiar el ajuste del usuario. */
    fun retry()

    /** Detiene el motor y libera el micrófono. Es seguro llamarlo siempre. */
    fun stop()

    /** Libera recursos definitivamente (el contenedor vive mientras viva el proceso). */
    fun release()

    fun snapshot(): WakeEngineSnapshot

    companion object {
        const val KEYWORD = "Jarvis"
    }
}
