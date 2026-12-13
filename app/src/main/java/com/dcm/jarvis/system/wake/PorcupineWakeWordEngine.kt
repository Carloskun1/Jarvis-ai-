package com.dcm.jarvis.system.wake

import android.content.Context
import ai.picovoice.porcupine.Porcupine
import ai.picovoice.porcupine.PorcupineActivationException
import ai.picovoice.porcupine.PorcupineException
import ai.picovoice.porcupine.PorcupineKeyException
import ai.picovoice.porcupine.PorcupineManager
import com.dcm.jarvis.data.security.SecureKeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Detección local de la palabra «Jarvis» con Porcupine (Picovoice).
 *
 * El audio se procesa íntegramente en el dispositivo: no se graba ni se envía
 * a ningún servidor. Solo la validación de la licencia de Picovoice consulta
 * su servicio la primera vez y después trabaja con la licencia en caché.
 */
class PorcupineWakeWordEngine(
    context: Context,
    private val keyStore: SecureKeyStore,
    private val onWake: () -> Unit
) : WakeWordEngine {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()

    private val _state = MutableStateFlow(WakeEngineSnapshot())
    override val state: StateFlow<WakeEngineSnapshot> = _state.asStateFlow()

    private var manager: PorcupineManager? = null
    private var wanted = false

    override fun snapshot(): WakeEngineSnapshot = _state.value

    fun hasAccessKey(): Boolean = !keyStore.read(WakeWordEngine.KEY_NAME).isNullOrBlank()

    override fun start(sensitivity: Float) {
        wanted = true
        val clean = sensitivity.coerceIn(WakeEngineSnapshot.SENSITIVITY_RANGE)
        publish(WakeEngineState.STARTING, "Iniciando motor de palabra clave…", clean)
        scope.launch {
            mutex.withLock {
                if (!wanted) return@withLock
                shutdownManager()
                val key = keyStore.read(WakeWordEngine.KEY_NAME)
                if (key.isNullOrBlank()) {
                    publish(
                        WakeEngineState.KEY_MISSING,
                        "Falta la clave de Picovoice para activar «Jarvis» por voz.",
                        clean
                    )
                    return@withLock
                }
                try {
                    val built = PorcupineManager.Builder()
                        .setAccessKey(key)
                        .setKeyword(Porcupine.BuiltInKeyword.JARVIS)
                        .setSensitivity(clean)
                        .setErrorCallback { failure ->
                            publish(
                                WakeEngineState.MIC_ERROR,
                                "El motor se detuvo: ${humanError(failure)}",
                                clean
                            )
                        }
                        .build(appContext) { _ ->
                            // El callback llega desde el hilo de audio: el motor del
                            // asistente lo reencamina a su propio scope.
                            onWake()
                        }
                    built.start()
                    if (!wanted) {
                        runCatching { built.stop() }
                        runCatching { built.delete() }
                        return@withLock
                    }
                    manager = built
                    publish(WakeEngineState.LISTENING, "Escuchando «Jarvis» en el dispositivo", clean)
                } catch (keyProblem: PorcupineKeyException) {
                    publish(
                        WakeEngineState.KEY_MISSING,
                        "La clave de Picovoice no es válida o no incluye Porcupine.",
                        clean
                    )
                } catch (activation: PorcupineActivationException) {
                    publish(
                        WakeEngineState.ACTIVATION_ERROR,
                        "Picovoice no pudo validar la licencia. Comprueba la conexión y vuelve a activar.",
                        clean
                    )
                } catch (failure: PorcupineException) {
                    publish(WakeEngineState.MIC_ERROR, humanError(failure), clean)
                } catch (failure: Exception) {
                    publish(
                        WakeEngineState.MIC_ERROR,
                        "No pude abrir el micrófono: ${failure.message ?: "error desconocido"}",
                        clean
                    )
                }
            }
        }
    }

    override fun stop() {
        wanted = false
        publish(WakeEngineState.STOPPED, "Escucha por palabra clave en pausa", _state.value.sensitivity)
        scope.launch { mutex.withLock { shutdownManager() } }
    }

    override fun release() {
        wanted = false
        scope.launch { mutex.withLock { shutdownManager() } }
    }

    private fun shutdownManager() {
        val current = manager ?: return
        manager = null
        runCatching { current.stop() }
        runCatching { current.delete() }
    }

    private fun publish(next: WakeEngineState, detail: String, sensitivity: Float) {
        _state.value = WakeEngineSnapshot(
            state = next,
            engineName = "Porcupine",
            detail = detail,
            sensitivity = sensitivity
        )
    }

    private fun humanError(failure: PorcupineException): String {
        val text = failure.message.orEmpty()
        return when {
            text.contains("Permission", ignoreCase = true) ||
                text.contains("AUDIO_RECORDING", ignoreCase = true) ->
                "Falta el permiso de micrófono para escuchar «Jarvis»."

            text.contains("Busy", ignoreCase = true) ||
                text.contains("AUDIO", ignoreCase = true) ->
                "El micrófono está ocupado por otra app (una llamada o una grabación)."

            text.isBlank() -> "El motor de palabra clave se detuvo."
            else -> text
        }
    }
}
