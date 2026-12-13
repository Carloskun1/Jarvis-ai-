package com.dcm.jarvis.system.audio

/**
 * Contrato de la sesión de audio que JARVIS abre mientras escucha o habla.
 * La implementación usa foco de audio transitorio con atenuación para no
 * interrumpir Spotify ni otros reproductores.
 */
interface AudioSessionManager {

    val isHolding: Boolean

    fun holdForWake(duckMedia: Boolean): Boolean

    fun release()
}
