package com.dcm.jarvis.domain.media

/**
 * Decide a qué reproductor se envía una orden multimedia y si ese reproductor
 * realmente la admite. Es lógica pura: la capa Android traduce las sesiones de
 * `MediaSessionManager` a [MediaSessionSnapshot] y ejecuta el plan.
 *
 * Regla de honestidad: solo se informa de una orden aplicada cuando la sesión
 * declara la acción; si se usa un sustituto (play/pausa en lugar de pausa, o
 * pausa en lugar de parar) el plan lo marca como aproximado.
 */
enum class MediaCapability { PLAY, PAUSE, STOP, NEXT, PREVIOUS, TOGGLE }

enum class MediaControlAction {
    NEXT, PREVIOUS, PLAY, PAUSE, STOP;

    /** Acción exacta que debe declarar la sesión multimedia. */
    val capability: MediaCapability
        get() = when (this) {
            NEXT -> MediaCapability.NEXT
            PREVIOUS -> MediaCapability.PREVIOUS
            PLAY -> MediaCapability.PLAY
            PAUSE -> MediaCapability.PAUSE
            STOP -> MediaCapability.STOP
        }

    /**
     * Sustituto compatible cuando el reproductor solo publica play/pausa:
     * Spotify, YouTube Music y otros exponen ACTION_PLAY_PAUSE en vez de
     * PLAY y PAUSE por separado.
     */
    val fallback: MediaCapability?
        get() = when (this) {
            PLAY, PAUSE -> MediaCapability.TOGGLE
            STOP -> MediaCapability.PAUSE
            NEXT, PREVIOUS -> null
        }
}

data class MediaSessionSnapshot(
    val label: String,
    val playing: Boolean,
    val capabilities: Set<MediaCapability>,
    val lastActiveAt: Long = 0L
)

sealed interface MediaPlan {
    /** Sesión elegida; `exact` es falso cuando se usó el sustituto. */
    data class Target(val index: Int, val label: String, val exact: Boolean) : MediaPlan

    /** Hay reproductor, pero no admite la orden pedida. */
    data class Unsupported(val label: String) : MediaPlan

    /** No hay ninguna sesión multimedia activa. */
    data object NoSession : MediaPlan
}

object MediaControlPlanner {

    fun plan(action: MediaControlAction, sessions: List<MediaSessionSnapshot>): MediaPlan {
        if (sessions.isEmpty()) return MediaPlan.NoSession

        val ranked = sessions.withIndex().sortedWith(
            compareByDescending<IndexedValue<MediaSessionSnapshot>> { score(it.value, action) }
                .thenByDescending { if (action == MediaControlAction.PLAY) !it.value.playing else it.value.playing }
                .thenByDescending { it.value.lastActiveAt }
                .thenBy { it.index }
        )

        val best = ranked.first()
        return when (score(best.value, action)) {
            0 -> MediaPlan.Unsupported(best.value.label)
            2 -> MediaPlan.Target(best.index, best.value.label, exact = true)
            else -> MediaPlan.Target(best.index, best.value.label, exact = false)
        }
    }

    fun score(session: MediaSessionSnapshot, action: MediaControlAction): Int = when {
        session.capabilities.contains(action.capability) -> 2
        action.fallback?.let { session.capabilities.contains(it) } == true -> 1
        else -> 0
    }
}
