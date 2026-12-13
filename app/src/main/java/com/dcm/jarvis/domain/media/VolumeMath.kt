package com.dcm.jarvis.domain.media

/**
 * Aritmética del volumen multimedia. Vive aparte del controlador Android para
 * poder probarla sin dispositivo y para que el comando «restaura el volumen»
 * tenga un valor por defecto sensato cuando nunca hubo silencio previo.
 */
object VolumeMath {

    /** Nivel al que se vuelve tras silenciar: el guardado, o la mitad del máximo. */
    fun restoreLevel(saved: Int, max: Int): Int = when {
        max <= 0 -> 0
        saved in 1..max -> saved
        else -> (max / 2).coerceAtLeast(1)
    }

    fun percent(level: Int, max: Int): Int =
        if (max <= 0) 0 else ((level * 100) / max).coerceIn(0, 100)
}
