package com.dcm.jarvis.domain.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import com.dcm.jarvis.data.conversation.ConversationRepository
import com.dcm.jarvis.data.db.MessageEntity
import com.dcm.jarvis.data.prefs.JarvisSettings
import com.dcm.jarvis.data.prefs.SettingsRepository
import com.dcm.jarvis.data.security.SecureKeyStore
import com.dcm.jarvis.domain.ai.AiException
import com.dcm.jarvis.domain.ai.AiProviderId
import com.dcm.jarvis.domain.ai.AiRepository
import com.dcm.jarvis.domain.ai.ChatRole
import com.dcm.jarvis.domain.ai.ChatTurn
import com.dcm.jarvis.domain.ai.NetworkUtils
import com.dcm.jarvis.domain.local.IntentText
import com.dcm.jarvis.domain.local.LocalCommand
import com.dcm.jarvis.domain.local.LocalCommandProcessor
import com.dcm.jarvis.domain.local.VoiceResponseEngine
import com.dcm.jarvis.system.device.AndroidActionManager
import com.dcm.jarvis.system.device.LocationProvider
import com.dcm.jarvis.system.device.PlaceFix
import com.dcm.jarvis.system.device.ScreenAwakener
import com.dcm.jarvis.system.speech.SpeechRecognizerManager
import com.dcm.jarvis.system.speech.TtsManager
import com.dcm.jarvis.system.audio.AudioFocusController
import com.dcm.jarvis.system.audio.MicLevelMeter
import com.dcm.jarvis.system.service.ForegroundServiceController
import com.dcm.jarvis.system.service.JarvisForegroundService
import com.dcm.jarvis.system.media.MediaSessionController
import com.dcm.jarvis.system.wake.WakeEngineState
import com.dcm.jarvis.system.wake.WakeWordEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

data class ChatMessageUi(
    val id: Long,
    val role: ChatRole,
    val text: String,
    val imageUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val isError: Boolean = false
)

data class PendingAction(
    val command: LocalCommand,
    val description: String
)

enum class ListeningMode { OFF, ONCE, CONTINUOUS }

sealed interface UiEvent {
    data class OpenRoute(val route: String) : UiEvent
    data class Message(val text: String) : UiEvent
}

data class AssistantUiState(
    val phase: AssistantPhase = AssistantPhase.IDLE,
    val conversationPhase: ConversationPhase = ConversationPhase.IDLE,
    val statusDetail: String = "Sistema listo",
    val amplitude: Float = 0f,
    val transcript: String = "",
    val messages: List<ChatMessageUi> = emptyList(),
    val pending: PendingAction? = null,
    val error: String? = null,
    val online: Boolean = true,
    val busy: Boolean = false,
    val conversationId: Long = 0L,
    val ttsReady: Boolean = false,
    val listeningMode: ListeningMode = ListeningMode.OFF,
    val lastUserText: String = "",
    val lastAssistantText: String = "",
    val wakeRequested: Boolean = false,
    val wakeState: WakeEngineState = WakeEngineState.STOPPED,
    val wakeDetail: String = "Escucha por palabra clave desactivada",
    val wakeSensitivity: Float = 0.6f,
    val micTestActive: Boolean = false,
    val micLevel: Float = 0f,
    val micTestResult: String? = null,
    val localMode: Boolean = true,
    val onDeviceRecognitionAvailable: Boolean = false,
    /** Tiempos medidos, en milisegundos; -1 significa «aún sin medir». */
    val wakeToAckMs: Long = -1,
    val speechEndToProcessMs: Long = -1,
    val processToSpeechMs: Long = -1
)

/**
 * Motor del asistente: estado, comandos locales, llamadas a la IA, voz y
 * persistencia. Es único por proceso para que el servicio en primer plano y
 * la interfaz compartan exactamente el mismo estado real.
 */
class AssistantEngine(
    private val context: Context,
    private val ai: AiRepository,
    private val conversations: ConversationRepository,
    private val settingsRepository: SettingsRepository,
    private val keyStore: SecureKeyStore,
    private val speech: SpeechRecognizerManager,
    private val tts: TtsManager,
    private val actions: AndroidActionManager,
    private val locationProvider: LocationProvider,
    private val wake: WakeWordEngine,
    private val audioFocus: AudioFocusController,
    private val micMeter: MicLevelMeter,
    private val screen: ScreenAwakener,
    private val mediaSessions: MediaSessionController,
    private val scope: CoroutineScope
) {

    private companion object {
        const val SYSTEM_PROMPT_VERSION = 1

        /** Tiempo en el que el micrófono puede oír el propio saludo. */
        const val ACK_ECHO_WINDOW_MS = 2_500L

        /** Órdenes seguidas sin repetir «Jarvis» antes de volver a la palabra clave. */
        const val MAX_FOLLOW_UP_TURNS = 3

        /** Cada cuánto se comprueba que el micrófono sigue vivo. */
        const val WATCHDOG_INTERVAL_MS = 20_000L
    }

    private val _state = MutableStateFlow(AssistantUiState())
    val state: StateFlow<AssistantUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    @Volatile
    private var settings = JarvisSettings()

    private var initialized = false
    private var speechActive = false
    private var waitingForTts = false
    private var generationJob: Job? = null
    private var restartJob: Job? = null

    /** Escucha por palabra clave pedida por el usuario (ajustes o servicio). */
    @Volatile
    private var wakeRequested = false
    private var wakeCapture = false
    private var autoStartChecked = false

    /** Texto del saludo que puede colarse por el micrófono mientras suena. */
    private var ackEcho: String? = null
    private var ackEchoUntil = 0L

    /** Marcas de tiempo reales para medir la latencia del ciclo de voz. */
    private var conversationStartAt = 0L
    private var speechEndAt = 0L
    private var turnStartedAt = 0L

    /** Vigila que el micrófono siga vivo con la pantalla apagada. */
    private var watchdogJob: Job? = null

    /** Turnos seguidos sin repetir la palabra clave. */
    private var followUpTurns = 0

    /** Errores recientes con hora, para el panel de diagnóstico. */
    private val diagnosticLog = mutableListOf<String>()

    /** Pantalla apagada: lo informa el servicio en primer plano. */
    @Volatile
    private var screenOff = false

    val speechManager: SpeechRecognizerManager get() = speech
    val ttsManager: TtsManager get() = tts
    val settingsStore: SettingsRepository get() = settingsRepository
    val keys: SecureKeyStore get() = keyStore

    fun start() {
        if (initialized) return
        initialized = true
        speech.updateListener(speechListener)
        tts.onReady = { ready, _ ->
            update { it.copy(ttsReady = ready) }
            if (ready) applyTtsSettings()
        }
        tts.onSpeakingChanged = { speaking ->
            if (speaking) {
                update {
                    it.copy(
                        phase = if (wakeCapture) AssistantPhase.LISTENING else AssistantPhase.SPEAKING,
                        conversationPhase = when {
                            wakeCapture && it.conversationPhase == ConversationPhase.GREETING -> ConversationPhase.GREETING
                            wakeCapture -> ConversationPhase.LISTENING
                            else -> ConversationPhase.SPEAKING
                        },
                        statusDetail = if (wakeCapture) "Escuchando tu orden" else ConversationPhase.SPEAKING.label
                    )
                }
            } else if (waitingForTts) {
                waitingForTts = false
                onSpeechFinished()
            } else if (wakeCapture) {
                // El saludo ya terminó; el micrófono lleva abierto desde el principio.
                setConversation(ConversationPhase.LISTENING)
            }
        }
        tts.onError = { message ->
            waitingForTts = false
            ackEcho = null
            ackEchoUntil = 0L
            recordError("TTS: $message")
            update { it.copy(phase = AssistantPhase.IDLE, statusDetail = message) }
            resumeListeningAfterReply()
        }
        tts.initialize()

        scope.launch {
            settingsRepository.settings.collect { incoming ->
                settings = incoming
                applyTtsSettings()
                update {
                    it.copy(
                        online = NetworkUtils.isOnline(context),
                        wakeSensitivity = incoming.wakeSensitivity,
                        localMode = incoming.localMode,
                        onDeviceRecognitionAvailable = speech.isOnDeviceAvailable
                    )
                }
                if (!autoStartChecked) {
                    autoStartChecked = true
                    if (incoming.wakeWordEnabled && !wakeRequested && hasMicPermission()) {
                        startWakeListening()
                        ForegroundServiceController.start(context)
                    }
                }
                if (wakeRequested &&
                    _state.value.wakeState == WakeEngineState.LISTENING &&
                    kotlin.math.abs(_state.value.wakeSensitivity - incoming.wakeSensitivity) > 0.001f
                ) {
                    wake.start(incoming.wakeSensitivity)
                }
            }
        }
        scope.launch {
            wake.state.collect { snapshot ->
                val previous = _state.value.wakeState
                update {
                    it.copy(
                        wakeState = snapshot.state,
                        wakeDetail = snapshot.detail,
                        wakeSensitivity = snapshot.sensitivity
                    )
                }
                if (previous != snapshot.state && snapshot.state == WakeEngineState.MIC_ERROR) {
                    recordError("Micrófono: ${snapshot.detail}")
                }
            }
        }
        scope.launch {
            val id = withContext(Dispatchers.IO) { conversations.ensureConversation() }
            val stored = withContext(Dispatchers.IO) {
                conversations.observeMessages(id).first()
            }
            update {
                it.copy(
                    conversationId = id,
                    messages = stored.map(::toUi)
                )
            }
        }
    }

    fun refreshConnectivity() {
        update { it.copy(online = NetworkUtils.isOnline(context)) }
    }

    // ---------------------------------------------------------------- entrada

    fun sendText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        generationJob?.cancel()
        generationJob = launchSafe { handleInput(clean, fromVoice = false) }
    }

    /**
     * Lanza una tarea del asistente sin que un fallo inesperado cierre la app:
     * cualquier error se muestra como mensaje del asistente.
     */
    private fun launchSafe(block: suspend () -> Unit): Job = scope.launch {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            val message = failure.message?.takeIf { it.isNotBlank() }
                ?: "Ocurrió un error inesperado, pero JARVIS sigue en línea."
            update { it.copy(phase = AssistantPhase.ERROR, busy = false, pending = null, error = message, statusDetail = "Error") }
            runCatching { appendAssistant(message, isError = true) }
        }
    }

    fun startListening(continuous: Boolean = false) {
        if (!hasMicPermission()) {
            _events.tryEmit(UiEvent.Message("Concede el permiso de micrófono para hablar con JARVIS."))
            update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "Falta permiso de micrófono") }
            return
        }
        restartJob?.cancel()
        tts.stop()
        waitingForTts = false
        // El motor de palabra clave suelta el micrófono: dos capturas a la vez
        // hacen que el servicio de voz responda «demasiadas peticiones».
        if (wakeRequested) runCatching { wake.stop() }
        speechActive = true
        update {
            it.copy(
                phase = AssistantPhase.LISTENING,
                statusDetail = if (continuous) "Escucha continua activa" else "Escuchando…",
                transcript = "",
                error = null,
                amplitude = 0f,
                listeningMode = if (continuous) ListeningMode.CONTINUOUS else ListeningMode.ONCE
            )
        }
        speech.start(
            settings.recognizerLocale,
            settings.preferOfflineRecognition,
            settings.endOfSpeechSilenceMillis.toLong(),
            speechListener
        )
    }

    fun stopListening() {
        restartJob?.cancel()
        speechActive = false
        speech.cancel()
        if (_state.value.phase == AssistantPhase.LISTENING) {
            update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "Micrófono en pausa", amplitude = 0f) }
        }
        update { it.copy(listeningMode = ListeningMode.OFF) }
        if (wakeCapture) {
            endWakeInteraction()
            scheduleWakeRestart(delayMillis = 400)
        }
    }

    fun stopSpeaking() {
        waitingForTts = false
        tts.stop()
        update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "En silencio") }
    }

    // ------------------------------------------------------ activación por voz

    val wakeEngine: WakeWordEngine get() = wake

    /**
     * Activa la escucha por palabra clave. El motor procesa el audio en el
     * dispositivo; si falta el modelo o el permiso, el estado real lo indica.
     */
    fun startWakeListening(): Boolean {
        if (!hasMicPermission()) {
            _events.tryEmit(UiEvent.Message("Concede el permiso de micrófono para escuchar «Jarvis»."))
            update { it.copy(wakeDetail = "Falta el permiso de micrófono") }
            return false
        }
        wakeRequested = true
        restartJob?.cancel()
        if (speechActive) {
            speechActive = false
            speech.cancel()
        }
        tts.stop()
        waitingForTts = false
        ackEcho = null
        ackEchoUntil = 0L
        update {
            it.copy(
                wakeRequested = true,
                phase = AssistantPhase.IDLE,
                statusDetail = "Escuchando «Jarvis»",
                amplitude = 0f,
                listeningMode = ListeningMode.OFF
            )
        }
        wake.start(settings.wakeSensitivity)
        ensureWakeWatchdog()
        return true
    }

    /** Reintenta preparar el modelo local (por ejemplo tras un fallo de descarga). */
    fun retryWakeModel(): Boolean {
        if (!hasMicPermission()) {
            _events.tryEmit(UiEvent.Message("Concede el permiso de micrófono para preparar el motor local."))
            update { it.copy(wakeDetail = "Falta el permiso de micrófono") }
            return false
        }
        wakeRequested = true
        restartJob?.cancel()
        tts.stop()
        waitingForTts = false
        ackEcho = null
        ackEchoUntil = 0L
        update { it.copy(wakeRequested = true, statusDetail = "Preparando el motor local…") }
        wake.retry()
        ensureWakeWatchdog()
        return true
    }

    fun stopWakeListening() {
        wakeRequested = false
        wakeCapture = false
        restartJob?.cancel()
        wake.stop()
        audioFocus.release()
        update {
            it.copy(
                wakeRequested = false,
                phase = AssistantPhase.IDLE,
                statusDetail = "Escucha por palabra clave en pausa",
                amplitude = 0f
            )
        }
    }

    /**
     * Llega desde el motor cuando detecta «Jarvis». Nunca se invoca si el
     * usuario no ha activado la escucha.
     */
    fun onWakeWordDetected() {
        if (!wakeRequested) return
        scope.launch { runCatching { handleWakeWord() } }
    }

    fun testMicrophone() {
        if (_state.value.micTestActive) return
        if (!hasMicPermission()) {
            _events.tryEmit(UiEvent.Message("Concede el permiso de micrófono para probarlo."))
            return
        }
        restartJob?.cancel()
        wake.stop()
        audioFocus.release()
        if (speechActive) {
            speechActive = false
            speech.cancel()
        }
        tts.stop()
        waitingForTts = false
        ackEcho = null
        ackEchoUntil = 0L
        update {
            it.copy(
                micTestActive = true,
                micLevel = 0f,
                micTestResult = null,
                phase = AssistantPhase.IDLE,
                statusDetail = "Probando micrófono…"
            )
        }
        scope.launch {
            val outcome = micMeter.measure(5_000) { level -> update { it.copy(micLevel = level) } }
            val verdict = outcome.fold(
                onSuccess = { result ->
                    when {
                        result.peak >= 0.95f -> "Micrófono saturado: aleja el teléfono o baja el volumen."
                        result.peak < 0.06f -> "No llegó sonido: comprueba que el micrófono no esté tapado."
                        else -> "Micrófono correcto · nivel máximo ${(result.peak * 100).toInt()}%."
                    }
                },
                onFailure = { failure ->
                    when (failure.message) {
                        "mic_denied" -> "Sin permiso de micrófono."
                        "mic_busy" -> "El micrófono está ocupado por otra app."
                        else -> "No pude abrir el micrófono: ${failure.message ?: "error desconocido"}."
                    }
                }
            )
            update {
                it.copy(
                    micTestActive = false,
                    micLevel = 0f,
                    micTestResult = verdict,
                    statusDetail = verdict
                )
            }
            _events.tryEmit(UiEvent.Message(verdict))
            if (wakeRequested && _state.value.pending == null) wake.start(settings.wakeSensitivity)
        }
    }

    private suspend fun handleWakeWord(ignoreLock: Boolean = false) {
        if (_state.value.pending != null) {
            _events.tryEmit(UiEvent.Message("Tengo una acción pendiente de confirmar."))
            scheduleWakeRestart()
            return
        }
        if (wakeCapture) return
        if (!ignoreLock && !settings.wakeAnswerWhileLocked && isDeviceLocked()) {
            // El usuario desactivó las respuestas con el teléfono bloqueado.
            _events.tryEmit(
                UiEvent.Message("Teléfono bloqueado: activa «Responder con el teléfono bloqueado» en Ajustes.")
            )
            scheduleWakeRestart()
            return
        }
        ackEcho = null
        ackEchoUntil = 0L
        waitingForTts = false
        tts.stop()
        // El micrófono pasa del motor de palabra clave al reconocedor de voz.
        wake.stop()
        audioFocus.holdForWake(settings.duckMediaWhileListening)
        wakeCapture = true
        followUpTurns = 0
        conversationStartAt = SystemClock.elapsedRealtime()
        speechEndAt = 0L
        ackEcho = null
        ackEchoUntil = 0L
        // Respuesta inmediata: confirma la activación al instante sin encender
        // la pantalla; la voz llega en cuanto el motor de voz está listo.
        if (settings.wakeInstantAck) pulseFeedback()
        if (screenOff && settings.wakeScreenOnActivation) screen.lightUpBriefly()
        update {
            it.copy(
                phase = AssistantPhase.LISTENING,
                conversationPhase = ConversationPhase.GREETING,
                statusDetail = "Te escucho",
                transcript = "",
                amplitude = 0f,
                error = null
            )
        }

        val ack = settings.wakeResponse.trim()
        val canSpeakAck = ack.isNotEmpty() && settings.speakReplies && tts.isReady
        if (canSpeakAck) {
            ackEcho = ack
            ackEchoUntil = SystemClock.elapsedRealtime() + ACK_ECHO_WINDOW_MS
        }

        // Clave de la mejora: el reconocimiento arranca a la vez que el saludo.
        // Antes se esperaba a que terminara «A sus órdenes» (y 220 ms más).
        beginWakeCapture(if (canSpeakAck) ConversationPhase.GREETING else ConversationPhase.LISTENING)

        if (canSpeakAck) {
            val started = tts.speak(ack, settings.ttsRate, settings.ttsPitch, settings.ttsVoice)
            if (started) {
                update { it.copy(wakeToAckMs = SystemClock.elapsedRealtime() - conversationStartAt) }
            } else {
                ackEcho = null
                ackEchoUntil = 0L
                setConversation(ConversationPhase.LISTENING)
            }
        }
    }

    private fun beginWakeCapture(next: ConversationPhase = ConversationPhase.LISTENING) {
        if (!wakeCapture) return
        if (!hasMicPermission()) {
            _events.tryEmit(UiEvent.Message("Falta el permiso de micrófono para escuchar la orden."))
            recordError("Sin permiso de micrófono al capturar la orden")
            endWakeInteraction()
            return
        }
        restartJob?.cancel()
        speechActive = true
        update {
            it.copy(
                phase = AssistantPhase.LISTENING,
                conversationPhase = next,
                statusDetail = "Escuchando tu orden…",
                listeningMode = ListeningMode.ONCE,
                amplitude = 0f
            )
        }
        speech.start(
            settings.recognizerLocale,
            settings.preferOfflineRecognition,
            settings.endOfSpeechSilenceMillis.toLong(),
            speechListener
        )
    }

    private fun endWakeInteraction() {
        wakeCapture = false
        followUpTurns = 0
        audioFocus.release()
    }

    /**
     * Aviso del servicio en primer plano cuando la pantalla se apaga o enciende.
     * Con «Escucha con la pantalla apagada» desactivada se suelta el micrófono
     * para ahorrar batería y se retoma al encender la pantalla.
     */
    fun onScreenStateChanged(off: Boolean) {
        if (screenOff == off) return
        screenOff = off
        val busy = wakeCapture || speechActive || _state.value.pending != null
        if (off) {
            if (!settings.screenOffListening && wakeRequested && !busy) {
                wake.stop()
                update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "Escucha pausada: pantalla apagada") }
            } else if (wakeRequested && !busy) {
                // La captura no depende de la interfaz: si el sistema se llevó el
                // micrófono al apagar la pantalla, se vuelve a abrir.
                ensureWakeWatchdog()
                recordError("Pantalla apagada: mantengo la escucha")
                if (_state.value.wakeState != WakeEngineState.LISTENING) {
                    scheduleWakeRestart(delayMillis = 600)
                }
            }
        } else if (wakeRequested && !busy) {
            scheduleWakeRestart(delayMillis = 400)
        }
    }

    /** Prueba de activación desde Ajustes: recorre el mismo camino que «Jarvis». */
    fun testActivation() {
        if (!hasMicPermission()) {
            _events.tryEmit(UiEvent.Message("Falta el permiso de micrófono para probar la activación."))
            return
        }
        if (_state.value.pending != null) {
            _events.tryEmit(UiEvent.Message("Confirma la acción pendiente antes de probar la activación."))
            return
        }
        scope.launch { runCatching { handleWakeWord(ignoreLock = true) } }
    }

    private fun pulseFeedback() {
        val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator ?: return
        runCatching {
            vibrator.vibrate(VibrationEffect.createOneShot(35, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private fun isDeviceLocked(): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        return keyguard?.isKeyguardLocked == true
    }

    private fun scheduleWakeRestart(delayMillis: Long = 500) {
        if (!wakeRequested) return
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(delayMillis)
            if (wakeRequested && _state.value.pending == null && !speechActive) {
                update {
                    it.copy(
                        phase = AssistantPhase.IDLE,
                        conversationPhase = ConversationPhase.WAKE_WORD,
                        statusDetail = "Escuchando «Jarvis»",
                        listeningMode = ListeningMode.OFF
                    )
                }
                wake.start(settings.wakeSensitivity)
                ensureWakeWatchdog()
            }
        }
    }

    /**
     * Vigilancia del micrófono con la pantalla apagada. Samsung y otros
     * fabricantes suspenden el proceso o matan el hilo de audio sin avisar;
     * si el motor deja de escuchar y no hay una conversación en curso, se
     * reintenta y queda registrado en el diagnóstico.
     */
    private fun ensureWakeWatchdog() {
        if (watchdogJob?.isActive == true) return
        watchdogJob = scope.launch {
            while (isActive) {
                delay(WATCHDOG_INTERVAL_MS)
                if (!wakeRequested) continue
                val snapshot = _state.value
                val engaged = wakeCapture || speechActive || snapshot.pending != null || snapshot.busy
                if (engaged) continue
                val alive = snapshot.wakeState == WakeEngineState.LISTENING ||
                    snapshot.wakeState == WakeEngineState.STARTING ||
                    snapshot.wakeState == WakeEngineState.DOWNLOADING
                if (!alive) {
                    recordError("Micrófono sin motor de palabra clave (${snapshot.wakeState}); reintentando")
                    runCatching { wake.retry() }
                        .onFailure { failure ->
                            recordError("Reintento fallido: ${failure.message ?: "sin detalle"}")
                            runCatching { wake.start(settings.wakeSensitivity) }
                        }
                }
            }
        }
    }

    fun confirmPending(accept: Boolean) {
        val pending = _state.value.pending ?: return
        update { it.copy(pending = null, phase = AssistantPhase.THINKING, statusDetail = "Ejecutando…") }
        scope.launch {
            if (!accept) {
                val message = "Acción cancelada."
                appendAssistant(message)
                finishWithSpeech(message)
                return@launch
            }
            val result = withContext(Dispatchers.IO) { actions.execute(pending.command) }
            appendAssistant(result.message, isError = !result.success)
            result.route?.let { _events.tryEmit(UiEvent.OpenRoute(it)) }
            finishWithSpeech(VoiceResponseEngine.spokenFor(pending.command, result.success) ?: result.message)
        }
    }

    fun newConversation() {
        generationJob?.cancel()
        tts.stop()
        scope.launch {
            val id = withContext(Dispatchers.IO) { conversations.startNewConversation() }
            update {
                it.copy(
                    conversationId = id,
                    messages = emptyList(),
                    transcript = "",
                    pending = null,
                    phase = AssistantPhase.IDLE,
                    statusDetail = "Nueva conversación"
                )
            }
        }
    }

    fun clearCurrentConversation() {
        val id = _state.value.conversationId
        if (id == 0L) return
        tts.stop()
        scope.launch {
            withContext(Dispatchers.IO) { conversations.clearConversation(id) }
            update {
                it.copy(
                    messages = emptyList(),
                    transcript = "",
                    pending = null,
                    phase = AssistantPhase.IDLE,
                    statusDetail = "Conversación limpiada"
                )
            }
        }
    }

    fun deleteAllData(onDone: () -> Unit = {}) {
        tts.stop()
        scope.launch {
            withContext(Dispatchers.IO) { conversations.deleteEverything() }
            val id = withContext(Dispatchers.IO) { conversations.ensureConversation() }
            update {
                it.copy(
                    conversationId = id,
                    messages = emptyList(),
                    pending = null,
                    phase = AssistantPhase.IDLE,
                    statusDetail = "Historial borrado"
                )
            }
            onDone()
        }
    }

    // ---------------------------------------------------------------- visión

    fun analyzeImage(imageBase64: String, mimeType: String, previewUri: String?, prompt: String) {
        generationJob?.cancel()
        generationJob = launchSafe {
            update {
                it.copy(
                    phase = AssistantPhase.THINKING,
                    statusDetail = "Analizando imagen…",
                    transcript = prompt
                )
            }
            val userText = "Analiza esta imagen."
            appendMessage(ChatRole.USER, userText, previewUri)
            val history = promptHistory()
            try {
                val answer = ai.complete(
                    history = history,
                    systemPrompt = buildSystemPrompt(),
                    useVisionModel = true,
                    imageTurn = ChatTurn(
                        role = ChatRole.USER,
                        content = prompt.ifBlank { "Describe con detalle lo que ves en esta imagen." },
                        imageBase64 = imageBase64,
                        imageMimeType = mimeType
                    )
                )
                appendAssistant(answer)
                finishWithSpeech(answer)
            } catch (e: AiException) {
                val message = e.message ?: "No pude analizar la imagen."
                appendAssistant(message, isError = true)
                update { it.copy(phase = AssistantPhase.ERROR, error = message, statusDetail = "Error de visión") }
                _events.tryEmit(UiEvent.Message(message))
            }
        }
    }

    // -------------------------------------------------------------- ubicación

    suspend fun currentLocation(): PlaceFix? = withContext(Dispatchers.IO) { locationProvider.currentFix() }

    fun askAboutLocation() {
        scope.launch {
            val fix = currentLocation()
            if (fix == null) {
                _events.tryEmit(UiEvent.Message("No pude obtener la ubicación. Revisa el GPS y los permisos."))
                return@launch
            }
            val place = fix.address ?: "una zona sin dirección conocida"
            sendText(
                "Estoy en $place, coordenadas ${fix.coordinatesText}. " +
                    "¿Qué información útil puedes darme sobre este lugar?"
            )
        }
    }

    fun updateLocationInState(fix: PlaceFix?) {
        update { it.copy(statusDetail = fix?.address ?: it.statusDetail) }
    }

    // ---------------------------------------------------------------- interno

    private suspend fun handleInput(text: String, fromVoice: Boolean) {
        tts.stop()
        waitingForTts = false
        turnStartedAt = SystemClock.elapsedRealtime()
        update {
            it.copy(
                phase = AssistantPhase.THINKING,
                statusDetail = "Procesando…",
                transcript = text,
                error = null,
                pending = null,
                busy = true,
                lastUserText = text
            )
        }
        appendMessage(ChatRole.USER, text)

        when (val command = LocalCommandProcessor.process(text)) {
            LocalCommand.Unknown -> respondUnknown(text)

            is LocalCommand.Clarify -> {
                update { it.copy(phase = AssistantPhase.IDLE, busy = false, statusDetail = "Necesito una aclaración") }
                appendAssistant(command.question)
                finishWithSpeech(command.question)
            }

            LocalCommand.StopSpeaking -> {
                tts.stop()
                update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "En silencio", busy = false) }
            }

            LocalCommand.NewConversation -> {
                startConversationInline()
                update { it.copy(busy = false, phase = AssistantPhase.IDLE) }
            }

            LocalCommand.StartListening -> {
                appendAssistant("${VoiceResponseEngine.LISTENING_ON}: te escucho. Di «Jarvis» y tu orden.")
                update { it.copy(busy = false, pending = null) }
                startListening(continuous = true)
            }

            LocalCommand.StopListening -> {
                stopListening()
                val message = "${VoiceResponseEngine.LISTENING_OFF}."
                appendAssistant(message)
                finishWithSpeech(message)
            }

            else -> {
                if (command.isMediaControl && !settings.mediaVoiceControl) {
                    val message = "El control de música por voz está desactivado. " +
                        "Actívalo en Ajustes › Control multimedia y activación."
                    appendAssistant(message, isError = true)
                    update { it.copy(phase = AssistantPhase.IDLE, busy = false, statusDetail = "Control multimedia desactivado") }
                    finishWithSpeech(message)
                } else if (command.requiresConfirmation) {
                    update {
                        it.copy(
                            phase = AssistantPhase.IDLE,
                            busy = false,
                            statusDetail = "Esperando confirmación",
                            pending = PendingAction(command, describe(command))
                        )
                    }
                    speakInternal("Necesito tu confirmación en la pantalla para continuar.")
                } else {
                    setConversation(ConversationPhase.EXECUTING)
                    val result = withContext(Dispatchers.IO) { actions.execute(command) }
                    appendAssistant(result.message, isError = !result.success)
                    result.route?.let { _events.tryEmit(UiEvent.OpenRoute(it)) }
                    finishWithSpeech(VoiceResponseEngine.spokenFor(command, result.success) ?: result.message)
                }
            }
        }
    }

    /**
     * Modo local: ninguna frase se envía fuera del teléfono. Si el usuario
     * activó la IA opcional, la frase continúa hacia el proveedor configurado.
     */
    private suspend fun respondUnknown(text: String) {
        if (!settings.localMode) {
            askAi(text)
            return
        }
        val message = "No he entendido el comando. En modo local ejecuto órdenes del teléfono sin Internet ni claves: " +
            "«abre WhatsApp», «sube el volumen», «pausa la música», «enciende la linterna», «cuánta batería tengo», " +
            "«dime la hora» o «inicia el modo escucha». Para conversación libre, activa la IA opcional en Ajustes."
        update { it.copy(phase = AssistantPhase.IDLE, busy = false, statusDetail = "Modo local") }
        appendAssistant(message, isError = true)
        speakInternal(VoiceResponseEngine.NOT_UNDERSTOOD)
    }

    private suspend fun startConversationInline() {
        val id = withContext(Dispatchers.IO) { conversations.startNewConversation() }
        update {
            it.copy(
                conversationId = id,
                messages = emptyList(),
                transcript = "",
                pending = null,
                statusDetail = "Nueva conversación",
                phase = AssistantPhase.IDLE
            )
        }
    }

    private suspend fun askAi(text: String) {
        if (!settings.hasActiveKey) {
            val message = "Aún no hay una clave API configurada. Ábrela en Ajustes › Inteligencia artificial para conversar con la IA. " +
                "Mientras tanto puedo ejecutar comandos del teléfono: «abre WhatsApp», «enciende la linterna» o «dime la hora»."
            update { it.copy(phase = AssistantPhase.IDLE, busy = false, statusDetail = "IA sin configurar") }
            appendAssistant(message, isError = true)
            return
        }
        val history = promptHistory()
        try {
            val answer = ai.complete(history, buildSystemPrompt())
            appendAssistant(answer)
            update { it.copy(busy = false) }
            finishWithSpeech(answer)
        } catch (e: AiException) {
            val message = e.message ?: "No pude contactar con el proveedor de IA."
            appendAssistant(message, isError = true)
            update {
                it.copy(
                    phase = AssistantPhase.ERROR,
                    error = message,
                    busy = false,
                    statusDetail = "Error de IA"
                )
            }
            _events.tryEmit(UiEvent.Message(message))
            tts.stop()
        }
    }

    private fun promptHistory(): List<ChatTurn> {
        val limit = settings.contextWindow.coerceIn(0, 40)
        return _state.value.messages
            .filterNot { it.isError }
            .takeLast(limit)
            .map { ChatTurn(role = it.role, content = it.text) }
    }

    private fun appendMessage(
        role: ChatRole,
        text: String,
        imageUri: String? = null,
        isError: Boolean = false
    ) {
        val message = ChatMessageUi(
            id = System.nanoTime(),
            role = role,
            text = text,
            imageUri = imageUri,
            isError = isError
        )
        update {
            it.copy(
                messages = it.messages + message,
                lastAssistantText = if (role == ChatRole.ASSISTANT) text else it.lastAssistantText
            )
        }
        if (settings.saveHistory) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        val id = _state.value.conversationId.takeIf { it > 0 } ?: conversations.ensureConversation()
                        conversations.append(id, role, text, imageUri)
                    }
                }
            }
        }
    }

    private fun appendAssistant(text: String, isError: Boolean = false) {
        appendMessage(ChatRole.ASSISTANT, text, isError = isError)
    }

    private fun finishWithSpeech(text: String) {
        update { it.copy(busy = false, pending = null) }
        speakInternal(text)
    }

    private fun speakInternal(text: String) {
        val clean = cleanForSpeech(text)
        if (!settings.speakReplies || !tts.isReady || clean.isBlank()) {
            update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "Listo") }
            resumeListeningAfterReply()
            return
        }
        waitingForTts = true
        val started = tts.speak(clean, settings.ttsRate, settings.ttsPitch, settings.ttsVoice)
        if (started) {
            val replyMs = if (turnStartedAt > 0) SystemClock.elapsedRealtime() - turnStartedAt else -1L
            turnStartedAt = 0L
            setConversation(ConversationPhase.SPEAKING, "Respondiendo")
            if (replyMs >= 0) update { it.copy(processToSpeechMs = replyMs) }
        } else {
            waitingForTts = false
            update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "Listo") }
            resumeListeningAfterReply()
        }
    }

    private fun onSpeechFinished() {
        update { it.copy(phase = AssistantPhase.IDLE, statusDetail = "Listo") }
        resumeListeningAfterReply()
    }

    /**
     * Tras responder: si el usuario tiene la activación por voz encendida,
     * suelta el foco de audio (la música vuelve a su volumen) y regresa al
     * motor de palabra clave. Con «conversación continua» el micrófono sigue
     * abierto para la siguiente orden sin repetir «Jarvis».
     */
    private fun resumeListeningAfterReply() {
        val followUp = wakeCapture && settings.continuousConversation &&
            followUpTurns < MAX_FOLLOW_UP_TURNS && _state.value.pending == null
        if (followUp) {
            followUpTurns++
            ackEcho = null
            ackEchoUntil = 0L
            beginWakeCapture(ConversationPhase.LISTENING)
            return
        }
        endWakeInteraction()
        if (wakeRequested) {
            if (_state.value.pending != null) return
            update { it.copy(listeningMode = ListeningMode.OFF) }
            scheduleWakeRestart()
            return
        }
        resumeContinuousIfNeeded()
    }

    private fun resumeContinuousIfNeeded() {
        val mode = _state.value.listeningMode
        val shouldContinue = mode == ListeningMode.CONTINUOUS &&
            settings.continuousListening &&
            _state.value.pending == null
        if (!shouldContinue) {
            if (mode == ListeningMode.ONCE) update { it.copy(listeningMode = ListeningMode.OFF) }
            return
        }
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(700)
            if (_state.value.phase == AssistantPhase.IDLE && _state.value.listeningMode == ListeningMode.CONTINUOUS) {
                startListening(continuous = true)
            }
        }
    }

    private fun applyTtsSettings() {
        tts.setRate(settings.ttsRate)
        tts.setPitch(settings.ttsPitch)
        settings.ttsVoice?.let { tts.selectVoice(it) }
    }

    private fun buildSystemPrompt(): String {
        val now = LocalDateTime.now()
        val fecha = now.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy, HH:mm", Locale("es", "ES")))
        val battery = batteryLevel()
        val red = if (NetworkUtils.isOnline(context)) "con conexión" else "sin conexión"
        return """
            Eres DCM JARVIS, el asistente personal de DCM en un teléfono Android.
            Hablas siempre en español neutro, con tono seguro, cercano y algo cinematográfico, sin emojis.
            Respuestas breves: dos o tres frases salvo que pidan detalle o un paso a paso.
            Contexto del dispositivo: $fecha; batería al $battery%; $red.
            Puedes razonar sobre el teléfono, pero la app ejecuta los comandos locales (abrir apps, llamar,
            mensajes, linterna, cámara, ubicación, música, búsqueda web) antes de llamarte.
            Nunca afirmes haber ejecutado una acción del teléfono: si no aparece confirmada, di que no se ejecutó.
            Si falta un dato (contacto, ubicación), pídelo. Prioriza la privacidad del usuario.
        """.trimIndent()
    }

    private fun batteryLevel(): Int {
        val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    }

    private fun cleanForSpeech(text: String): String = text
        .replace(Regex("```[\\s\\S]*?```"), " bloque de código omitido. ")
        .replace(Regex("[*_#>`]"), "")
        .replace(Regex("\\[(.*?)\\]\\((.*?)\\)"), "$1")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun describe(command: LocalCommand): String = when (command) {
        is LocalCommand.CallContact -> "Voy a llamar a ${command.contactName}."
        is LocalCommand.SendMessage -> "Voy a abrir un mensaje para ${command.contactName}" +
            (if (command.message.isNotBlank()) " con el texto: «${command.message}»." else ".")
        else -> "Voy a ejecutar esta acción."
    }

    // ------------------------------------------------------------ diagnóstico

    /** Estado real de cada subsistema para el panel de ajustes. */
    fun diagnostics(): SystemDiagnostics {
        val state = _state.value
        val wakeSnapshot = wake.state.value
        val speechStats = speech.stats()
        val micGranted = hasMicPermission()
        val wakeAlive = wakeSnapshot.state == WakeEngineState.LISTENING
        val serviceRunning = JarvisForegroundService.running

        val audioRecord = when {
            !micGranted -> "Sin permiso de micrófono"
            wakeSnapshot.microphoneOpen -> "Abierto · ${wakeSnapshot.audioPath.ifBlank { "sin efectos" }}"
            speechStats.active -> "Reconocimiento de voz activo"
            else -> "Cerrado"
        }

        val rows = listOf(
            DiagnosticRow(
                "Palabra clave",
                "${wakeSnapshot.state.name} · ${wakeSnapshot.engineName}",
                wakeAlive || !state.wakeRequested
            ),
            DiagnosticRow("Micrófono", if (micGranted) "Permiso concedido" else "FALTA el permiso", micGranted),
            DiagnosticRow(
                "AudioRecord",
                audioRecord,
                micGranted && (wakeSnapshot.microphoneOpen || speechStats.active || !state.wakeRequested)
            ),
            DiagnosticRow(
                "Reconocimiento local",
                "${speechStats.sessions} sesiones · sin conexión ${if (speechStats.onDevice) "sí" else "no"}" +
                    (speechStats.lastError?.let { " · último error: $it" } ?: ""),
                speechStats.lastError == null
            ),
            DiagnosticRow(
                "VAD / fin de frase",
                "${speechStats.silenceMillis} ms de silencio configurados",
                speechStats.silenceMillis >= 400
            ),
            DiagnosticRow(
                "Servicio en primer plano",
                if (serviceRunning) "Activo" else "Detenido",
                serviceRunning || !state.wakeRequested
            ),
            DiagnosticRow(
                "Pantalla apagada",
                if (screenOff) {
                    if (settings.screenOffListening) "Apagada · sigo escuchando" else "Apagada · escucha pausada"
                } else {
                    if (settings.screenOffListening) "Encendida · escucharé al apagarla"
                    else "Encendida · no escucharé al apagarla"
                },
                !screenOff || settings.screenOffListening
            ),
            DiagnosticRow(
                "Audio multimedia",
                "${mediaSessions.activeSummary()} · foco ${if (audioFocus.isHolding) "atenuado" else "libre"}",
                true
            ),
            DiagnosticRow("Modelo local", wakeSnapshot.detail, wakeAlive || !state.wakeRequested),
            DiagnosticRow("Fase de conversación", state.conversationPhase.label, true)
        )

        val timings = listOf(
            DiagnosticRow("Saludo tras «Jarvis»", formatMs(state.wakeToAckMs), state.wakeToAckMs in 0..300),
            DiagnosticRow("Fin de voz → orden", formatMs(state.speechEndToProcessMs), state.speechEndToProcessMs in 0..1_500),
            DiagnosticRow("Orden → primera voz", formatMs(state.processToSpeechMs), state.processToSpeechMs in 0..2_000)
        )

        val errors = synchronized(diagnosticLog) { diagnosticLog.toList() }
        return SystemDiagnostics(
            phase = state.conversationPhase.label,
            rows = rows,
            timings = timings,
            errors = errors
        )
    }

    /** Prueba automática: comprueba cada pieza y devuelve el informe tal cual. */
    suspend fun runSelfTest(): String {
        val wakeSnapshot = wake.state.value
        val speechStats = speech.stats()
        val checks = buildList {
            add(if (hasMicPermission()) "Micrófono: permiso concedido" else "Micrófono: FALTA el permiso")
            add(if (tts.isReady) "Voz: motor listo" else "Voz: motor no disponible")
            add(if (speech.isAvailable) "Reconocimiento: disponible" else "Reconocimiento: no disponible")
            add(
                if (speech.isOnDeviceAvailable) "Reconocimiento sin conexión: disponible"
                else "Reconocimiento sin conexión: no disponible"
            )
            add("Palabra clave: ${wakeSnapshot.state.name} (${wakeSnapshot.detail})")
            add("Fin de frase: ${settings.endOfSpeechSilenceMillis} ms")
            add("Sesiones de voz: ${speechStats.sessions}")
            add("Servicio en primer plano: ${if (JarvisForegroundService.running) "activo" else "detenido"}")
            add("Multimedia: ${mediaSessions.activeSummary()}")
        }
        recordError("Prueba automática del sistema")
        return checks.joinToString("\n")
    }

    private fun formatMs(value: Long): String = if (value < 0) "sin medir" else "$value ms"

    private fun hasMicPermission(): Boolean = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    private fun update(transform: (AssistantUiState) -> AssistantUiState) {
        _state.value = transform(_state.value)
    }

    private fun toUi(entity: MessageEntity): ChatMessageUi = ChatMessageUi(
        id = entity.id,
        role = if (entity.role == "user") ChatRole.USER else ChatRole.ASSISTANT,
        text = entity.content,
        imageUri = entity.imageUri,
        createdAt = entity.createdAt
    )

    private val speechListener = object : SpeechRecognizerManager.Listener {
        override fun onReadyForSpeech() {
            update {
                it.copy(
                    phase = AssistantPhase.LISTENING,
                    statusDetail = "Escuchando…",
                    amplitude = 0f,
                    error = null
                )
            }
        }

        override fun onRmsChanged(level: Float) {
            update { it.copy(amplitude = level) }
        }

        override fun onPartialResult(text: String) {
            if (isAckEcho(text)) return
            update { it.copy(transcript = text) }
        }

        override fun onEndOfSpeech() {
            speechEndAt = SystemClock.elapsedRealtime()
            update {
                it.copy(
                    conversationPhase = ConversationPhase.PROCESSING,
                    phase = AssistantPhase.THINKING,
                    statusDetail = "Fin de voz: preparando la orden"
                )
            }
        }

        override fun onFinalResult(text: String) {
            speechActive = false
            if (wakeCapture && isAckEcho(text)) {
                // El micrófono oyó el propio «A sus órdenes»: no es una orden.
                ackEcho = null
                ackEchoUntil = 0L
                update { it.copy(transcript = "", amplitude = 0f) }
                beginWakeCapture(ConversationPhase.LISTENING)
                return
            }
            val recognizedAt = SystemClock.elapsedRealtime()
            val latency = if (speechEndAt > 0) recognizedAt - speechEndAt else -1L
            ackEcho = null
            ackEchoUntil = 0L
            update {
                it.copy(
                    amplitude = 0f,
                    transcript = text,
                    conversationPhase = ConversationPhase.PROCESSING,
                    phase = AssistantPhase.THINKING,
                    statusDetail = ConversationPhase.PROCESSING.label,
                    speechEndToProcessMs = if (latency >= 0) latency else it.speechEndToProcessMs
                )
            }
            generationJob?.cancel()
            generationJob = launchSafe { handleInput(text, fromVoice = true) }
        }

        override fun onError(message: String, recoverable: Boolean) {
            speechActive = false
            recordError(message)
            val continuous = _state.value.listeningMode == ListeningMode.CONTINUOUS
            val wakeInteraction = wakeCapture
            update {
                it.copy(
                    amplitude = 0f,
                    phase = if (recoverable) AssistantPhase.IDLE else AssistantPhase.ERROR,
                    conversationPhase = ConversationPhase.IDLE,
                    statusDetail = message,
                    error = if (!recoverable) message else null
                )
            }
            if (wakeInteraction) {
                endWakeInteraction()
                update { it.copy(listeningMode = ListeningMode.OFF) }
                if (!recoverable) _events.tryEmit(UiEvent.Message(message))
                scheduleWakeRestart(delayMillis = if (recoverable) 900 else 1_500)
                return
            }
            if (continuous && recoverable && settings.continuousListening) {
                restartJob?.cancel()
                restartJob = scope.launch {
                    delay(1_200)
                    if (_state.value.listeningMode == ListeningMode.CONTINUOUS) startListening(continuous = true)
                }
            } else {
                update { it.copy(listeningMode = ListeningMode.OFF) }
            }
            if (!recoverable) _events.tryEmit(UiEvent.Message(message))
        }
    }

    private fun isAckEcho(text: String): Boolean {
        val expected = ackEcho ?: return false
        if (SystemClock.elapsedRealtime() > ackEchoUntil) return false
        return IntentText.isAckEcho(text, expected)
    }

    private fun setConversation(next: ConversationPhase, detail: String = next.label) {
        update { it.copy(conversationPhase = next, phase = next.uiPhase, statusDetail = detail) }
    }

    private fun recordError(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        synchronized(diagnosticLog) {
            diagnosticLog.add("$stamp · $message")
            while (diagnosticLog.size > 12) diagnosticLog.removeAt(0)
        }
    }

    /** Lo usa el servicio en primer plano cuando detecta que el motor cayó. */
    fun recordServiceError(message: String) = recordError(message)
}
