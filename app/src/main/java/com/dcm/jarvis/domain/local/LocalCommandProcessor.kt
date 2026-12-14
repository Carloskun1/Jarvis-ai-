package com.dcm.jarvis.domain.local

/**
 * Intérprete local de comandos en español basado en reglas y palabras clave.
 * No usa ningún proveedor de IA: todo se decide en el teléfono. Lo que no
 * reconoce devuelve [LocalCommand.Unknown], y el motor decide entonces si
 * responde en modo local o consulta al proveedor de IA opcional.
 */
object LocalCommandProcessor {

    fun normalize(text: String): String = IntentText.normalize(text)

    fun stripWakeWord(text: String): String {
        val trimmed = text.trim()
        return trimmed.replace(Regex("^(oye\\s+)?(dcm\\s+)?jarvis[,:\\s]+", RegexOption.IGNORE_CASE), "").trim()
    }

    fun process(raw: String): LocalCommand {
        val text = normalize(stripWakeWord(raw))
        if (text.isBlank()) return LocalCommand.Unknown

        // --- Intenciones naturales ---------------------------------------------
        // Se interpreta por intención (verbo + objeto con sinónimos) antes de las
        // reglas rígidas: «pasa a la siguiente», «deja de reproducir música» o
        // «vuelve a poner la canción» ya no dependen de una frase exacta.
        LocalIntentEngine.match(text)?.let { return it.command }

        // --- Multimedia ---------------------------------------------------------
        // Se resuelve primero porque la pausa y la parada comparten verbos con
        // las órdenes de voz («detén la música» frente a «detente»).
        if (Regex("\\b(quita|quitar|deten|detener|para|parar|apaga|apagar|termina|terminar|elimina|eliminar)\\b[^.]*\\b(musica|reproduccion|cancion)\\b").containsMatchIn(text) ||
            Regex("\\b(musica|reproduccion)\\s+(detenida|parada|apagada)\\b").containsMatchIn(text)
        ) {
            return LocalCommand.StopMusic
        }

        if (Regex("\\b(siguiente|proxima|proximo|otra)\\s+(la\\s+)?(cancion|pista|tema)\\b").containsMatchIn(text) ||
            Regex("\\b(cancion|pista|tema)\\s+(siguiente|proxima|proximo|que viene)\\b").containsMatchIn(text) ||
            Regex("\\b(pasa|pasar|salta|saltar|avanza|avanzar|cambia|cambiar)\\b[^.]*\\b(cancion|pista|tema)\\b").containsMatchIn(text)
        ) {
            return LocalCommand.NextTrack
        }

        if (Regex("\\b(anterior|previa|previo|ultima)\\s+(la\\s+)?(cancion|pista|tema)\\b").containsMatchIn(text) ||
            Regex("\\b(cancion|pista|tema)\\s+(anterior|previa|previo)\\b").containsMatchIn(text) ||
            Regex("\\b(vuelve|volver|regresa|regresar|retrocede|retroceder)\\b[^.]*\\b(cancion|pista|tema)\\b").containsMatchIn(text)
        ) {
            return LocalCommand.PreviousTrack
        }

        if (Regex("\\b(silencia|silenciar|mutea|mutear|sin sonido|en silencio)\\b").containsMatchIn(text)) {
            return LocalCommand.MuteMusic
        }

        if (Regex("\\b(volumen|audio|sonido)\\b[^.]*\\b(maximo|maxima|tope|100)\\b").containsMatchIn(text) ||
            Regex("\\b(maximo|maxima|tope)\\s+(el\\s+)?(volumen|audio|sonido)\\b").containsMatchIn(text)
        ) {
            return LocalCommand.MaxVolume
        }

        if (Regex("\\b(restaura|restaurar|recupera|recuperar|devuelve|devolver|desmutea)\\b[^.]*\\b(volumen|audio|sonido|silencio)\\b").containsMatchIn(text)) {
            return LocalCommand.RestoreVolume
        }

        if (Regex("\\b(quita el silencio|quitar el silencio|quita el mute)\\b").containsMatchIn(text)) {
            return LocalCommand.RestoreVolume
        }

        if (Regex("\\b(silencio|calla|callate|para de hablar|detente|deja de hablar)\\b").containsMatchIn(text)) {
            return LocalCommand.StopSpeaking
        }

        if (Regex("\\b(para|deten|detener|desactiva|desactivar|apaga|termina)\\s+(de\\s+)?(escuchar|la escucha|el modo escucha|modo escucha)\\b").containsMatchIn(text) ||
            Regex("\\bmodo escucha (desactivado|apagado|off)\\b").containsMatchIn(text) ||
            Regex("\\bdeja de escuchar\\b").containsMatchIn(text)
        ) {
            return LocalCommand.StopListening
        }

        if (Regex("\\b(inicia|iniciar|activa|activar|empieza|empezar|comienza|comenzar)\\s+(de\\s+)?(escuchar|la escucha|el modo escucha|modo escucha)\\b").containsMatchIn(text) ||
            Regex("\\bmodo escucha\\b").containsMatchIn(text) ||
            Regex("\\b(escuchame|ponte a escuchar)\\b").containsMatchIn(text)
        ) {
            return LocalCommand.StartListening
        }

        if (Regex("\\b(nueva|nuevo|empezar|inicia|iniciar)\\s+(conversacion|chat)\\b").containsMatchIn(text) ||
            Regex("\\bconversacion nueva\\b").containsMatchIn(text)
        ) {
            return LocalCommand.NewConversation
        }

        if (text.contains("bateria") || Regex("\\b(nivel de carga|carga del telefono)\\b").containsMatchIn(text)) {
            return LocalCommand.BatteryStatus
        }

        if (Regex("\\b(tengo|hay|esta|estado de la|revisa|comprueba|como esta|sin|con)\\s+(la\\s+)?(conexion|internet|red|wifi|datos moviles)\\b").containsMatchIn(text) ||
            Regex("\\b(estoy conectado|conectado a internet|wifi activo|datos moviles activos)\\b").containsMatchIn(text)
        ) {
            return LocalCommand.ConnectivityStatus
        }

        if (Regex("\\b(que dia es|que dia es hoy|dime la fecha|fecha de hoy|que fecha es|fecha actual|dia de hoy)\\b").containsMatchIn(text)) {
            return LocalCommand.TellDate
        }

        if (text.contains("linterna") || text.contains("flash")) {
            val off = Regex("\\b(apaga|apagar|desactiva|desactivar|quita|off)\\b").containsMatchIn(text)
            return LocalCommand.Torch(turnOn = !off)
        }

        if (Regex("\\b(abre|abrir|enciende|prende|inicia)\\s+(la\\s+)?camara\\b").containsMatchIn(text) ||
            Regex("\\b(toma|tomar|haz|saca)\\s+(una\\s+)?foto\\b").containsMatchIn(text)
        ) {
            return LocalCommand.OpenCamera
        }

        if (Regex("\\b(donde estoy|donde me encuentro|mi ubicacion|ubicacion actual|dime mi ubicacion|comparte mi ubicacion)\\b").containsMatchIn(text)) {
            return LocalCommand.ReportLocation
        }

        if (Regex("\\b(que hora es|dime la hora|la hora|hora actual|que hora)\\b").containsMatchIn(text)) {
            return LocalCommand.TellTime
        }

        Regex("\\b(llama|llamar|marca|marcar)\\s+(al?\\s+)?(numero\\s+)?(.+)").find(text)?.let { match ->
            val target = match.groupValues[4].trim()
            if (target.isNotBlank() && !target.contains("telefono")) {
                return LocalCommand.CallContact(target)
            }
        }

        Regex("\\b(envia|enviar|manda|mandar|escribe|escribir|prepara|preparar)\\s+(un\\s+)?(mensaje|whatsapp|sms)\\s+(a\\s+|para\\s+)?(.+)").find(text)?.let { match ->
            val rest = match.groupValues[5].trim()
            val split = Regex("\\s+(diciendo|que diga|con el texto|que ponga|para decir)\\s+").find(rest)
            if (split != null) {
                return LocalCommand.SendMessage(
                    contactName = rest.substring(0, split.range.first).trim(),
                    message = rest.substring(split.range.last + 1).trim()
                )
            }
            return LocalCommand.SendMessage(rest, "")
        }

        if (Regex("\\b(pausa|pausar|deten|detener|para)\\s+(la\\s+)?(musica|cancion|reproduccion)\\b").containsMatchIn(text)) {
            return LocalCommand.PauseMusic
        }

        if (Regex("^(play|dale play|reanuda|reanudar|continua|continuar|sigue)$").containsMatchIn(text) ||
            Regex("\\b(reanuda|reanudar|continua|continuar|dale play|sigue)\\b[^.]*\\b(musica|cancion|reproduccion)\\b").containsMatchIn(text) ||
            Regex("\\b(play|dale play)\\b.*\\b(musica|cancion|reproduccion)\\b").containsMatchIn(text)
        ) {
            return LocalCommand.ResumeMusic
        }

        if (Regex("\\b(sube|subele|subir|aumenta|aumentar|mas)\\b[^.]*\\b(volumen|audio|sonido)\\b").containsMatchIn(text)) {
            return LocalCommand.AdjustVolume(raise = true)
        }

        if (Regex("\\b(baja|bajale|bajar|disminuye|disminuir|menos)\\b[^.]*\\b(volumen|audio|sonido)\\b").containsMatchIn(text) ||
            Regex("\\b(baja|bajale|bajar)\\s+(la\\s+)?musica\\b").containsMatchIn(text)
        ) {
            return LocalCommand.AdjustVolume(raise = false)
        }

        if (Regex("\\b(reproduce|reproducir|pon|poner|escuchar)\\b").containsMatchIn(text) &&
            Regex("\\b(musica|canccion|cancion|canciones|playlist|spotify|album|tema)\\b").containsMatchIn(text)
        ) {
            val query = text
                .replace(Regex("\\b(reproduce|reproducir|pon|poner|escuchar|musica|cancion|canciones|playlist|album|tema|mi|una|la|el)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return LocalCommand.PlayMusic(query.ifBlank { null })
        }

        if (Regex("\\b(busca|buscar|googlea|consulta)\\b.*\\b(en internet|en la web|en google|en linea)\\b").containsMatchIn(text)) {
            val query = text
                .replace(Regex("\\b(busca|buscar|googlea|consulta|en internet|en la web|en google|en linea)\\b"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (query.isNotBlank()) return LocalCommand.WebSearch(query)
        }

        Regex("^(abre|abrir|lanza|lanzar|inicia|iniciar|ejecuta|ejecutar|entra a|entrar a)\\s+(la\\s+)?(app\\s+)?(.+)$").find(text)?.let { match ->
            val app = IntentText.canonicalApp(match.groupValues[4].trim())
            if (app.isNotBlank() && !app.startsWith("camara") && !app.startsWith("ajustes del")) {
                return LocalCommand.OpenApp(app)
            }
        }

        return LocalCommand.Unknown
    }
}
