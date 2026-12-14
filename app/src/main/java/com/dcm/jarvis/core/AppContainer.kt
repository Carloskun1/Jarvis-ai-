package com.dcm.jarvis.core

import android.content.Context
import com.dcm.jarvis.data.conversation.ConversationRepository
import com.dcm.jarvis.data.db.JarvisDatabase
import com.dcm.jarvis.data.prefs.SettingsRepository
import com.dcm.jarvis.data.security.SecureKeyStore
import com.dcm.jarvis.domain.ai.AiRepository
import com.dcm.jarvis.domain.assistant.AssistantEngine
import com.dcm.jarvis.system.device.AndroidActionManager
import com.dcm.jarvis.system.device.AppLauncher
import com.dcm.jarvis.system.device.ContactResolver
import com.dcm.jarvis.system.device.LocationProvider
import com.dcm.jarvis.system.device.MediaLauncher
import com.dcm.jarvis.system.device.ScreenAwakener
import com.dcm.jarvis.system.device.SystemStatus
import com.dcm.jarvis.system.device.TorchController
import com.dcm.jarvis.system.audio.AudioFocusController
import com.dcm.jarvis.system.audio.MicLevelMeter
import com.dcm.jarvis.system.audio.MusicVolumeController
import com.dcm.jarvis.system.media.MediaSessionController
import com.dcm.jarvis.system.speech.SpeechRecognizerManager
import com.dcm.jarvis.system.speech.TtsManager
import com.dcm.jarvis.system.wake.VoskWakeWordEngine
import com.dcm.jarvis.system.wake.WakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Contenedor manual de dependencias (sin frameworks): una instancia por proceso. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val database: JarvisDatabase by lazy { JarvisDatabase.create(appContext) }
    val conversations: ConversationRepository by lazy { ConversationRepository(database.conversationDao()) }
    val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
    val keyStore: SecureKeyStore by lazy { SecureKeyStore(appContext) }
    val aiRepository: AiRepository by lazy { AiRepository(appContext, settingsRepository, keyStore) }

    val torch: TorchController by lazy { TorchController(appContext) }
    val contacts: ContactResolver by lazy { ContactResolver(appContext) }
    val locationProvider: LocationProvider by lazy { LocationProvider(appContext) }
    val appLauncher: AppLauncher by lazy { AppLauncher(appContext) }
    val mediaLauncher: MediaLauncher by lazy { MediaLauncher(appContext) }
    val systemStatus: SystemStatus by lazy { SystemStatus(appContext) }
    val mediaSessions: MediaSessionController by lazy { MediaSessionController(appContext) }
    val musicVolume: MusicVolumeController by lazy { MusicVolumeController(appContext) }
    val screenAwakener: ScreenAwakener by lazy { ScreenAwakener(appContext) }

    val actions: AndroidActionManager by lazy {
        AndroidActionManager(
            appContext, torch, contacts, locationProvider, appLauncher,
            mediaLauncher, mediaSessions, musicVolume, systemStatus
        )
    }

    val speech: SpeechRecognizerManager by lazy { SpeechRecognizerManager(appContext) }
    val tts: TtsManager by lazy { TtsManager(appContext) }
    val audioFocus: AudioFocusController by lazy { AudioFocusController(appContext) }
    val micMeter: MicLevelMeter by lazy { MicLevelMeter(appContext) }

    val wakeEngine: WakeWordEngine by lazy {
        VoskWakeWordEngine(
            context = appContext,
            onWake = { engine.onWakeWordDetected() }
        )
    }

    val engine: AssistantEngine by lazy {
        AssistantEngine(
            context = appContext,
            ai = aiRepository,
            conversations = conversations,
            settingsRepository = settingsRepository,
            keyStore = keyStore,
            speech = speech,
            tts = tts,
            actions = actions,
            locationProvider = locationProvider,
            wake = wakeEngine,
            audioFocus = audioFocus,
            micMeter = micMeter,
            screen = screenAwakener,
            mediaSessions = mediaSessions,
            scope = scope
        ).also { it.start() }
    }
}
