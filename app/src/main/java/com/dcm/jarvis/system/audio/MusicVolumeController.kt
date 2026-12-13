package com.dcm.jarvis.system.audio

import android.content.Context
import android.media.AudioManager
import com.dcm.jarvis.domain.media.VolumeMath

/**
 * Volumen del canal multimedia (el de Spotify, YouTube Music y el reproductor
 * del sistema). Guarda el nivel previo al silencio para que «restaura el
 * volumen» devuelva exactamente lo que había.
 */
class MusicVolumeController(context: Context) {

    sealed interface Restore {
        data class Restored(val level: Int, val percent: Int) : Restore
        data object Unavailable : Restore
    }

    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun maxLevel(): Int = runCatching {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0
    }.getOrDefault(0)

    fun currentLevel(): Int = runCatching {
        audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
    }.getOrDefault(0)

    fun percent(level: Int = currentLevel()): Int = VolumeMath.percent(level, maxLevel())

    fun raise(): Int? = adjust(up = true)

    fun lower(): Int? = adjust(up = false)

    fun raiseToMax(): Int? {
        val max = maxLevel()
        if (max <= 0) return null
        return setLevel(max)
    }

    fun mute(): Int? {
        val current = currentLevel()
        if (current > 0) prefs.edit().putInt(KEY_MUTED_LEVEL, current).apply()
        return setLevel(0)
    }

    fun restore(): Restore {
        val target = VolumeMath.restoreLevel(prefs.getInt(KEY_MUTED_LEVEL, 0), maxLevel())
        val level = setLevel(target) ?: return Restore.Unavailable
        return Restore.Restored(level, VolumeMath.percent(level, maxLevel()))
    }

    private fun adjust(up: Boolean): Int? {
        val manager = audioManager ?: return null
        return try {
            manager.adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                0
            )
            currentLevel()
        } catch (blocked: SecurityException) {
            null
        } catch (unavailable: Throwable) {
            null
        }
    }

    private fun setLevel(level: Int): Int? {
        val manager = audioManager ?: return null
        return try {
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, level, 0)
            currentLevel()
        } catch (blocked: SecurityException) {
            null
        } catch (unavailable: Throwable) {
            null
        }
    }

    private companion object {
        const val PREFS = "jarvis_media"
        const val KEY_MUTED_LEVEL = "muted_level"
    }
}
