package com.dcm.jarvis.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dcm.jarvis.domain.ai.ChatRole
import com.dcm.jarvis.domain.assistant.AssistantPhase
import com.dcm.jarvis.domain.assistant.ChatMessageUi
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.GlassIconButton
import com.dcm.jarvis.ui.components.GlassPanel
import com.dcm.jarvis.ui.components.HoloCore
import com.dcm.jarvis.ui.components.LocalImage
import com.dcm.jarvis.ui.components.ScreenHeader
import com.dcm.jarvis.ui.components.TypingDots
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ChatScreen(vm: JarvisViewModel, onBack: () -> Unit) {
    val state by vm.state.collectAsState()
    val listState = rememberLazyListState()

    LaunchedEffect(state.messages.size, state.phase) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(JarvisPalette.BackgroundDeep, JarvisPalette.Background)
                )
            )
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Conversación", eyebrow = "DCM JARVIS", onBack = onBack) {
                GlassIconButton(
                    icon = Icons.Outlined.Add,
                    contentDescription = "Nueva conversación",
                    onClick = { vm.newConversation() }
                )
            }

            if (state.messages.isEmpty()) {
                EmptyChat(vm, Modifier.weight(1f))
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    state = listState,
                    contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    items(state.messages, key = { it.id }) { message ->
                        MessageBubble(message)
                    }
                    if (state.phase == AssistantPhase.THINKING) {
                        item(key = "typing") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                                GlassPanel(
                                    shape = RoundedCornerShape(Radii.card),
                                    padding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)
                                ) {
                                    TypingDots()
                                }
                            }
                        }
                    }
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            ) {
                CommandBar(vm, state)
            }
        }
    }
}

@Composable
private fun EmptyChat(vm: JarvisViewModel, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        HoloCore(
            phase = AssistantPhase.IDLE,
            amplitude = 0.15f,
            modifier = Modifier.size(170.dp),
            onTap = { vm.listen() }
        )
        Spacer(Modifier.height(Spacing.lg))
        Text(
            "Sin mensajes todavía",
            style = MaterialTheme.typography.headlineMedium,
            color = JarvisPalette.TextPrimary
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "Pregunta lo que quieras o pide una acción del teléfono.",
            style = MaterialTheme.typography.bodyMedium,
            color = JarvisPalette.TextSecondary
        )
        Spacer(Modifier.height(Spacing.lg))
        PromptChips(onSend = { vm.send(it) })
    }
}

@Composable
private fun PromptChips(onSend: (String) -> Unit) {
    val prompts = listOf(
        "Abre WhatsApp",
        "Dime la hora",
        "Enciende la linterna",
        "¿Dónde estoy?",
        "Busca en internet el tiempo de mañana"
    )
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        prompts.forEach { prompt ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(Radii.panel))
                    .background(Color(0x0DFFFFFF))
                    .border(1.dp, JarvisPalette.Border, RoundedCornerShape(Radii.panel))
                    .clickable { onSend(prompt) }
                    .padding(horizontal = Spacing.md, vertical = Spacing.sm)
            ) {
                Text(prompt, style = MaterialTheme.typography.bodyMedium, color = JarvisPalette.TextSecondary)
            }
        }
    }
}

@Composable
private fun MessageBubble(message: ChatMessageUi) {
    val isUser = message.role == ChatRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .clip(RoundedCornerShape(Radii.card))
                .background(
                    when {
                        message.isError -> JarvisPalette.Danger.copy(alpha = 0.08f)
                        isUser -> JarvisPalette.Accent.copy(alpha = 0.10f)
                        else -> Color(0xCC0A1428)
                    }
                )
                .border(
                    1.dp,
                    when {
                        message.isError -> JarvisPalette.Danger.copy(alpha = 0.35f)
                        isUser -> JarvisPalette.Accent.copy(alpha = 0.3f)
                        else -> JarvisPalette.Border
                    },
                    RoundedCornerShape(Radii.card)
                )
                .padding(Spacing.sm)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isUser) "TÚ" else "JARVIS",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isUser) JarvisPalette.Accent else JarvisPalette.Cyan,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = formatTime(message.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisPalette.TextTertiary
                )
            }
            if (message.imageUri != null) {
                Spacer(Modifier.height(Spacing.xs))
                LocalImage(
                    uriText = message.imageUri,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                )
            }
            Spacer(Modifier.height(Spacing.xxs))
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (message.isError) JarvisPalette.Danger else JarvisPalette.TextPrimary
            )
        }
    }
}

private fun formatTime(epochMillis: Long): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("HH:mm", Locale("es", "ES")))
