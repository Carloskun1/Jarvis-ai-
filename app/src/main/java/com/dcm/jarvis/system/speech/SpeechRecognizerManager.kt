package com.dcm.jarvis.system.speech

import android.content.Context
import android.content.Intent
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
class SpeechRecognizerManager(private val context: Context) {

    interface Listener {
        fun onReadyForSpeech()
        fun onRmsChanged(level: Float)
        fun onPartialResult(text: String)
        fun onEndOfSpeech()
        fun onFinalResult(text: String)
        fun onError(message: String, recoverable: Boolean)
    }

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listener: Listener? = null
    private var localeTag: String = "es-ES"
    private var active = false

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun updateListener(listener: Listener?) {
        this.listener = listener
    }

    fun start(tag: String, listener: Listener) {
        this.listener = listener
        this.localeTag = tag
        handler.post { startInternal(tag) }
    }

    private fun startInternal(tag: String) {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener?.onError("Este dispositivo no tiene un servicio de reconocimiento de voz instalado.", false)
            return
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(recognitionListener)
            }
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
        }
        active = true
        runCatching { recognizer?.startListening(intent) }
            .onFailure {
                active = false
                listener?.onError("No se pudo iniciar el micrófono: ${it.message ?: "error desconocido"}", true)
            }
    }

    fun stop() {
        active = false
        handler.post {
            runCatching { recognizer?.stopListening() }
        }
    }

    fun cancel() {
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
