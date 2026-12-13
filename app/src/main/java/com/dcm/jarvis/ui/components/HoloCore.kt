package com.dcm.jarvis.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dcm.jarvis.domain.assistant.AssistantPhase
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Núcleo holográfico: anillos concéntricos, arcos giratorios, partículas en
 * órbita y núcleo palpitante. La velocidad, el color y la amplitud dependen
 * del estado real del asistente y del nivel de micrófono.
 */
@Composable
fun HoloCore(
    phase: AssistantPhase,
    amplitude: Float,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {}
) {
    var seconds by remember { mutableFloatStateOf(0f) }
    val reducedMotion = rememberReducedMotion()
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        var start = 0L
        while (true) {
            withFrameNanos { now ->
                if (start == 0L) start = now
                seconds = (now - start) / 1_000_000_000f
            }
        }
    }

    val level by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(160),
        label = "nivel"
    )

    val accent = when (phase) {
        AssistantPhase.LISTENING -> JarvisPalette.Cyan
        AssistantPhase.THINKING -> JarvisPalette.Blue
        AssistantPhase.SPEAKING -> JarvisPalette.Accent
        AssistantPhase.ERROR -> JarvisPalette.Danger
        AssistantPhase.OFFLINE -> JarvisPalette.TextTertiary
        AssistantPhase.IDLE -> JarvisPalette.Accent
    }

    val activity = when (phase) {
        AssistantPhase.LISTENING -> 1.0f
        AssistantPhase.SPEAKING -> 0.85f
        AssistantPhase.THINKING -> 0.7f
        AssistantPhase.ERROR -> 0.4f
        else -> 0.25f
    }

    Box(
        modifier = modifier
            .semantics {
                contentDescription = "Núcleo JARVIS, estado ${phase.name.lowercase()}"
                role = Role.Button
                onClick(label = "Activar micrófono") { onTap(); true }
            }
            .pointerInput(Unit) { detectTapGestures { onTap() } }
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val base = size.minDimension / 2f
            val breathe = 1f + 0.025f * sin(seconds * 1.6f)
            val reactive = 1f + level * 0.12f * activity
            val r = base * 0.72f * breathe * reactive
            val t = seconds

            // Halo exterior
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.22f + 0.18f * level), Color.Transparent),
                    center = c,
                    radius = base * 1.15f
                ),
                radius = base * 1.15f,
                center = c
            )

            // Anillos base
            listOf(1.0f to 0.16f, 0.82f to 0.10f, 0.55f to 0.08f).forEach { (f, a) ->
                drawCircle(
                    color = accent.copy(alpha = a + 0.05f * level),
                    radius = r * f,
                    center = c,
                    style = Stroke(width = 1.2.dp.toPx())
                )
            }

            // Marcas tipo instrumento, girando lento
            rotate(degrees = t * 6f + level * 8f, pivot = c) {
                for (i in 0 until 72) {
                    val angle = (i / 72f) * 360f
                    if (i % 6 == 0) continue
                    val rad = Math.toRadians(angle.toDouble())
                    val outer = r * 0.97f
                    val inner = outer - (if (i % 3 == 0) 10.dp.toPx() else 5.dp.toPx())
                    val x1 = c.x + (cos(rad) * outer).toFloat()
                    val y1 = c.y + (sin(rad) * outer).toFloat()
                    val x2 = c.x + (cos(rad) * inner).toFloat()
                    val y2 = c.y + (sin(rad) * inner).toFloat()
                    drawLine(
                        color = accent.copy(alpha = 0.22f),
                        start = Offset(x1, y1),
                        end = Offset(x2, y2),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }

            // Arcos giratorios contrarrotantes
            fun arc(rotation: Float, radius: Float, startAngle: Float, sweep: Float, color: Color, width: Float) {
                rotate(degrees = rotation, pivot = c) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(color.copy(alpha = 0f), color.copy(alpha = 0.85f), color.copy(alpha = 0f)),
                            center = c
                        ),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(c.x - radius, c.y - radius),
                        size = Size(radius * 2, radius * 2),
                        style = Stroke(width = width, cap = StrokeCap.Round)
                    )
                }
            }

            val speedFast = if (phase == AssistantPhase.THINKING) 120f else 26f
            arc(t * speedFast, r * 0.93f, 0f, 92f, accent, 2.2.dp.toPx())
            arc(-t * 18f, r * 0.76f, 140f, 70f, JarvisPalette.Cyan, 1.8.dp.toPx())
            arc(t * 40f + level * 30f, r * 0.62f, 250f, 46f, accent.copy(alpha = 0.8f), 1.4.dp.toPx())

            // Partículas en órbita
            val particleCount = 26
            for (i in 0 until particleCount) {
                val seed = i * 12.9898f
                val angle = (i / particleCount.toFloat()) * 2f * PI.toFloat() + t * (0.25f + activity * 0.5f) + seed * 0.1f
                val orbit = (0.62f + 0.36f * ((i % 7) / 7f)) * r
                val wobble = sin(t * 2f + seed) * (6f + level * 12f) * density
                val x = c.x + cos(angle) * orbit + wobble * cos(angle + 1.2f)
                val y = c.y + sin(angle) * orbit + wobble * sin(angle + 1.2f)
                val alpha = 0.25f + 0.55f * ((sin(t * 2.4f + seed) + 1f) / 2f)
                drawCircle(
                    color = if (i % 3 == 0) JarvisPalette.Cyan.copy(alpha = alpha) else accent.copy(alpha = alpha),
                    radius = (0.9f + (i % 4) * 0.45f) * density,
                    center = Offset(x, y)
                )
            }

            // Núcleo interior y onda de escucha
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.55f + 0.25f * level),
                        accent.copy(alpha = 0.45f),
                        Color.Transparent
                    ),
                    center = c,
                    radius = r * 0.3f
                ),
                radius = r * 0.3f,
                center = c
            )
            drawCircle(color = accent.copy(alpha = 0.7f), radius = 2.4.dp.toPx(), center = c)
            drawCircle(
                color = accent.copy(alpha = 0.4f * (1f - level)),
                radius = r * (0.3f + 0.35f * level),
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }
}
