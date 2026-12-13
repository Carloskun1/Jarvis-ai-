package com.dcm.jarvis.system.wake

/**
 * Decide si en un texto reconocido (parcial o final) está la palabra «Jarvis».
 * Un reconocedor local la escribe de muchas maneras («jarbei», «yavis»,
 * «jar vis»), así que se compara contra un conjunto curado de variantes reales
 * en lugar de usar distancia de edición suelta, que aceptaría palabras como
 * «jardín». Lógica pura: se prueba en la JVM sin Android.
 */
object WakeWordMatcher {

    private const val TARGET = "jarvis"

    /** Escrituras que devuelven los reconocedores locales al decir «Jarvis». */
    private val VARIANTS = setOf(
        TARGET, "jarbei", "yavis", "javis", "jarvez", "harvis", "yarvis",
        "jarbis", "jarvi", "jarviz", "jarvys", "charvis", "garvis",
        "larvis", "darvis", "jarbes", "yarbei", "yaviz", "harbis", "jarviss"
    )

    /** Minúsculas y sin acentos para comparar de forma estable. */
    fun normalize(text: String): String = text
        .lowercase()
        .replace('á', 'a')
        .replace('é', 'e')
        .replace('í', 'i')
        .replace('ó', 'o')
        .replace('ú', 'u')
        .replace('ü', 'u')

    /**
     * True si el texto contiene algo parecido a «Jarvis». Con sensibilidad alta
     * (≥ 0,8) acepta además cualquier palabra a distancia 1 de una variante.
     */
    fun matches(
        text: String,
        sensitivity: Float = WakeEngineSnapshot.DEFAULT_SENSITIVITY
    ): Boolean {
        val loose = sensitivity >= 0.8f
        val tokens = words(normalize(text))
        val candidates = buildList {
            addAll(tokens)
            tokens.zipWithNext { a, b -> add(a + b) }
        }
        return candidates.any { it.matchesJarvis(loose) }
    }

    private fun words(text: String): List<String> =
        text.split(Regex("[^a-zñ]+")).filter { it.isNotEmpty() }

    private fun String.matchesJarvis(loose: Boolean): Boolean {
        if (this in VARIANTS) return true
        if (!loose || length < 4) return false
        return VARIANTS.any { levenshtein(this, it) <= 1 }
    }

    private fun levenshtein(a: String, b: String): Int {
        var previous = IntArray(b.length + 1) { it }
        var current = IntArray(b.length + 1)
        for (i in 1..a.length) {
            current[0] = i
            for (j in 1..b.length) {
                current[j] = minOf(
                    previous[j] + 1,
                    current[j - 1] + 1,
                    previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[b.length]
    }
}
