package com.dcm.jarvis.domain.local

/**
 * Intérprete local por intenciones: reconoce la acción aunque la frase cambie.
 *
 * En lugar de exigir una frase exacta, se busca el verbo (con su tabla de
 * sinónimos) junto al objeto de la orden (música, canción, volumen…), y solo
 * se devuelve una orden cuando hay evidencia suficiente. Si el reconocimiento
 * es dudoso, no se ejecuta nada: se pide una aclaración breve.
 */
object LocalIntentEngine {

    enum class Intent {
        NEXT_TRACK,
        PREVIOUS_TRACK,
        STOP_MUSIC,
        PAUSE_MUSIC,
        RESUME_MUSIC,
        PLAY_MUSIC,
        MUTE_MUSIC,
        RESTORE_VOLUME,
        MAX_VOLUME,
        VOLUME_UP,
        VOLUME_DOWN,
        CLARIFY
    }

    data class Match(val command: LocalCommand, val intent: Intent, val confidence: Float)

    /** Por debajo de esta confianza no se ejecuta nada. */
    const val MIN_CONFIDENCE = 0.6f

    private val mediaNouns = setOf(
        "musica", "cancion", "canciones", "pista", "tema", "reproduccion", "playlist", "album", "spotify", "radio"
    )
    private val audioNouns = setOf("volumen", "audio", "sonido")

    private val nextWords = setOf(
        "siguiente", "proxima", "proximo", "otra", "otro", "pasa", "pasar", "salta", "saltar",
        "avanza", "avanzar", "adelanta", "cambia", "cambiar", "skip"
    )
    private val previousWords = setOf(
        "anterior", "previa", "previo", "ultima", "regresa", "regresar", "retrocede", "retroceder"
    )
    private val stopWords = setOf(
        "quita", "quitar", "deten", "detener", "apaga", "apagar", "termina", "terminar",
        "elimina", "eliminar", "para", "parar", "deja"
    )
    private val pauseWords = setOf("pausa", "pausar", "congela", "pausala")
    private val playWords = setOf("reproduce", "reproducir", "pon", "poner", "escucha", "escuchar", "toca", "tocar", "dale")
    private val resumeWords = setOf("reanuda", "reanudar", "continua", "continuar", "sigue", "seguir", "play", "vuelve")
    private val muteWords = setOf("silencia", "silenciar", "mutea", "mutear", "mute")
    private val restoreWords = setOf("restaura", "restaurar", "recupera", "recuperar", "devuelve", "devolver", "desmutea", "desmutear")
    private val upWords = setOf("sube", "subele", "subir", "subeme", "aumenta", "aumentar", "mas", "arriba")
    private val downWords = setOf("baja", "bajale", "bajar", "bajame", "disminuye", "disminuir", "menos", "abajo")
    private val maxWords = setOf("maximo", "maxima", "tope", "100", "full", "completo")

    private val fillers = setOf(
        "jarvis", "dcm", "oye", "por", "favor", "porfa", "quiero", "quisiera", "me", "gustaria",
        "puedes", "podrias", "que", "de", "del", "el", "la", "los", "las", "un", "una", "lo",
        "mi", "esta", "este", "esa", "ese", "ahora", "ya", "poquito", "poco", "solo", "amigo",
        "estoy", "cansado", "cansada", "harto", "harta", "porfavor"
    )

    private val clarification = LocalCommand.Clarify(
        "No estoy seguro de qué hacer con la música. ¿Quieres la siguiente canción, pausarla o reanudarla?"
    )

    /**
     * Devuelve la intención reconocida o `null` si no hay evidencia bastante.
     * No hay efectos secundarios: solo interpreta texto.
     */
    fun match(raw: String): Match? {
        val text = IntentText.normalize(LocalCommandProcessor.stripWakeWord(raw))
        if (text.isBlank()) return null
        val tokens = IntentText.tokens(text)
        if (tokens.isEmpty()) return null
        val words = tokens.toSet()
        val media = words.any { it in mediaNouns }
        val audio = words.any { it in audioNouns }

        // «vuelve a poner la canción» significa reproducirla otra vez, no ir atrás.
        if ("vuelve a poner" in text || "vuelve a reproducir" in text || "ponla otra vez" in text ||
            "otra vez la cancion" in text || "vuelve a sonar" in text
        ) {
            return accepted(LocalCommand.ResumeMusic, Intent.RESUME_MUSIC, 0.85f)
        }

        if (words.any { it in muteWords } || "en silencio" in text || "sin sonido" in text) {
            return accepted(LocalCommand.MuteMusic, Intent.MUTE_MUSIC, 0.9f)
        }

        if (audio && words.any { it in maxWords }) {
            return accepted(LocalCommand.MaxVolume, Intent.MAX_VOLUME, 0.95f)
        }
        if (words.any { it in restoreWords } && (audio || words.contains("silencio"))) {
            return accepted(LocalCommand.RestoreVolume, Intent.RESTORE_VOLUME, 0.9f)
        }
        if (audio && words.any { it in upWords }) {
            return accepted(LocalCommand.AdjustVolume(raise = true), Intent.VOLUME_UP, 0.95f)
        }
        if (audio && words.any { it in downWords }) {
            return accepted(LocalCommand.AdjustVolume(raise = false), Intent.VOLUME_DOWN, 0.95f)
        }

        if (media && words.any { it in stopWords }) {
            return accepted(LocalCommand.StopMusic, Intent.STOP_MUSIC, 0.9f)
        }
        if (media && words.any { it in pauseWords }) {
            return accepted(LocalCommand.PauseMusic, Intent.PAUSE_MUSIC, 0.95f)
        }
        if (media && words.any { it in previousWords }) {
            return accepted(LocalCommand.PreviousTrack, Intent.PREVIOUS_TRACK, 0.9f)
        }
        if (words.any { it in nextWords } && (media || words.any { it in setOf("siguiente", "proxima", "proximo", "otra") })) {
            return accepted(LocalCommand.NextTrack, Intent.NEXT_TRACK, 0.9f)
        }

        if (words.any { it in resumeWords } && (media || text == "play" || text.startsWith("play "))) {
            val content = contentWords(tokens, resumeWords)
            return if (content.isEmpty()) {
                accepted(LocalCommand.ResumeMusic, Intent.RESUME_MUSIC, 0.85f)
            } else {
                accepted(LocalCommand.PlayMusic(content.joinToString(" ")), Intent.PLAY_MUSIC, 0.8f)
            }
        }

        if (media && words.any { it in playWords }) {
            val content = contentWords(tokens, playWords)
            return if (content.isEmpty()) {
                accepted(LocalCommand.ResumeMusic, Intent.RESUME_MUSIC, 0.8f)
            } else {
                accepted(LocalCommand.PlayMusic(content.joinToString(" ")), Intent.PLAY_MUSIC, 0.75f)
            }
        }

        if (media && words.any { it in setOf("haz", "hagas", "mueve", "maneja", "arregla") }) {
            return Match(clarification, Intent.CLARIFY, 0.5f)
        }

        return null
    }

    private fun contentWords(tokens: List<String>, verbs: Set<String>): List<String> = tokens
        .filterNot { it in fillers || it in verbs || it in mediaNouns || it in audioNouns }

    private fun accepted(command: LocalCommand, intent: Intent, confidence: Float): Match? =
        if (confidence >= MIN_CONFIDENCE) Match(command, intent, confidence) else null
}
