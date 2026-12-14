package com.dcm.jarvis.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.dcm.jarvis.domain.ai.AiProviderId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "jarvis_settings")

data class JarvisSettings(
    val provider: AiProviderId = AiProviderId.OPENAI_COMPATIBLE,
    val baseUrl: String = "https://api.openai.com/v1",
    val model: String = "gpt-4o-mini",
    val visionModel: String = "gpt-4o-mini",
    val geminiModel: String = "gemini-2.0-flash",
    val geminiVisionModel: String = "gemini-2.0-flash",
    val temperature: Float = 0.7f,
    val contextWindow: Int = 12,
    val speakReplies: Boolean = true,
    val ttsRate: Float = 1f,
    val ttsPitch: Float = 1f,
    val ttsVoice: String? = null,
    val recognizerLocale: String = "es-ES",
    val preferOfflineRecognition: Boolean = true,
    val localMode: Boolean = true,
    val continuousListening: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val wakeSensitivity: Float = 0.6f,
    val wakeResponse: String = "A sus órdenes",
    val duckMediaWhileListening: Boolean = true,
    val wakeAnswerWhileLocked: Boolean = true,
    val screenOffListening: Boolean = true,
    val mediaVoiceControl: Boolean = true,
    val wakeInstantAck: Boolean = true,
    val wakeScreenOnActivation: Boolean = false,
    /** Silencio (ms) que cierra la frase dictada. Menos = responde antes. */
    val endOfSpeechSilenceMillis: Int = 900,
    /** Tras responder, sigue escuchando sin repetir «Jarvis». */
    val continuousConversation: Boolean = true,
    val saveHistory: Boolean = true,
    val hasOpenAiKey: Boolean = false,
    val hasGeminiKey: Boolean = false
) {
    val activeModel: String
        get() = if (provider == AiProviderId.GEMINI) geminiModel else model
    val activeVisionModel: String
        get() = if (provider == AiProviderId.GEMINI) geminiVisionModel else visionModel
    val hasActiveKey: Boolean
        get() = if (provider == AiProviderId.GEMINI) hasGeminiKey else hasOpenAiKey
}

/** Ajustes persistentes de la app. Las claves API viven cifradas aparte. */
class SettingsRepository(private val context: Context) {

    private val store = context.settingsDataStore

    val settings: Flow<JarvisSettings> = store.data.map { prefs ->
        JarvisSettings(
            provider = runCatching {
                AiProviderId.valueOf(prefs[Keys.PROVIDER] ?: AiProviderId.OPENAI_COMPATIBLE.name)
            }.getOrDefault(AiProviderId.OPENAI_COMPATIBLE),
            baseUrl = prefs[Keys.BASE_URL] ?: "https://api.openai.com/v1",
            model = prefs[Keys.MODEL] ?: "gpt-4o-mini",
            visionModel = prefs[Keys.VISION_MODEL] ?: "gpt-4o-mini",
            geminiModel = prefs[Keys.GEMINI_MODEL] ?: "gemini-2.0-flash",
            geminiVisionModel = prefs[Keys.GEMINI_VISION_MODEL] ?: "gemini-2.0-flash",
            temperature = prefs[Keys.TEMPERATURE] ?: 0.7f,
            contextWindow = prefs[Keys.CONTEXT_WINDOW] ?: 12,
            speakReplies = prefs[Keys.SPEAK_REPLIES] ?: true,
            ttsRate = prefs[Keys.TTS_RATE] ?: 1f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 1f,
            ttsVoice = prefs[Keys.TTS_VOICE],
            recognizerLocale = prefs[Keys.RECOGNIZER_LOCALE] ?: "es-ES",
            preferOfflineRecognition = prefs[Keys.PREFER_OFFLINE] ?: true,
            localMode = prefs[Keys.LOCAL_MODE] ?: true,
            continuousListening = prefs[Keys.CONTINUOUS] ?: false,
            wakeWordEnabled = prefs[Keys.WAKE_ENABLED] ?: false,
            wakeSensitivity = prefs[Keys.WAKE_SENSITIVITY] ?: 0.6f,
            wakeResponse = prefs[Keys.WAKE_RESPONSE] ?: "A sus órdenes",
            duckMediaWhileListening = prefs[Keys.WAKE_DUCK] ?: true,
            wakeAnswerWhileLocked = prefs[Keys.WAKE_LOCKED] ?: true,
            screenOffListening = prefs[Keys.SCREEN_OFF_LISTEN] ?: true,
            mediaVoiceControl = prefs[Keys.MEDIA_VOICE] ?: true,
            wakeInstantAck = prefs[Keys.WAKE_INSTANT_ACK] ?: true,
            wakeScreenOnActivation = prefs[Keys.WAKE_SCREEN_ON] ?: false,
            endOfSpeechSilenceMillis = prefs[Keys.END_OF_SPEECH_SILENCE] ?: 900,
            continuousConversation = prefs[Keys.CONTINUOUS_CONVERSATION] ?: true,
            saveHistory = prefs[Keys.SAVE_HISTORY] ?: true,
            hasOpenAiKey = prefs[Keys.HAS_OPENAI_KEY] ?: false,
            hasGeminiKey = prefs[Keys.HAS_GEMINI_KEY] ?: false
        )
    }

    suspend fun setProvider(provider: AiProviderId) = edit { it[Keys.PROVIDER] = provider.name }

    suspend fun setBaseUrl(url: String) = edit { it[Keys.BASE_URL] = url.trim() }

    suspend fun setModel(model: String) = edit { it[Keys.MODEL] = model.trim() }

    suspend fun setVisionModel(model: String) = edit { it[Keys.VISION_MODEL] = model.trim() }

    suspend fun setGeminiModel(model: String) = edit { it[Keys.GEMINI_MODEL] = model.trim() }

    suspend fun setGeminiVisionModel(model: String) = edit { it[Keys.GEMINI_VISION_MODEL] = model.trim() }

    suspend fun setTemperature(value: Float) = edit { it[Keys.TEMPERATURE] = value }

    suspend fun setContextWindow(value: Int) = edit { it[Keys.CONTEXT_WINDOW] = value }

    suspend fun setSpeakReplies(value: Boolean) = edit { it[Keys.SPEAK_REPLIES] = value }

    suspend fun setTtsRate(value: Float) = edit { it[Keys.TTS_RATE] = value }

    suspend fun setTtsPitch(value: Float) = edit { it[Keys.TTS_PITCH] = value }

    suspend fun setTtsVoice(voice: String?) = edit {
        if (voice == null) it.remove(Keys.TTS_VOICE) else it[Keys.TTS_VOICE] = voice
    }

    suspend fun setRecognizerLocale(locale: String) = edit { it[Keys.RECOGNIZER_LOCALE] = locale }

    suspend fun setContinuousListening(value: Boolean) = edit { it[Keys.CONTINUOUS] = value }

    suspend fun setPreferOfflineRecognition(value: Boolean) = edit { it[Keys.PREFER_OFFLINE] = value }

    suspend fun setLocalMode(value: Boolean) = edit { it[Keys.LOCAL_MODE] = value }

    suspend fun setSaveHistory(value: Boolean) = edit { it[Keys.SAVE_HISTORY] = value }

    suspend fun setWakeWordEnabled(value: Boolean) = edit { it[Keys.WAKE_ENABLED] = value }

    suspend fun setWakeSensitivity(value: Float) =
        edit { it[Keys.WAKE_SENSITIVITY] = value.coerceIn(0.1f, 0.95f) }

    suspend fun setWakeResponse(value: String) = edit { it[Keys.WAKE_RESPONSE] = value.trim() }

    suspend fun setDuckMediaWhileListening(value: Boolean) = edit { it[Keys.WAKE_DUCK] = value }

    suspend fun setWakeAnswerWhileLocked(value: Boolean) = edit { it[Keys.WAKE_LOCKED] = value }

    suspend fun setScreenOffListening(value: Boolean) = edit { it[Keys.SCREEN_OFF_LISTEN] = value }

    suspend fun setMediaVoiceControl(value: Boolean) = edit { it[Keys.MEDIA_VOICE] = value }

    suspend fun setWakeInstantAck(value: Boolean) = edit { it[Keys.WAKE_INSTANT_ACK] = value }

    suspend fun setWakeScreenOnActivation(value: Boolean) = edit { it[Keys.WAKE_SCREEN_ON] = value }

    suspend fun setEndOfSpeechSilence(value: Int) =
        edit { it[Keys.END_OF_SPEECH_SILENCE] = value.coerceIn(400, 2_500) }

    suspend fun setContinuousConversation(value: Boolean) = edit { it[Keys.CONTINUOUS_CONVERSATION] = value }

    suspend fun setHasKey(provider: AiProviderId, present: Boolean) = edit {
        when (provider) {
            AiProviderId.GEMINI -> it[Keys.HAS_GEMINI_KEY] = present
            AiProviderId.OPENAI_COMPATIBLE -> it[Keys.HAS_OPENAI_KEY] = present
        }
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        store.edit { block(it) }
    }

    private object Keys {
        val PROVIDER = stringPreferencesKey("provider")
        val BASE_URL = stringPreferencesKey("base_url")
        val MODEL = stringPreferencesKey("model")
        val VISION_MODEL = stringPreferencesKey("vision_model")
        val GEMINI_MODEL = stringPreferencesKey("gemini_model")
        val GEMINI_VISION_MODEL = stringPreferencesKey("gemini_vision_model")
        val TEMPERATURE = floatPreferencesKey("temperature")
        val CONTEXT_WINDOW = intPreferencesKey("context_window")
        val SPEAK_REPLIES = booleanPreferencesKey("speak_replies")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_VOICE = stringPreferencesKey("tts_voice")
        val RECOGNIZER_LOCALE = stringPreferencesKey("recognizer_locale")
        val PREFER_OFFLINE = booleanPreferencesKey("prefer_offline_recognition")
        val LOCAL_MODE = booleanPreferencesKey("local_mode")
        val CONTINUOUS = booleanPreferencesKey("continuous_listening")
        val WAKE_ENABLED = booleanPreferencesKey("wake_enabled")
        val WAKE_SENSITIVITY = floatPreferencesKey("wake_sensitivity")
        val WAKE_RESPONSE = stringPreferencesKey("wake_response")
        val WAKE_DUCK = booleanPreferencesKey("wake_duck_media")
        val WAKE_LOCKED = booleanPreferencesKey("wake_answer_locked")
        val SCREEN_OFF_LISTEN = booleanPreferencesKey("screen_off_listening")
        val MEDIA_VOICE = booleanPreferencesKey("media_voice_control")
        val WAKE_INSTANT_ACK = booleanPreferencesKey("wake_instant_ack")
        val WAKE_SCREEN_ON = booleanPreferencesKey("wake_screen_on")
        val END_OF_SPEECH_SILENCE = intPreferencesKey("end_of_speech_silence")
        val CONTINUOUS_CONVERSATION = booleanPreferencesKey("continuous_conversation")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val HAS_OPENAI_KEY = booleanPreferencesKey("has_openai_key")
        val HAS_GEMINI_KEY = booleanPreferencesKey("has_gemini_key")
    }
}
