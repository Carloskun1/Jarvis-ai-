package com.dcm.jarvis.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcm.jarvis.domain.assistant.AssistantPhase
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.BrandMark
import com.dcm.jarvis.ui.components.HoloCore
import com.dcm.jarvis.ui.components.StarField
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Spacing
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(vm: JarvisViewModel, onDone: () -> Unit) {
    val state by vm.state.collectAsState()
    val settings by vm.settings.collectAsState()
    var step by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        delay(600)
        step = 1
        delay(450)
        step = 2
        delay(500)
        step = 3
        delay(450)
        step = 4
        delay(550)
        onDone()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(JarvisPalette.BackgroundDeep)
            .clickable { onDone() }
    ) {
        StarField(time = step.toFloat())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "DCM // SISTEMA",
                style = MaterialTheme.typography.labelMedium,
                color = JarvisPalette.Accent,
                letterSpacing = 4.sp
            )
            Spacer(Modifier.height(Spacing.lg))
            BrandMark(showTagline = true)
            Spacer(Modifier.height(Spacing.xl))
            HoloCore(
                phase = AssistantPhase.IDLE,
                amplitude = 0.25f,
                modifier = Modifier.size(180.dp)
            )
            Spacer(Modifier.height(Spacing.xl))
            Text(
                "INICIANDO NÚCLEO HOLOGRÁFICO",
                style = MaterialTheme.typography.labelMedium,
                color = JarvisPalette.TextSecondary,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(Spacing.lg))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
            ) {
                BootLine(step >= 1, "Núcleo visual")
                BootLine(step >= 2, "Historial local cifrado en el dispositivo")
                BootLine(
                    step >= 3,
                    if (state.ttsReady) "Voz del sistema disponible" else "Voz del sistema no disponible"
                )
                BootLine(
                    step >= 4,
                    if (settings.hasActiveKey) "Proveedor de IA configurado" else "Proveedor de IA pendiente de clave"
                )
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                "DCM SOFTWARE · v1.0.0",
                style = MaterialTheme.typography.labelSmall,
                color = JarvisPalette.TextTertiary,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                "Toca para entrar",
                style = MaterialTheme.typography.labelSmall,
                color = JarvisPalette.TextTertiary.copy(alpha = 0.6f)
            )
        }
    }
}

@Composable
private fun BootLine(visible: Boolean, text: String) {
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(300)), exit = fadeOut(tween(150))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .background(JarvisPalette.Accent, androidx.compose.foundation.shape.CircleShape)
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = JarvisPalette.TextSecondary,
                fontWeight = FontWeight.Normal
            )
        }
    }
}
