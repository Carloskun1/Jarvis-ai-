package com.dcm.jarvis.ui

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.speech.tts.Voice
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dcm.jarvis.JarvisApplication
import com.dcm.jarvis.data.prefs.JarvisSettings
import com.dcm.jarvis.domain.ai.AiProviderId
import com.dcm.jarvis.domain.assistant.AssistantUiState
import com.dcm.jarvis.domain.assistant.SystemDiagnostics
import com.dcm.jarvis.domain.assistant.UiEvent
import com.dcm.jarvis.system.device.ImageEncoder
import com.dcm.jarvis.system.device.PlaceFix
import com.dcm.jarvis.system.service.ForegroundServiceController
import com.dcm.jarvis.system.wake.WakeWordEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class JarvisViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as JarvisApplication).container

    val engine = container.engine
    val state: StateFlow<AssistantUiState> = engine.state
    val events: kotlinx.coroutines.flow.SharedFlow<UiEvent> = engine.events

    val settings: StateFlow<JarvisSettings> = container.settingsRepository.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        JarvisSettings()
    )

    val location = MutableStateFlow<PlaceFix?>(null)
    val locating = MutableStateFlow(false)
    val imageBusy = MutableStateFlow(false)
    val imageResult = MutableStateFlow<String?>(null)
    val voices = MutableStateFlow<List<Voice>>(emptyList())

    fun send(text: String) = engine.sendText(text)

    fun listen() = engine.startListening(continuous = false)

    fun stopListening() = engine.stopListening()

    fun stopSpeaking() = engine.stopSpeaking()

    fun confirm(accept: Boolean) = engine.confirmPending(accept)

    fun newConversation() = engine.newConversation()

    fun clearConversation() = engine.clearCurrentConversation()

    fun deleteAllData() = engine.deleteAllData()

    fun refreshVoices() {
        voices.value = engine.ttsManager.availableVoices()
    }

    fun testVoice() {
        val s = settings.value
        engine.ttsManager.speak(
            "Hola. Soy DCM JARVIS. Voz en español, lista para asistirte.",
            s.ttsRate,
            s.ttsPitch,
            s.ttsVoice
        )
    }

    fun saveApiKey(provider: AiProviderId, apiKey: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            val cleaned = apiKey.trim()
            withContext(Dispatchers.IO) { container.keyStore.save(container.aiRepository.keyName(provider), cleaned) }
            container.settingsRepository.setHasKey(provider, cleaned.isNotBlank())
            onDone()
        }
    }

    fun hasKey(provider: AiProviderId): Boolean =
        !container.keyStore.read(container.aiRepository.keyName(provider)).isNullOrBlank()

    fun clearKey(provider: AiProviderId) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.keyStore.delete(container.aiRepository.keyName(provider)) }
            container.settingsRepository.setHasKey(provider, false)
        }
    }

    fun setProvider(provider: AiProviderId) = viewModelScope.launch {
        container.settingsRepository.setProvider(provider)
    }

    fun setBaseUrl(value: String) = viewModelScope.launch { container.settingsRepository.setBaseUrl(value) }
    fun setModel(value: String) = viewModelScope.launch { container.settingsRepository.setModel(value) }
    fun setVisionModel(value: String) = viewModelScope.launch { container.settingsRepository.setVisionModel(value) }
    fun setGeminiModel(value: String) = viewModelScope.launch { container.settingsRepository.setGeminiModel(value) }
    fun setGeminiVisionModel(value: String) = viewModelScope.launch { container.settingsRepository.setGeminiVisionModel(value) }
    fun setTemperature(value: Float) = viewModelScope.launch { container.settingsRepository.setTemperature(value) }
    fun setContextWindow(value: Int) = viewModelScope.launch { container.settingsRepository.setContextWindow(value) }
    fun setSpeakReplies(value: Boolean) = viewModelScope.launch { container.settingsRepository.setSpeakReplies(value) }
    fun setLocalMode(value: Boolean) = viewModelScope.launch { container.settingsRepository.setLocalMode(value) }
    fun setPreferOfflineRecognition(value: Boolean) = viewModelScope.launch {
        container.settingsRepository.setPreferOfflineRecognition(value)
    }
    fun setTtsRate(value: Float) = viewModelScope.launch { container.settingsRepository.setTtsRate(value) }
    fun setTtsPitch(value: Float) = viewModelScope.launch { container.settingsRepository.setTtsPitch(value) }
    fun setTtsVoice(value: String?) = viewModelScope.launch { container.settingsRepository.setTtsVoice(value) }
    fun setLocale(value: String) = viewModelScope.launch { container.settingsRepository.setRecognizerLocale(value) }
    fun setSaveHistory(value: Boolean) = viewModelScope.launch { container.settingsRepository.setSaveHistory(value) }

    fun setContinuousListening(value: Boolean) =
        viewModelScope.launch { container.settingsRepository.setContinuousListening(value) }

    fun setEndOfSpeechSilence(value: Int) =
        viewModelScope.launch { container.settingsRepository.setEndOfSpeechSilence(value) }

    fun setContinuousConversation(value: Boolean) =
        viewModelScope.launch { container.settingsRepository.setContinuousConversation(value) }

    // ------------------------------------------------------------ diagnóstico

    val diagnostics = MutableStateFlow<SystemDiagnostics?>(null)
    val selfTestRunning = MutableStateFlow(false)
    val selfTestReport = MutableStateFlow<String?>(null)

    /** Lee el estado real de cada subsistema de voz, sin caché. */
    fun refreshDiagnostics() {
        diagnostics.value = engine.diagnostics()
    }

    fun runSelfTest() {
        if (selfTestRunning.value) return
        viewModelScope.launch {
            selfTestRunning.value = true
            selfTestReport.value = withContext(Dispatchers.Default) { engine.runSelfTest() }
            selfTestRunning.value = false
            refreshDiagnostics()
        }
    }

    fun setWakeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setWakeWordEnabled(enabled)
            val context = getApplication<Application>()
            if (enabled) {
                if (engine.startWakeListening()) ForegroundServiceController.start(context)
            } else {
                ForegroundServiceController.stop(context)
                engine.stopWakeListening()
            }
        }
    }

    fun retryWakeModel() {
        viewModelScope.launch {
            engine.retryWakeModel()
        }
    }

    fun setWakeSensitivity(value: Float) =
        viewModelScope.launch { container.settingsRepository.setWakeSensitivity(value) }

    fun setWakeResponse(value: String) =
        viewModelScope.launch { container.settingsRepository.setWakeResponse(value) }

    fun setDuckMedia(value: Boolean) =
        viewModelScope.launch { container.settingsRepository.setDuckMediaWhileListening(value) }

    fun setWakeAnswerLocked(value: Boolean) =
        viewModelScope.launch { container.settingsRepository.setWakeAnswerWhileLocked(value) }

    fun testMicrophone() = engine.testMicrophone()

    /** Prueba audible del sistema: dice la respuesta de activación sin consultar a Gemini. */
    fun testWakeResponse() {
        val s = settings.value
        val text = s.wakeResponse.ifBlank { "A sus órdenes" }
        engine.ttsManager.speak(text, s.ttsRate, s.ttsPitch, s.ttsVoice)
    }

    fun openBatterySettings() {
        val intent = android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
    }

    fun refreshLocation() {
        viewModelScope.launch {
            locating.value = true
            val fix = engine.currentLocation()
            location.value = fix
            locating.value = false
        }
    }

    fun askAboutLocation() = engine.askAboutLocation()

    fun openUrl(url: String) {
        container.mediaLauncher.openUrl(url)
    }

    fun openAppSettings() {
        val intent = android.content.Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.fromParts("package", getApplication<Application>().packageName, null)
        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { getApplication<Application>().startActivity(intent) }
    }

    fun analyzeImage(uri: Uri) {
        viewModelScope.launch {
            imageBusy.value = true
            imageResult.value = null
            val encoded = withContext(Dispatchers.IO) {
                ImageEncoder.encode(getApplication(), uri)
            }
            if (encoded == null) {
                imageBusy.value = false
                imageResult.value = "No pude leer la foto capturada."
                return@launch
            }
            engine.analyzeImage(
                imageBase64 = encoded.base64,
                mimeType = encoded.mimeType,
                previewUri = encoded.previewUri,
                prompt = "Describe con precisión lo que ves: objetos, personas, lugares, texto visible y cualquier detalle útil."
            )
            imageBusy.value = false
            imageResult.value = engine.state.value.lastAssistantText
        }
    }

    fun mediaVolume(): Int {
        val audio = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC)
    }

    fun maxMediaVolume(): Int {
        val audio = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    }

    fun setMediaVolume(value: Int) {
        val audio = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
        runCatching { audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0) }
    }
}
