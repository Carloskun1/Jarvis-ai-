package com.dcm.jarvis.domain.command

/**
 * Intérprete local de comandos en español. No pretende sustituir al modelo:
 * reconoce órdenes de dispositivo con patrones explícitos y todo lo demás
 * pasa a la IA. Así nunca se simula una acción que no se ejecutó.
 */
object CommandParser {

    fun normalize(text: String): String = text.lowercase()
        .replace(Regex("[áàä]"), "a")
        .replace(Regex("[éèë]"), "e")
        .replace(Regex("[íìï]"), "i")
        .replace(Regex("[óòö]"), "o")
        .replace(Regex("[úùü]"), "u")
        .replace(Regex("[¿?¡!.,;:()\"']"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun stripWakeWord(text: String): String {
        val trimmed = text.trim()
        return trimmed.replace(Regex("^(oye\\s+)?(dcm\\s+)?jarvis[,:\\s]+", RegexOption.IGNORE_CASE), "").trim()
    }

    fun parse(raw: String): JarvisCommand {
        val text = normalize(stripWakeWord(raw))
        if (text.isBlank()) return JarvisCommand.None

        if (Regex("\\b(silencio|calla|callate|para de hablar|detente|deja de hablar)\\b").containsMatchIn(text)) {
            return JarvisCommand.StopSpeaking
        }
        if (Regex("\\b(nueva|nuevo|empezar|inicia|iniciar)\\s+(conversacion|chat|conversación)\\b").containsMatchIn(text) ||
            Regex("\\bconversacion nueva\\b").containsMatchIn(text)
        ) {
            return JarvisCommand.NewConversation
        }

        if (text.contains("linterna") || text.contains("flash")) {
            val off = Regex("\\b(apaga|apagar|desactiva|desactivar|quita|off)\\b").containsMatchIn(text)
            return JarvisCommand.Torch(turnOn = !off)
        }

        if (Regex("\\b(abre|abrir|enciende|prende|inicia)\\s+(la\\s+)?camara\\b").containsMatchIn(text) ||
            Regex("\\b(toma|tomar|haz|saca)\\s+(una\\s+)?foto\\b").containsMatchIn(text)
        ) {
            return JarvisCommand.OpenCamera
        }

        if (Regex("\\b(donde estoy|donde me encuentro|mi ubicacion|ubicacion actual|dime mi ubicacion|comparte mi ubicacion)\\b").containsMatchIn(text)) {
            return JarvisCommand.ReportLocation
        }

        if (Regex("\\b(que hora es|dime la hora|la hora|hora actual|que hora)\\b").containsMatchIn(text)) {
            return JarvisCommand.TellTime
        }

        Regex("\\b(llama|llamar|marca|marcar)\\s+(al?\\s+)?(numero\\s+)?(.+)").find(text)?.let { match ->
            val target = match.groupValues[4].trim()
            if (target.isNotBlank() && !target.contains("telefono")) {
                return JarvisCommand.CallContact(target)
            }
        }

        Regex("\\b(envia|enviar|manda|mandar|escribe|escribir)\\s+(un\\s+)?(mensaje|whatsapp|sms)\\s+(a\\s+|para\\s+)?(.+)").find(text)?.let { match ->
            val rest = match.groupValues[5].trim()
            val split = Regex("\\s+(diciendo|que diga|con el texto|que ponga|para decir)\\s+").find(rest)
            if (split != null) {
                return JarvisCommand.SendMessage(
                    contactName = rest.substring(0, split.range.first).trim(),
                    message = rest.substring(split.range.last + 1).trim()
                )
            }
            return JarvisCommand.SendMessage(rest, "")
        }

        if (Regex("\\b(pausa|pausar|deten|detener|para)\\s+(la\\s+)?(musica|cancion|reproduccion)\\b").containsMatchIn(text)) {
            return JarvisCommand.PauseMusic
        }

        if (Regex("\\b(sube|subele|subir|aumenta|aumentar|mas)\\b[^.]*\\b(volumen|audio|sonido)\\b").containsMatchIn(text)) {
            return JarvisCommand.AdjustVolume(raise = true)
        }

        if (Regex("\\b(baja|bajale|bajar|disminuye|disminuir|menos)\\b[^.]*\\b(volumen|audio|sonido)\\b").containsMatchIn(text) ||
            Regex("\\b(baja|bajale|bajar)\\s+(la\\s+)?musica\\b").containsMatchIn(text)
        ) {
            return JarvisCommand.AdjustVolume(raise = false)
        }

        if (Regex("\\b(reproduce|reproducir|pon|poner|escuchar)\\b").containsMatchIn(text) &&
            Regex("\\b(musica|canccion|cancion|canciones|playlist|spotify|album|tema)\\b").containsMatchIn(text)
        ) {
            val query = text
                .replace(Regex("\\b(reproduce|reproducir|pon|poner|escuchar|musica|cancion|canciones|playlist|album|tema|mi|una|la|el)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return JarvisCommand.PlayMusic(query.ifBlank { null })
        }

        if (Regex("\\b(busca|buscar|googlea|consulta)\\b.*\\b(en internet|en la web|en google|en linea)\\b").containsMatchIn(text)) {
            val query = text
                .replace(Regex("\\b(busca|buscar|googlea|consulta|en internet|en la web|en google|en linea)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (query.isNotBlank()) return JarvisCommand.WebSearch(query)
        }

        Regex("^(abre|abrir|lanza|lanzar|inicia|iniciar|ejecuta|ejecutar|entra a|entrar a)\\s+(la\\s+)?(app\\s+)?(.+)$").find(text)?.let { match ->
            val app = match.groupValues[4].trim()
            if (app.isNotBlank() && !app.startsWith("camara") && !app.startsWith("ajustes del")) {
                return JarvisCommand.OpenApp(app)
            }
        }

        return JarvisCommand.None
    }
}
