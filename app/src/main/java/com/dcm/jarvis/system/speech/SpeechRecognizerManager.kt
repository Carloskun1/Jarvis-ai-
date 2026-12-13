package com.dcm.jarvis.system.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Envoltura de SpeechRecognizer con ciclo de vida controlado y llamadas en el
 * hilo principal (requisito de la API). Gestiona detección de fin de voz,
 * niveles de audio para el núcleo y traducción de errores a español.
 */
class SpeechRecognizerManager(private val context: Context) : SpeechRecognitionEngine {

    interface Listener : SpeechRecognitionEngine.Listener

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var recognizerOnDevice = false
    private var listener: SpeechRecognitionEngine.Listener? = null
    private var localeTag: String = "es-ES"
    private var active = false

    override val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    /** Solo desde Android 12 el sistema expone un reconocedor que trabaja sin red. */
    override val isOnDeviceAvailable: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

    fun updateListener(listener: SpeechRecognitionEngine.Listener?) {
        this.listener = listener
    }

    override fun start(localeTag: String, preferOffline: Boolean, listener: SpeechRecognitionEngine.Listener) {
        this.listener = listener
        this.localeTag = localeTag
        handler.post { startInternal(localeTag, preferOffline) }
    }

    private fun startInternal(tag: String, preferOffline: Boolean) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener?.onError("Este dispositivo no tiene un servicio de reconocimiento de voz instalado.", false)
            return
        }
        val onDevice = preferOffline && isOnDeviceAvailable
        val engine = ensureRecognizer(onDevice)
        if (engine == null) {
            listener?.onError("No pude crear el reconocedor de voz de este teléfono.", false)
            return
        }
        val locale = Locale.forLanguageTag(tag)

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
            if (onDevice) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        }
        active = true
        runCatching { engine.startListening(intent) }
            .onFailure {
                active = false
                listener?.onError("No se pudo iniciar el micrófono: ${it.message ?: "error desconocido"}", true)
            }
    }

    private fun ensureRecognizer(onDevice: Boolean): SpeechRecognizer? {
        recognizer?.let { current ->
            if (recognizerOnDevice == onDevice) return current
            runCatching { current.destroy() }
            recognizer = null
        }
        val created = runCatching {
            if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        }.getOrNull() ?: return null
        created.setRecognitionListener(recognitionListener)
        recognizer = created
        recognizerOnDevice = onDevice
        return created
    }

    fun stop() {
        active = false
        handler.post {
            runCatching { recognizer?.stopListening() }
        }
    }

    override fun cancel() {
        active = false
        handler.post {
            runCatching { recognizer?.cancel() }
        }
    }

    fun destroy() {
        active = false
        handler.post {
            runCatching { recognizer?.destroy() }
            recognizer = null
            recognizerOnDevice = false
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            active = true
            listener?.onReadyForSpeech()
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            // rmsdB suele ir de -2 a 12; se normaliza a 0..1.
            val level = ((rmsdB + 2f) / 14f).coerceIn(0f, 1f)
            listener?.onRmsChanged(level)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            listener?.onEndOfSpeech()
        }

        override fun onError(error: Int) {
            val wasActive = active
            active = false
            val (message, recoverable) = when (error) {
                SpeechRecognizer.ERROR_AUDIO -> "Error de audio del micrófono." to true
                SpeechRecognizer.ERROR_CLIENT -> "El reconocedor se interrumpió." to true
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                    "Falta el permiso de micrófono." to false
                SpeechRecognizer.ERROR_NETWORK -> "Sin red para el reconocimiento en línea." to true
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "El reconocimiento tardó demasiado." to true
                SpeechRecognizer.ERROR_NO_MATCH -> "No entendí lo que dijiste." to true
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El reconocedor está ocupado." to true
                SpeechRecognizer.ERROR_SERVER -> "El servidor de voz no respondió." to true
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No se detectó voz." to true
                else -> "Error de reconocimiento ($error)." to true
            }
            if (wasActive || error != SpeechRecognizer.ERROR_CLIENT) {
                listener?.onError(message, recoverable)
            }
        }

        override fun onResults(results: Bundle?) {
            active = false
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isBlank()) {
                listener?.onError("No entendí lo que dijiste.", true)
            } else {
                listener?.onFinalResult(text)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val text = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            if (text.isNotBlank()) listener?.onPartialResult(text)
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
