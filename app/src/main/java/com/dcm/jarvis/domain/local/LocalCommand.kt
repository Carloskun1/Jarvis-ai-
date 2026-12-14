package com.dcm.jarvis.domain.local

/**
 * Órdenes que DCM JARVIS ejecuta en el teléfono sin ningún proveedor de IA.
 * Es el vocabulario compartido entre el intérprete de reglas, el ejecutor de
 * acciones Android y las respuestas habladas.
 */
sealed interface LocalCommand {

    /** Las órdenes sensibles se confirman antes de tocar el teléfono. */
    val requiresConfirmation: Boolean get() = false

    /** Control del reproductor activo: se puede desactivar en Ajustes. */
    val isMediaControl: Boolean get() = false

    data class OpenApp(val appName: String) : LocalCommand

    data class CallContact(val contactName: String) : LocalCommand {
        override val requiresConfirmation: Boolean get() = true
    }

    data class SendMessage(val contactName: String, val message: String) : LocalCommand {
        override val requiresConfirmation: Boolean get() = true
    }

    data class PlayMusic(val query: String?) : LocalCommand

    data object PauseMusic : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data object ResumeMusic : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    /** «detén la música», «quita la música»: para el reproductor activo. */
    data object StopMusic : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data object NextTrack : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data object PreviousTrack : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data object MuteMusic : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data object RestoreVolume : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data object MaxVolume : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data class AdjustVolume(val raise: Boolean) : LocalCommand {
        override val isMediaControl: Boolean get() = true
    }

    data class Torch(val turnOn: Boolean) : LocalCommand

    data object TellTime : LocalCommand

    data object TellDate : LocalCommand

    data object BatteryStatus : LocalCommand

    data object ConnectivityStatus : LocalCommand

    data object OpenCamera : LocalCommand

    data object ReportLocation : LocalCommand

    data class WebSearch(val query: String) : LocalCommand

    data object StartListening : LocalCommand

    data object StopListening : LocalCommand

    data object StopSpeaking : LocalCommand

    data object NewConversation : LocalCommand

    /**
     * El reconocimiento no basta para ejecutar sin riesgo: JARVIS pregunta
     * en voz alta en lugar de adivinar la orden.
     */
    data class Clarify(val question: String) : LocalCommand

    /** Ninguna regla local reconoce la frase: decide el proveedor de IA o el modo local. */
    data object Unknown : LocalCommand
}
