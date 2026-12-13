package com.dcm.jarvis.domain.command

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.dcm.jarvis.system.device.AppLauncher
import com.dcm.jarvis.system.device.ContactResolver
import com.dcm.jarvis.system.device.LocationProvider
import com.dcm.jarvis.system.device.MediaLauncher
import com.dcm.jarvis.system.device.TorchController
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CommandExecution(
    val message: String,
    val success: Boolean,
    val route: String? = null,
    val stoppedSpeaking: Boolean = false
)

/** Ejecuta los comandos locales con APIs reales del sistema Android. */
class CommandExecutor(
    private val context: Context,
    private val torch: TorchController,
    private val contacts: ContactResolver,
    private val locationProvider: LocationProvider,
    private val appLauncher: AppLauncher,
    private val mediaLauncher: MediaLauncher
) {

    private val spanish = Locale("es", "ES")

    suspend fun execute(command: JarvisCommand): CommandExecution = when (command) {
        is JarvisCommand.OpenApp -> when (val result = appLauncher.openByName(command.appName)) {
            is AppLauncher.Result.Success -> CommandExecution(result.message, true)
            is AppLauncher.Result.Failure -> CommandExecution(result.message, false)
        }

        is JarvisCommand.CallContact -> call(command.contactName)

        is JarvisCommand.SendMessage -> sendMessage(command.contactName, command.message)

        is JarvisCommand.PlayMusic -> {
            val ok = mediaLauncher.play(command.query)
            if (ok) CommandExecution("Reproduciendo música en tu reproductor.", true)
            else CommandExecution("No encontré una app de música para reproducir.", false)
        }

        JarvisCommand.PauseMusic -> {
            if (mediaLauncher.pauseMusic()) CommandExecution("Música en pausa.", true)
            else CommandExecution("No pude controlar el reproductor de música.", false)
        }

        is JarvisCommand.AdjustVolume -> {
            val level = mediaLauncher.adjustVolume(command.raise)
            if (level == null) {
                CommandExecution("No pude cambiar el volumen multimedia.", false)
            } else {
                val direction = if (command.raise) "Subí" else "Bajé"
                CommandExecution("$direction el volumen multimedia al $level%.", true)
            }
        }

        JarvisCommand.TellTime -> {
            val now = LocalDateTime.now()
            val hora = now.format(DateTimeFormatter.ofPattern("HH:mm", spanish))
            val fecha = now.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", spanish))
            CommandExecution("Son las $hora. Hoy es $fecha.", true)
        }

        is JarvisCommand.Torch -> {
            if (!torch.available()) {
                CommandExecution("Este teléfono no tiene linterna disponible.", false)
            } else {
                val applied = torch.set(command.turnOn)
                when {
                    applied && command.turnOn -> CommandExecution("Linterna encendida.", true)
                    applied -> CommandExecution("Linterna apagada.", true)
                    else -> CommandExecution("No pude cambiar el estado de la linterna.", false)
                }
            }
        }

        JarvisCommand.OpenCamera -> CommandExecution("Abriendo la cámara de JARVIS.", true, route = "camera")

        JarvisCommand.ReportLocation -> {
            if (!locationProvider.hasPermission()) {
                CommandExecution("Necesito permiso de ubicación para saber dónde estás.", false)
            } else {
                val fix = locationProvider.currentFix()
                if (fix == null) {
                    CommandExecution("No pude obtener tu ubicación. Revisa que el GPS esté activo.", false)
                } else {
                    val lugar = fix.address?.takeIf { it.isNotBlank() } ?: "una ubicación sin dirección conocida"
                    CommandExecution(
                        "Estás cerca de $lugar. Coordenadas ${fix.coordinatesText}, precisión de ${fix.accuracyMeters.toInt()} metros.",
                        true
                    )
                }
            }
        }

        is JarvisCommand.WebSearch -> {
            val ok = mediaLauncher.openWebSearch(command.query)
            if (ok) CommandExecution("Buscando \"${command.query}\" en Internet.", true)
            else CommandExecution("No encontré un navegador para buscar.", false)
        }

        JarvisCommand.NewConversation -> CommandExecution("Nueva conversación iniciada.", true)
        JarvisCommand.StopSpeaking -> CommandExecution("De acuerdo.", true, stoppedSpeaking = true)
        JarvisCommand.None -> CommandExecution("", false)
    }

    private fun call(rawName: String): CommandExecution {
        val cleaned = rawName.trim()
        val digits = cleaned.filter { it.isDigit() }
        val hasLetters = cleaned.any { it.isLetter() }
        val number: String
        val label: String
        if (!hasLetters && digits.length >= 7) {
            number = cleaned
            label = cleaned
        } else {
            if (!contacts.hasPermission()) {
                return CommandExecution("Necesito permiso para leer tus contactos y poder llamar a $cleaned.", false)
            }
            val contact = contacts.find(cleaned)
                ?: return CommandExecution("No encontré a \"$cleaned\" en tus contactos.", false)
            number = contact.number
            label = contact.displayName
        }
        val canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            if (canCall) CommandExecution("Llamando a $label.", true)
            else CommandExecution("Te muestro el marcador para llamar a $label: no tengo permiso para marcar directamente.", true)
        }.getOrElse {
            CommandExecution("No pude iniciar la llamada a $label.", false)
        }
    }

    private fun sendMessage(rawName: String, message: String): CommandExecution {
        if (!contacts.hasPermission()) {
            return CommandExecution("Necesito permiso para leer contactos y enviar el mensaje a $rawName.", false)
        }
        val contact = contacts.find(rawName)
            ?: return CommandExecution("No encontré a \"$rawName\" en tus contactos.", false)
        val digits = contact.number.filter { it.isDigit() || it == '+' }
        val text = message.ifBlank { "" }
        val wa = Uri.parse("https://wa.me/${digits.replace("+", "")}?text=${Uri.encode(text)}")
        val whatsapp = Intent(Intent.ACTION_VIEW, wa).apply {
            setPackage("com.whatsapp")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val sms = Intent(Intent.ACTION_VIEW, Uri.parse("smsto:${contact.number}")).apply {
            putExtra("sms_body", text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(whatsapp)
            CommandExecution("Abriendo WhatsApp con el mensaje para ${contact.displayName}. Confírmalo antes de enviarlo.", true)
        }.recoverCatching {
            context.startActivity(sms)
            CommandExecution("Abriendo mensajes para ${contact.displayName}. Confírmalo antes de enviarlo.", true)
        }.getOrElse {
            CommandExecution("No pude abrir una app de mensajes para ${contact.displayName}.", false)
        }
    }
}
