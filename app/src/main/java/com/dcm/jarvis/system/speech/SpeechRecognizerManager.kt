package com.dcm.jarvis.system.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import java.util.Locale

/**
 * Envoltura de SpeechRecognizer con ciclo de vida controlado y llamadas en el
 * hilo principal (requisito de la API). Cuando una sesión termina con
 * resultados se conserva el reconocedor tibio unos segundos para el siguiente
 * comando; solo se destruye si hubo error o cancelación, que es lo que provoca
 * el error 10 («demasiadas peticiones») del servicio de voz. Entre sesiones
 * deja un margen mínimo y, si el servicio se saturó, espera lo que indique
 * [RecognizerErrors.cooldownMillis].
 *
 * Si el reconocedor sin conexión del dispositivo no arranca, se reintenta con
 * el servicio normal del sistema: en algunos Samsung ese motor no tiene el
 * idioma instalado y la sesión nunca llega a «listo para escuchar».
 */
class SpeechRecognizerManager(private val context: Context) : SpeechRecognitionEngine {

    interface Listener : SpeechRecognitionEngine.Listener

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listener: SpeechRecognitionEngine.Listener? = null
    private var localeTag: String = "es-ES"
    private var active = false
    private var lastStartAt = 0L
    private var cooldownUntil = 0L
    private var pendingStart: Runnable? = null
    private var usingOnDevice = false
    private var onDeviceFailed = false
    private var recognizerOnDevice = false
    private var warmUntil = 0L
    private var silenceMillis = DEFAULT_SILENCE_MS
    private var sessions = 0
    private var lastError: String? = null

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
        start(localeTag, preferOffline, DEFAULT_SILENCE_MS, listener)
    }

    override fun start(
        localeTag: String,
        preferOffline: Boolean,
        endOfSpeechSilenceMillis: Long,
        listener: SpeechRecognitionEngine.Listener
    ) {
        this.listener = listener
        this.localeTag = localeTag
        this.silenceMillis = endOfSpeechSilenceMillis.coerceIn(MIN_SILENCE_MS, MAX_SILENCE_MS)
        handler.post { queueStart(localeTag, preferOffline) }
    }

    override fun stats(): SpeechRecognitionEngine.Stats = SpeechRecognitionEngine.Stats(
        active = active,
        onDevice = usingOnDevice,
        sessions = sessions,
        silenceMillis = silenceMillis,
        lastError = lastError,
        lastStartAtMs = lastStartAt
    )

    private fun queueStart(tag: String, preferOffline: Boolean) {
        pendingStart?.let { handler.removeCallbacks(it) }
        val now = SystemClock.elapsedRealtime()
        val earliest = maxOf(lastStartAt + MIN_SESSION_GAP_MS, cooldownUntil)
        val wait = earliest - now
        if (wait <= 0L) {
            startInternal(tag, preferOffline)
            return
        }
        val runnable = Runnable { startInternal(tag, preferOffline) }
        pendingStart = runnable
        handler.postDelayed(runnable, wait)
    }

    private fun startInternal(tag: String, preferOffline: Boolean) {
        pendingStart = null
        val wantOnDevice = preferOffline && !onDeviceFailed && isOnDeviceAvailable
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            listener?.onError("Este dispositivo no tiene un servicio de reconocimiento de voz instalado.", false)
            return
        }
        if (active) {
            active = false
            runCatching { recognizer?.cancel() }
        }
        val onDevice = wantOnDevice
        usingOnDevice = onDevice
        if (!onDevice) onDeviceFailed = false
        val engine = obtainRecognizer(onDevice)
        if (engine == null) {
            listener?.onError("No pude crear el reconocedor de voz de este teléfono.", false)
            return
        }
        val locale = Locale.forLanguageTag(tag)
        val silence = silenceMillis

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, silence)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, silence * 3 / 4)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, MIN_UTTERANCE_MS)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, preferOffline)
        }
        active = true
        sessions++
        lastStartAt = SystemClock.elapsedRealtime()
        runCatching { engine.startListening(intent) }
            .onFailure {
                active = false
                releaseRecognizer()
                retryOrReport(tag, preferOffline, "No se pudo iniciar el micrófono: ${it.message ?: "error desconocido"}")
            }
    }

    /**
     * Cuando la sesión sin conexión no llega a arrancar, reintenta una vez con
     * el servicio normal del sistema; si ese camino ya se usó, avisa del error.
     */
    private fun retryOrReport(tag: String, preferOffline: Boolean, message: String) {
        if (usingOnDevice && !onDeviceFailed) {
            onDeviceFailed = true
            queueStart(tag, preferOffline = false)
        } else {
            listener?.onError(message, true)
        }
    }

    /**
     * Devuelve un reconocedor listo. Si la sesión anterior acabó con resultados
     * y sigue tibia se reutiliza (arranque casi inmediato); si no, se crea uno.
     */
    private fun obtainRecognizer(onDevice: Boolean): SpeechRecognizer? {
        val now = SystemClock.elapsedRealtime()
        val current = recognizer
        if (current != null && recognizerOnDevice == onDevice && now <= warmUntil) {
            current.setRecognitionListener(recognitionListener)
            return current
        }
        return createRecognizer(onDevice)
    }

    private fun createRecognizer(onDevice: Boolean): SpeechRecognizer? {
        releaseRecognizer()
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

    /** Conserva el reconocedor unos segundos para el siguiente comando. */
    private fun keepWarm() {
        if (recognizer != null) warmUntil = SystemClock.elapsedRealtime() + WARM_TTL_MS
    }

    /** Cierra y libera la sesión actual. */
    private fun releaseRecognizer() {
        val engine = recognizer ?: return
        recognizer = null
        warmUntil = 0L
        recognizerOnDevice = false
        runCatching { engine.setRecognitionListener(null) }
        runCatching { engine.destroy() }
    }

    private fun closeSession(cancel: Boolean) {
        active = false
        val engine = recognizer
        if (engine != null) {
            if (cancel) runCatching { engine.cancel() } else runCatching { engine.stopListening() }
            handler.postDelayed(
                {
                    if (!active) {
                        if (cancel) releaseRecognizer() else keepWarm()
                    }
                },
                RELEASE_DELAY_MS
            )
        }
    }

    fun stop() {
        handler.post { closeSession(cancel = false) }
    }

    override fun cancel() {
        handler.post { closeSession(cancel = true) }
    }

    fun destroy() {
        handler.post {
            pendingStart?.let { handler.removeCallbacks(it) }
            pendingStart = null
            active = false
            releaseRecognizer()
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
            lastError = RecognizerErrors.describe(error)
            cooldownUntil = maxOf(
                cooldownUntil,
                SystemClock.elapsedRealtime() + RecognizerErrors.cooldownMillis(error)
            )
            releaseRecognizer()
            if (usingOnDevice && !onDeviceFailed && wasActive) {
                // El motor sin conexión del teléfono no sirvió: un reintento con
                // el servicio normal del sistema suele bastar.
                onDeviceFailed = true
                queueStart(localeTag, preferOffline = false)
                return
            }
            if (wasActive || error != SpeechRecognizer.ERROR_CLIENT) {
                listener?.onError(RecognizerErrors.describe(error), RecognizerErrors.isRecoverable(error))
            }
        }

        override fun onResults(results: Bundle?) {
            active = false
            lastError = null
            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                .orEmpty()
            keepWarm()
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

    private companion object {
        /** Margen mínimo entre dos sesiones de micrófono seguidas. */
        const val MIN_SESSION_GAP_MS = 120L

        /** Tiempo para que el servicio entregue el último callback antes de liberar. */
        const val RELEASE_DELAY_MS = 200L

        /** Cuánto se conserva tibio el reconocedor tras una sesión correcta. */
        const val WARM_TTL_MS = 30_000L

        /** Silencio por defecto que cierra una frase. */
        const val DEFAULT_SILENCE_MS = 900L
        const val MIN_SILENCE_MS = 400L
        const val MAX_SILENCE_MS = 2_500L

        /** Un comando corto («sube el volumen») no debe esperar más que esto. */
        const val MIN_UTTERANCE_MS = 250L
    }
}
