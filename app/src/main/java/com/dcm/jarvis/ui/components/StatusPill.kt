package com.dcm.jarvis.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcm.jarvis.domain.assistant.AssistantPhase
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Spacing
import com.dcm.jarvis.ui.theme.rememberReducedMotion

fun phaseColor(phase: AssistantPhase): Color = when (phase) {
    AssistantPhase.IDLE -> JarvisPalette.Accent
    AssistantPhase.LISTENING -> JarvisPalette.Cyan
    AssistantPhase.THINKING -> JarvisPalette.Blue
    AssistantPhase.SPEAKING -> JarvisPalette.Accent
    AssistantPhase.ERROR -> JarvisPalette.Danger
    AssistantPhase.OFFLINE -> JarvisPalette.TextTertiary
}

fun phaseLabel(phase: AssistantPhase): String = when (phase) {
    AssistantPhase.IDLE -> "EN LÍNEA"
    AssistantPhase.LISTENING -> "ESCUCHANDO"
    AssistantPhase.THINKING -> "PROCESANDO"
    AssistantPhase.SPEAKING -> "RESPONDIENDO"
    AssistantPhase.ERROR -> "ERROR"
    AssistantPhase.OFFLINE -> "SIN CONEXIÓN"
}

/** Píldora de estado: punto pulsante y etiqueta en mayúsculas. */
@Composable
fun StatusPill(
    phase: AssistantPhase,
    modifier: Modifier = Modifier
) {
    val color by animateColorAsState(phaseColor(phase), tween(300), label = "estadoColor")
    val reducedMotion = rememberReducedMotion()
    val transition = rememberInfiniteTransition(label = "pulso")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
        label = "pulsoAlpha"
    )
    Row(
        modifier = modifier
            .background(color.copy(alpha = 0.12f), CircleShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Box(
            Modifier
                .size(7.dp)
                .alpha(if (phase == AssistantPhase.IDLE || reducedMotion) 1f else pulse)
                .background(color, CircleShape)
        )
        Text(
            text = phaseLabel(phase),
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

/**
 * Cápsula de modo. Dice de un vistazo si JARVIS responde solo con reglas
 * locales o si el usuario activó el proveedor de IA opcional.
 */
@Composable
fun LocalModeChip(
    local: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = if (local) JarvisPalette.Accent else JarvisPalette.Cyan
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.42f), RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(
            text = if (local) "MODO LOCAL ACTIVO" else "MODO IA",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            letterSpacing = 1.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
