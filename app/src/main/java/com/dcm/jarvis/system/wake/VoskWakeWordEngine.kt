package com.dcm.jarvis.system.wake

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.dcm.jarvis.system.audio.VoiceCaptureEffects
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Motor de palabra clave 100 % local: un reconocedor de voz pequeño (Vosk)
 * escucha el micrófono en un hilo propio y solo reacciona cuando aparece
 * «Jarvis» en lo reconocido. El audio se procesa en el teléfono; nada se envía
 * a ningún servidor y no hace falta ninguna clave, licencia ni cuenta.
 */
class VoskWakeWordEngine(
    private val context: Context,
    private val onWake: () -> Unit
) : WakeWordEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val wanted = AtomicBoolean(false)
    private val session = AtomicInteger(0)
    private val modelManager = WakeModelManager(context)

    private val _state = MutableStateFlow(
        WakeEngineSnapshot(detail = "Escucha por palabra clave desactivada")
    )
    override val state: StateFlow<WakeEngineSnapshot> = _state.asStateFlow()

    override fun snapshot(): WakeEngineSnapshot = _state.value

    override fun start(sensitivity: Float) {
        if (!wanted.compareAndSet(false, true)) {
            _state.value = _state.value.copy(sensitivity = sensitivity)
            return
        }
        scope.launch { runLoop(sensitivity, session.incrementAndGet()) }
    }

    override fun retry() {
        val sensitivity = _state.value.sensitivity
        wanted.set(true)
        scope.launch { runLoop(sensitivity, session.incrementAndGet()) }
    }

    override fun stop() {
        wanted.set(false)
        session.incrementAndGet()
        publish(WakeEngineState.STOPPED, "Escucha por palabra clave desactivada")
    }

    override fun release() {
        stop()
        scope.cancel()
    }

    private suspend fun runLoop(sensitivity: Float, take: Int) = mutex.withLock {
        if (take != session.get()) return@withLock
        publish(WakeEngineState.STARTING, "Preparando el motor local…", sensitivity)
        if (!hasMicPermission()) {
            publish(WakeEngineState.MIC_ERROR, "Falta el permiso de micrófono", sensitivity)
            return@withLock
        }
        val modelFile = prepareModel(sensitivity)
        if (modelFile == null || !wanted.get() || take != session.get()) return@withLock

        var model: Model? = null
        var recognizer: Recognizer? = null
        var record: AudioRecord? = null
        var effects: VoiceCaptureEffects? = null
        try {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            publish(WakeEngineState.STARTING, "Cargando el modelo de voz…", sensitivity)
            model = Model(modelFile.absolutePath)
            recognizer = Recognizer(model, SAMPLE_RATE)
            record = openMicrophone() ?: run {
                publish(WakeEngineState.MIC_ERROR, "El micrófono está ocupado o no disponible", sensitivity)
                return@withLock
            }
            // Cancelación de eco y supresión de ruido: imprescindibles para
            // oír «Jarvis» con música sonando en el altavoz.
            effects = VoiceCaptureEffects.attach(record)
            record.startRecording()
            publish(
                WakeEngineState.LISTENING,
                "Di «Jarvis» para despertarme",
                sensitivity,
                effects.summary
            )

            val buffer = ShortArray(BUFFER_FRAMES)
            var lastWakeAt = 0L
            while (wanted.get() && take == session.get()) {
                val read = record.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                val accepted = recognizer.acceptWaveForm(buffer, read)
                val heard = if (accepted) finalText(recognizer) else partialText(recognizer)
                if (heard.isBlank()) continue
                if (WakeWordMatcher.matches(heard, sensitivity) &&
                    SystemClock.elapsedRealtime() - lastWakeAt > WAKE_COOLDOWN_MS
                ) {
                    lastWakeAt = SystemClock.elapsedRealtime()
                    onWake()
                }
            }
        } catch (t: Throwable) {
            if (wanted.get()) {
                publish(
                    WakeEngineState.MIC_ERROR,
                    "El motor se detuvo: ${t.message ?: "error inesperado"}",
                    sensitivity
                )
            }
        } finally {
            runCatching { effects?.close() }
            runCatching { record?.stop() }
            runCatching { record?.release() }
            runCatching { recognizer?.close() }
            runCatching { model?.close() }
        }
        if (!wanted.get()) {
            publish(WakeEngineState.STOPPED, "Escucha por palabra clave desactivada")
        }
    }

    private suspend fun prepareModel(sensitivity: Float): File? {
        modelManager.installedModel()?.let { return it }
        publish(WakeEngineState.DOWNLOADING, "Descargando el modelo de voz (solo la primera vez)…", sensitivity)
        val model = modelManager.ensureModel { progress ->
            val percent = progress.percent
            val detail = if (percent == null) progress.phase else "${progress.phase} · $percent %"
            _state.value = WakeEngineSnapshot(
                state = WakeEngineState.DOWNLOADING,
                detail = detail,
                sensitivity = sensitivity
            )
        }
        if (model == null) {
            val reason = modelManager.lastFailure
            val detail = if (reason != null) {
                "No se pudo descargar el modelo de voz: $reason. Pulsa «Reintentar descarga»."
            } else {
                "No se pudo preparar el modelo de voz. Pulsa «Reintentar descarga»."
            }
            publish(WakeEngineState.MODEL_MISSING, detail, sensitivity)
        }
        return model
    }

    @SuppressLint("MissingPermission")
    private fun openMicrophone(): AudioRecord? {
        if (!hasMicPermission()) return null
        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE.toInt(),
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return null
        val bufferSize = maxOf(minBuffer, 8192)
        return listOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
        ).firstNotNullOfOrNull { source ->
            runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE.toInt(),
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferSize
                )
            }.getOrNull()?.takeIf { it.state == AudioRecord.STATE_INITIALIZED }
        }
    }

    private fun partialText(recognizer: Recognizer): String =
        runCatching { JSONObject(recognizer.partialResult).optString("partial") }.getOrDefault("")

    private fun finalText(recognizer: Recognizer): String =
        runCatching { JSONObject(recognizer.result).optString("text") }.getOrDefault("")

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun publish(
        state: WakeEngineState,
        detail: String,
        sensitivity: Float = _state.value.sensitivity,
        audioPath: String = _state.value.audioPath
    ) {
        _state.value = WakeEngineSnapshot(
            state = state,
            engineName = _state.value.engineName,
            detail = detail,
            sensitivity = sensitivity,
            audioPath = audioPath,
            microphoneOpen = state == WakeEngineState.LISTENING
        )
    }

    companion object {
        private const val SAMPLE_RATE = 16000f
        private const val BUFFER_FRAMES = 2048
        private const val WAKE_COOLDOWN_MS = 2500L
    }
}
