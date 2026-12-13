package com.dcm.jarvis.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii

/** Superficie glassmorphism: vidrio ahumado con borde luminoso superior. */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(Radii.panel),
    padding: PaddingValues = PaddingValues(20.dp),
    highlighted: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val top = if (highlighted) Color(0x1AF2C14E) else Color(0x14FFFFFF)
    val bottom = if (highlighted) Color(0x0DF2C14E) else Color(0x05FFFFFF)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(
                BorderStroke(1.dp, if (highlighted) JarvisPalette.BorderStrong else JarvisPalette.Border),
                shape
            )
            .padding(padding),
        content = content
    )
}

/** Botón circular de vidrio, con superficie mínima táctil de 44 dp. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    tint: Color = JarvisPalette.TextPrimary,
    container: Color = Color(0x14FFFFFF),
    border: Color = JarvisPalette.Border,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(percent = 50))
            .background(container)
            .border(1.dp, border, RoundedCornerShape(percent = 50))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else JarvisPalette.TextTertiary,
            modifier = Modifier.size(size * 0.46f)
        )
    }
}
