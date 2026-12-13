package com.dcm.jarvis.system.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Prueba real de micrófono para los ajustes: abre el micrófono con AudioRecord,
 * mide el nivel y lo devuelve entre 0 y 1. No guarda ni envía el audio.
 */
class MicLevelMeter(private val context: Context) {

    data class Result(val peak: Float, val average: Float, val samples: Int)

    suspend fun measure(
        durationMillis: Long = 5_000,
        onLevel: (Float) -> Unit
    ): kotlin.Result<Result> = withContext(Dispatchers.IO) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return@withContext kotlin.Result.failure(IllegalStateException("mic_denied"))
        }

        val sampleRate = 16_000
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuffer <= 0) return@withContext kotlin.Result.failure(IllegalStateException("mic_unsupported"))

        val buffer = ShortArray(maxOf(minBuffer, sampleRate / 5))
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                buffer.size * 2
            )
        }.getOrNull() ?: return@withContext kotlin.Result.failure(IllegalStateException("mic_busy"))

        var peak = 0f
        var sum = 0f
        var blocks = 0
        try {
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                return@withContext kotlin.Result.failure(IllegalStateException("mic_busy"))
            }
            recorder.startRecording()
            val deadline = System.currentTimeMillis() + durationMillis
            while (System.currentTimeMillis() < deadline) {
                coroutineContext.ensureActive()
                val read = recorder.read(buffer, 0, buffer.size)
                if (read <= 0) continue
                var acc = 0.0
                for (i in 0 until read) {
                    val value = buffer[i].toDouble()
                    acc += value * value
                }
                val rms = sqrt(acc / read).toFloat()
                val normalized = normalize(rms)
                peak = maxOf(peak, normalized)
                sum += normalized
                blocks++
                onLevel(normalized)
            }
            kotlin.Result.success(Result(peak, if (blocks == 0) 0f else sum / blocks, blocks))
        } catch (failure: Exception) {
            kotlin.Result.failure(failure)
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
    }

    private fun normalize(rms: Float): Float {
        if (rms <= 0f) return 0f
        val db = 20.0 * log10((rms / Short.MAX_VALUE).toDouble())
        return ((db + 60.0) / 60.0).toFloat().coerceIn(0f, 1f)
    }
}
