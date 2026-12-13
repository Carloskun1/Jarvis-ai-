package com.dcm.jarvis.domain.command

/** Comandos locales que JARVIS ejecuta en el dispositivo sin pasar por la IA. */
sealed interface JarvisCommand {

    val requiresConfirmation: Boolean get() = false

    data class OpenApp(val appName: String) : JarvisCommand
    data class CallContact(val contactName: String) : JarvisCommand {
        override val requiresConfirmation = true
    }
    data class SendMessage(val contactName: String, val message: String) : JarvisCommand {
        override val requiresConfirmation = true
    }
    data class PlayMusic(val query: String?) : JarvisCommand
    data object PauseMusic : JarvisCommand
    data class AdjustVolume(val raise: Boolean) : JarvisCommand
    data object TellTime : JarvisCommand
    data class Torch(val turnOn: Boolean) : JarvisCommand
    data object OpenCamera : JarvisCommand
    data object ReportLocation : JarvisCommand
    data class WebSearch(val query: String) : JarvisCommand
    data object NewConversation : JarvisCommand
    data object StopSpeaking : JarvisCommand
    data object None : JarvisCommand
}
