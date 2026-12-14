package com.dcm.jarvis.system.device

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.dcm.jarvis.domain.local.LocalCommand
import com.dcm.jarvis.domain.local.VoiceResponseEngine
import com.dcm.jarvis.domain.media.MediaControlAction
import com.dcm.jarvis.system.audio.MusicVolumeController
import com.dcm.jarvis.system.media.MediaSessionController
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class LocalActionOutcome(
    val message: String,
    val success: Boolean,
    val route: String? = null,
    val stoppedSpeaking: Boolean = false
)

/**
 * Ejecuta las órdenes locales con APIs reales de Android: apps instaladas,
 * marcador, WhatsApp/SMS, música, volumen, linterna, cámara, ubicación,
 * batería y conexión. Ninguna acción pasa por un proveedor de IA.
 */
class AndroidActionManager(
    private val context: Context,
    private val torch: TorchController,
    private val contacts: ContactResolver,
    private val locationProvider: LocationProvider,
    private val appLauncher: AppLauncher,
    private val mediaLauncher: MediaLauncher,
    private val mediaSessions: MediaSessionController,
    private val musicVolume: MusicVolumeController,
    private val systemStatus: SystemStatus
) {

    private val spanish = Locale("es", "ES")

    suspend fun execute(command: LocalCommand): LocalActionOutcome = when (command) {
        is LocalCommand.OpenApp -> when (val result = appLauncher.openByName(command.appName)) {
            is AppLauncher.Result.Success -> LocalActionOutcome(result.message, true)
            is AppLauncher.Result.Failure -> LocalActionOutcome(result.message, false)
        }

        is LocalCommand.CallContact -> call(command.contactName)

        is LocalCommand.SendMessage -> sendMessage(command.contactName, command.message)

        is LocalCommand.PlayMusic -> {
            val ok = mediaLauncher.play(command.query)
            if (ok) LocalActionOutcome("Reproduciendo música en tu reproductor.", true)
            else LocalActionOutcome("No encontré una app de música para reproducir.", false)
        }

        LocalCommand.PauseMusic -> when (val result = mediaSessions.execute(MediaControlAction.PAUSE)) {
            is MediaSessionController.Result.Done,
            is MediaSessionController.Result.Unsupported -> mediaOutcome(result, MediaControlAction.PAUSE)
            else -> if (mediaLauncher.pauseMusic()) {
                LocalActionOutcome("Música en pausa.", true)
            } else {
                mediaOutcome(result, MediaControlAction.PAUSE)
            }
        }

        LocalCommand.ResumeMusic -> when (val result = mediaSessions.execute(MediaControlAction.PLAY)) {
            is MediaSessionController.Result.Done,
            is MediaSessionController.Result.Unsupported -> mediaOutcome(result, MediaControlAction.PLAY)
            else -> if (mediaLauncher.resumeMusic()) {
                LocalActionOutcome("Envié la orden de reproducción al reproductor activo.", true)
            } else {
                mediaOutcome(result, MediaControlAction.PLAY)
            }
        }

        LocalCommand.NextTrack -> mediaOutcome(
            mediaSessions.execute(MediaControlAction.NEXT),
            MediaControlAction.NEXT
        )

        LocalCommand.PreviousTrack -> mediaOutcome(
            mediaSessions.execute(MediaControlAction.PREVIOUS),
            MediaControlAction.PREVIOUS
        )

        LocalCommand.StopMusic -> mediaOutcome(
            mediaSessions.execute(MediaControlAction.STOP),
            MediaControlAction.STOP
        )

        LocalCommand.MuteMusic -> when (val level = musicVolume.mute()) {
            null -> LocalActionOutcome("No pude silenciar la música.", false)
            else -> LocalActionOutcome("Música silenciada. Di «restaura el volumen» para recuperarlo.", true)
        }

        LocalCommand.RestoreVolume -> when (val restored = musicVolume.restore()) {
            is MusicVolumeController.Restore.Restored ->
                LocalActionOutcome("Volumen multimedia restaurado al ${restored.percent}%.", true)
            MusicVolumeController.Restore.Unavailable ->
                LocalActionOutcome("No pude restaurar el volumen multimedia.", false)
        }

        LocalCommand.MaxVolume -> when (val level = musicVolume.raiseToMax()) {
            null -> LocalActionOutcome("No pude subir el volumen multimedia.", false)
            else -> LocalActionOutcome("Volumen multimedia al máximo (${musicVolume.percent(level)}%).", true)
        }

        is LocalCommand.AdjustVolume -> {
            val percent = mediaLauncher.adjustVolume(command.raise)
            if (percent == null) {
                LocalActionOutcome("No pude cambiar el volumen multimedia.", false)
            } else {
                val direction = if (command.raise) "Subí" else "Bajé"
                LocalActionOutcome("$direction el volumen multimedia al $percent%.", true)
            }
        }

        LocalCommand.TellTime -> {
            val now = LocalDateTime.now()
            val hora = now.format(DateTimeFormatter.ofPattern("HH:mm", spanish))
            val fecha = now.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", spanish))
            LocalActionOutcome("Son las $hora. Hoy es $fecha.", true)
        }

        LocalCommand.TellDate -> {
            val fecha = LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM 'de' yyyy", spanish))
            LocalActionOutcome("Hoy es $fecha.", true)
        }

        LocalCommand.BatteryStatus -> {
            val battery = systemStatus.battery()
            val suffix = if (battery.charging) " y está cargando" else ""
            LocalActionOutcome("${VoiceResponseEngine.battery(battery.level)}$suffix.", true)
        }

        LocalCommand.ConnectivityStatus -> {
            val connectivity = systemStatus.connectivity()
            if (connectivity.online) {
                LocalActionOutcome(
                    "Tengo conexión a Internet por ${connectivity.label}. Los comandos locales no la necesitan.",
                    true
                )
            } else {
                LocalActionOutcome(
                    "${VoiceResponseEngine.NO_INTERNET}. Los comandos locales siguen funcionando.",
                    true
                )
            }
        }

        is LocalCommand.Torch -> {
            if (!torch.available()) {
                LocalActionOutcome("Este teléfono no tiene linterna disponible.", false)
            } else {
                val applied = torch.set(command.turnOn)
                when {
                    applied && command.turnOn -> LocalActionOutcome("Linterna encendida.", true)
                    applied -> LocalActionOutcome("Linterna apagada.", true)
                    else -> LocalActionOutcome("No pude cambiar el estado de la linterna.", false)
                }
            }
        }

        LocalCommand.OpenCamera -> LocalActionOutcome("Abriendo la cámara de JARVIS.", true, route = "camera")

        LocalCommand.ReportLocation -> {
            if (!locationProvider.hasPermission()) {
                LocalActionOutcome("Necesito permiso de ubicación para saber dónde estás.", false)
            } else {
                val fix = locationProvider.currentFix()
                if (fix == null) {
                    LocalActionOutcome("No pude obtener tu ubicación. Revisa que el GPS esté activo.", false)
                } else {
                    val lugar = fix.address?.takeIf { it.isNotBlank() } ?: "una ubicación sin dirección conocida"
                    LocalActionOutcome(
                        "Estás cerca de $lugar. Coordenadas ${fix.coordinatesText}, precisión de ${fix.accuracyMeters.toInt()} metros.",
                        true
                    )
                }
            }
        }

        is LocalCommand.WebSearch -> {
            val ok = mediaLauncher.openWebSearch(command.query)
            if (ok) LocalActionOutcome("Buscando \"${command.query}\" en Internet.", true)
            else LocalActionOutcome("No encontré un navegador para buscar.", false)
        }

        LocalCommand.NewConversation -> LocalActionOutcome("Nueva conversación iniciada.", true)
        LocalCommand.StopSpeaking -> LocalActionOutcome("De acuerdo.", true, stoppedSpeaking = true)

        // El motor del asistente controla la escucha antes de llegar aquí.
        LocalCommand.StartListening -> LocalActionOutcome("El modo de escucha lo controla JARVIS.", false)
        LocalCommand.StopListening -> LocalActionOutcome("El modo de escucha lo controla JARVIS.", false)

        LocalCommand.Unknown -> LocalActionOutcome("", false)
        is LocalCommand.Clarify -> LocalActionOutcome("", false)
    }

    /**
     * Traduce el resultado real de la sesión multimedia a una frase honesta:
     * solo se confirma la acción cuando el reproductor la declara.
     */
    private fun mediaOutcome(
        result: MediaSessionController.Result,
        action: MediaControlAction
    ): LocalActionOutcome = when (result) {
        is MediaSessionController.Result.Done ->
            if (result.exact) {
                LocalActionOutcome("${applied(action, result.label)}.", true)
            } else {
                LocalActionOutcome(
                    "Envié ${requested(action)} a ${result.label}, pero su reproductor no confirma esa acción.",
                    true
                )
            }

        is MediaSessionController.Result.Unsupported -> LocalActionOutcome(
            "${result.label} no permite ${requested(action)} desde otra aplicación.",
            false
        )

        is MediaSessionController.Result.SystemKey ->
            if (result.sent) {
                LocalActionOutcome(
                    "Envié ${requested(action)} como tecla multimedia del sistema; no puedo confirmar qué aplicación la recibió. " +
                        "Concede el acceso a notificaciones para verlo con certeza.",
                    true
                )
            } else {
                LocalActionOutcome("No pude enviar la orden multimedia.", false)
            }

        MediaSessionController.Result.NoSession -> LocalActionOutcome(
            "No hay ningún reproductor activo. Pon música y vuelve a pedirlo.",
            false
        )

        MediaSessionController.Result.Failed ->
            LocalActionOutcome("No pude controlar el reproductor multimedia.", false)
    }

    private fun applied(action: MediaControlAction, label: String): String = when (action) {
        MediaControlAction.NEXT -> "Siguiente canción en $label"
        MediaControlAction.PREVIOUS -> "Canción anterior en $label"
        MediaControlAction.PAUSE -> "Música en pausa en $label"
        MediaControlAction.PLAY -> "Música reanudada en $label"
        MediaControlAction.STOP -> "Música detenida en $label"
    }

    private fun requested(action: MediaControlAction): String = when (action) {
        MediaControlAction.NEXT -> "la orden de siguiente canción"
        MediaControlAction.PREVIOUS -> "la orden de canción anterior"
        MediaControlAction.PAUSE -> "la pausa"
        MediaControlAction.PLAY -> "la reproducción"
        MediaControlAction.STOP -> "la parada de la música"
    }

    private fun call(rawName: String): LocalActionOutcome {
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
                return LocalActionOutcome("Necesito permiso para leer tus contactos y poder llamar a $cleaned.", false)
            }
            val contact = contacts.find(cleaned)
                ?: return LocalActionOutcome("No encontré a \"$cleaned\" en tus contactos.", false)
            number = contact.number
            label = contact.displayName
        }
        val canCall = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
        val action = if (canCall) Intent.ACTION_CALL else Intent.ACTION_DIAL
        val intent = Intent(action, Uri.parse("tel:${Uri.encode(number)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            if (canCall) LocalActionOutcome("Llamando a $label.", true)
            else LocalActionOutcome("Te muestro el marcador para llamar a $label: no tengo permiso para marcar directamente.", true)
        }.getOrElse {
            LocalActionOutcome("No pude iniciar la llamada a $label.", false)
        }
    }

    private fun sendMessage(rawName: String, message: String): LocalActionOutcome {
        if (!contacts.hasPermission()) {
            return LocalActionOutcome("Necesito permiso para leer contactos y enviar el mensaje a $rawName.", false)
        }
        val contact = contacts.find(rawName)
            ?: return LocalActionOutcome("No encontré a \"$rawName\" en tus contactos.", false)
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
            LocalActionOutcome("Abriendo WhatsApp con el mensaje para ${contact.displayName}. Confírmalo antes de enviarlo.", true)
        }.recoverCatching {
            context.startActivity(sms)
            LocalActionOutcome("Abriendo mensajes para ${contact.displayName}. Confírmalo antes de enviarlo.", true)
        }.getOrElse {
            LocalActionOutcome("No pude abrir una app de mensajes para ${contact.displayName}.", false)
        }
    }
}
