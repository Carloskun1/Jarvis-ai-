package com.dcm.jarvis.domain.local

/**
 * Normalización del texto que llega del reconocedor de voz local.
 *
 * Los motores en español confunden a menudo palabras parecidas («cansión»,
 * «bolumen») y añaden muletillas. Aquí se unifica todo antes de buscar
 * intenciones, de modo que una misma orden dicha de otra forma acabe en la
 * misma regla. Todo es local: no hay modelo ni red de por medio.
 */
object IntentText {

    /** Correcciones de palabras que los reconocedores offline escriben mal. */
    private val asrFixes = mapOf(
        "cansion" to "cancion",
        "canccion" to "cancion",
        "cansiones" to "canciones",
        "music" to "musica",
        "musik" to "musica",
        "muscia" to "musica",
        "bolumen" to "volumen",
        "volumn" to "volumen",
        "voluen" to "volumen",
        "siguente" to "siguiente",
        "siguinte" to "siguiente",
        "prosim" to "proximo",
        "reproduse" to "reproduce",
        "reprodusir" to "reproducir",
        "guasap" to "whatsapp",
        "wasap" to "whatsapp",
        "watsap" to "whatsapp",
        "yutub" to "youtube",
        "yotube" to "youtube",
        "mesenger" to "messenger",
        "instagran" to "instagram"
    )

    /** Formas de nombrar una app que el lanzador no reconoce tal cual. */
    private val appAliases = mapOf(
        "mi aplicacion de mensajes" to "mensajes",
        "la aplicacion de mensajes" to "mensajes",
        "aplicacion de mensajes" to "mensajes",
        "mi app de mensajes" to "mensajes",
        "app de mensajes" to "mensajes",
        "mis mensajes" to "mensajes",
        "mi aplicacion de correo" to "gmail",
        "la aplicacion de correo" to "gmail",
        "aplicacion de correo" to "gmail",
        "mi correo" to "gmail",
        "mi aplicacion de musica" to "youtube music",
        "la aplicacion de musica" to "youtube music",
        "mi aplicacion de fotos" to "google fotos",
        "la aplicacion de fotos" to "google fotos",
        "mi aplicacion de camara" to "camara",
        "la aplicacion de camara" to "camara"
    )

    fun normalize(raw: String): String = raw.lowercase()
        .replace(Regex("[áàä]"), "a")
        .replace(Regex("[éèë]"), "e")
        .replace(Regex("[íìï]"), "i")
        .replace(Regex("[óòö]"), "o")
        .replace(Regex("[úùü]"), "u")
        .replace(Regex("[ñ]"), "n")
        .replace(Regex("[¿?¡!.,;:()\"'«»]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** Palabras significativas, ya corregidas frente a errores del reconocedor. */
    fun tokens(raw: String): List<String> = normalize(raw)
        .split(' ')
        .filter { it.isNotBlank() }
        .map { asrFixes[it] ?: it }

    /** Nombre canónico de la app que el usuario acaba de nombrar. */
    fun canonicalApp(raw: String): String {
        val key = normalize(raw)
        appAliases[key]?.let { return it }
        return raw.trim().ifBlank { key }
    }

    /**
     * ¿Lo que ha oído el micrófono es el propio saludo de JARVIS?
     *
     * Con el reconocimiento arrancado en paralelo al saludo, el altavoz puede
     * colarse por el micrófono. Se compara el texto con el saludo para
     * descartarlo en vez de ejecutarlo como si fuera una orden.
     */
    fun isAckEcho(transcript: String, ack: String): Boolean {
        val heard = normalize(transcript)
        val expected = normalize(ack)
        if (heard.isBlank() || expected.isBlank()) return false
        if (heard == expected) return true
        val heardWords = heard.split(' ')
        val expectedWords = expected.split(' ')
        if (expected.startsWith(heard) && heard.length >= 6 && heardWords.size <= expectedWords.size) {
            return true
        }
        val a = heardWords.toSet()
        val b = expectedWords.toSet()
        if (a.size < 2) return false
        val overlap = a.intersect(b).size.toFloat() / maxOf(a.size, b.size)
        return overlap >= 0.75f
    }
}
