package com.dcm.jarvis.domain.local

/**
 * Respuestas habladas fijas en español para el modo local. No generan texto
 * con ningún modelo: son frases predefinidas y se pronuncian con TextToSpeech
 * en cuanto la orden se ejecuta.
 */
object VoiceResponseEngine {

    const val ACKNOWLEDGE = "A sus órdenes"
    const val ON_IT = "Claro, enseguida"
    const val OPENING_APP = "Abriendo aplicación"
    const val VOLUME_UP = "Subiendo volumen"
    const val VOLUME_DOWN = "Bajando volumen"
    const val NOT_UNDERSTOOD = "No he entendido el comando"
    const val NO_INTERNET = "No tengo conexión a Internet"
    const val LISTENING_OFF = "Modo de escucha desactivado"
    const val LISTENING_ON = "Modo de escucha activado"
    const val NEXT_TRACK = "Siguiente canción"
    const val PREVIOUS_TRACK = "Canción anterior"
    const val MUSIC_PAUSED = "Música en pausa"
    const val MUSIC_STOPPED = "Música detenida"
    const val MUSIC_RESUMED = "Reanudando la música"
    const val MUSIC_MUTED = "Música silenciada"
    const val VOLUME_RESTORED = "Volumen restaurado"
    const val VOLUME_MAX = "Volumen al máximo"

    fun battery(level: Int?): String =
        if (level != null && level in 0..100) "La batería está al $level por ciento"
        else "La batería está al nivel indicado"

    /**
     * Frase corta para pronunciar en lugar del detalle largo del chat.
     * `null` significa que se puede leer el detalle del resultado tal cual.
     */
    fun spokenFor(command: LocalCommand, success: Boolean): String? = when (command) {
        is LocalCommand.OpenApp -> if (success) OPENING_APP else null
        is LocalCommand.AdjustVolume -> when {
            !success -> null
            command.raise -> VOLUME_UP
            else -> VOLUME_DOWN
        }
        LocalCommand.StartListening -> LISTENING_ON
        LocalCommand.StopListening -> LISTENING_OFF
        LocalCommand.Unknown -> NOT_UNDERSTOOD
        LocalCommand.NextTrack -> if (success) NEXT_TRACK else null
        LocalCommand.PreviousTrack -> if (success) PREVIOUS_TRACK else null
        LocalCommand.PauseMusic -> if (success) MUSIC_PAUSED else null
        LocalCommand.ResumeMusic -> if (success) MUSIC_RESUMED else null
        LocalCommand.StopMusic -> if (success) MUSIC_STOPPED else null
        LocalCommand.MuteMusic -> if (success) MUSIC_MUTED else null
        LocalCommand.RestoreVolume -> if (success) VOLUME_RESTORED else null
        LocalCommand.MaxVolume -> if (success) VOLUME_MAX else null
        else -> null
    }
}
