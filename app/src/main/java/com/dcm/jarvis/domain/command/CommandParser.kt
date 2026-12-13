package com.dcm.jarvis.domain.command

import com.dcm.jarvis.domain.local.LocalCommand
import com.dcm.jarvis.domain.local.LocalCommandProcessor

/**
 * Fachada de compatibilidad sobre [LocalCommandProcessor]. Las reglas viven en
 * `domain/local`; esta entrada se conserva para el código y las pruebas que ya
 * trabajaban con [JarvisCommand].
 */
object CommandParser {

    fun normalize(text: String): String = LocalCommandProcessor.normalize(text)

    fun parse(raw: String): JarvisCommand = when (val command = LocalCommandProcessor.process(raw)) {
        is LocalCommand.OpenApp -> JarvisCommand.OpenApp(command.appName)
        is LocalCommand.CallContact -> JarvisCommand.CallContact(command.contactName)
        is LocalCommand.SendMessage -> JarvisCommand.SendMessage(command.contactName, command.message)
        is LocalCommand.PlayMusic -> JarvisCommand.PlayMusic(command.query)
        LocalCommand.PauseMusic -> JarvisCommand.PauseMusic
        LocalCommand.ResumeMusic -> JarvisCommand.ResumeMusic
        is LocalCommand.AdjustVolume -> JarvisCommand.AdjustVolume(command.raise)
        LocalCommand.TellTime -> JarvisCommand.TellTime
        LocalCommand.TellDate -> JarvisCommand.TellDate
        is LocalCommand.Torch -> JarvisCommand.Torch(command.turnOn)
        LocalCommand.OpenCamera -> JarvisCommand.OpenCamera
        LocalCommand.ReportLocation -> JarvisCommand.ReportLocation
        is LocalCommand.WebSearch -> JarvisCommand.WebSearch(command.query)
        LocalCommand.NewConversation -> JarvisCommand.NewConversation
        LocalCommand.StopSpeaking -> JarvisCommand.StopSpeaking
        LocalCommand.Unknown -> JarvisCommand.None
        // Batería, conexión y modo escucha no existen en el vocabulario heredado;
        // el motor usa LocalCommandProcessor directamente para esas órdenes.
        else -> JarvisCommand.None
    }
}
