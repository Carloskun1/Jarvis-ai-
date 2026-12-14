package com.dcm.jarvis.system.audio

import android.media.AudioRecord
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AudioEffect
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import java.io.Closeable

/**
 * Procesado del micrófono mientras JARVIS escucha con música de fondo.
 *
 * Android no permite capturar el audio de otras aplicaciones, así que la
 * mejora se hace en la señal del micrófono: cancelación de eco (el altavoz deja
 * de tapar la voz), supresión de ruido y ganancia automática cuando el
 * teléfono las ofrece. No todas las roms traen los tres efectos; se informa de
 * lo que realmente quedó activo, sin darlo por hecho.
 */
class VoiceCaptureEffects private constructor(
    private val echoCanceller: AcousticEchoCanceler?,
    private val noiseSuppressor: NoiseSuppressor?,
    private val gainControl: AutomaticGainControl?
) : Closeable {

    val echoCancellationEnabled: Boolean get() = echoCanceller?.enabled == true
    val noiseSuppressionEnabled: Boolean get() = noiseSuppressor?.enabled == true
    val automaticGainEnabled: Boolean get() = gainControl?.enabled == true

    /** Resumen legible para el diagnóstico, con solo lo que está activo. */
    val summary: String
        get() = buildList {
            if (echoCancellationEnabled) add("AEC")
            if (noiseSuppressionEnabled) add("NS")
            if (automaticGainEnabled) add("AGC")
        }.joinToString(" · ").ifEmpty { "sin efectos disponibles" }

    override fun close() {
        runCatching { echoCanceller?.enabled = false }
        runCatching { echoCanceller?.release() }
        runCatching { noiseSuppressor?.enabled = false }
        runCatching { noiseSuppressor?.release() }
        runCatching { gainControl?.enabled = false }
        runCatching { gainControl?.release() }
    }

    companion object {
        fun attach(record: AudioRecord): VoiceCaptureEffects {
            if (record.state != AudioRecord.STATE_INITIALIZED) return VoiceCaptureEffects(null, null, null)
            val session = record.audioSessionId
            return VoiceCaptureEffects(
                enable(AcousticEchoCanceler.isAvailable()) {
                    AcousticEchoCanceler.create(session)?.apply { enabled = true }
                },
                enable(NoiseSuppressor.isAvailable()) {
                    NoiseSuppressor.create(session)?.apply { enabled = true }
                },
                enable(AutomaticGainControl.isAvailable()) {
                    AutomaticGainControl.create(session)?.apply { enabled = true }
                }
            )
        }

        private fun <T : AudioEffect> enable(available: Boolean, create: () -> T?): T? =
            if (!available) null else runCatching { create() }.getOrNull()
    }
}
