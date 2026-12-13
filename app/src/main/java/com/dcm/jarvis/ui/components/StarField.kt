package com.dcm.jarvis.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.dcm.jarvis.ui.theme.JarvisPalette
import kotlin.math.sin
import kotlin.random.Random

private data class Star(val x: Float, val y: Float, val radius: Float, val phase: Float)

/**
 * Fondo espacial: degradado radial profundo más un campo de partículas
 * determinista que parpadea con el tiempo. No usa imágenes para evitar
 * assets pesados y funciona igual en cualquier densidad de pantalla.
 */
@Composable
fun StarField(
    time: Float,
    modifier: Modifier = Modifier,
    accent: Color = JarvisPalette.Cyan
) {
    val stars = remember {
        val rnd = Random(7)
        List(90) {
            Star(
                x = rnd.nextFloat(),
                y = rnd.nextFloat(),
                radius = 0.6f + rnd.nextFloat() * 1.6f,
                phase = rnd.nextFloat() * 6.28f
            )
        }
    }
    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF0A1830), JarvisPalette.Background, JarvisPalette.BackgroundDeep),
                center = Offset(size.width * 0.5f, size.height * 0.42f),
                radius = size.maxDimension * 0.85f
            )
        )
        stars.forEach { star ->
            val twinkle = 0.35f + 0.65f * ((sin(time * 0.8f + star.phase) + 1f) / 2f)
            drawCircle(
                color = if (star.radius > 1.6f) accent.copy(alpha = 0.5f * twinkle) else Color.White.copy(alpha = 0.35f * twinkle),
                radius = star.radius * density,
                center = Offset(star.x * size.width, star.y * size.height)
            )
        }
    }
}
