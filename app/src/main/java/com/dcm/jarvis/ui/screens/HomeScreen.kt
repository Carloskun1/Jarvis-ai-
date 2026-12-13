package com.dcm.jarvis.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcm.jarvis.domain.ai.ChatRole
import com.dcm.jarvis.domain.assistant.AssistantPhase
import com.dcm.jarvis.domain.assistant.AssistantUiState
import com.dcm.jarvis.domain.assistant.ListeningMode
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.BrandMark
import com.dcm.jarvis.ui.components.GlassPanel
import com.dcm.jarvis.ui.components.HoloCore
import com.dcm.jarvis.ui.components.LocalModeChip
import com.dcm.jarvis.ui.components.StarField
import com.dcm.jarvis.ui.components.StatusPill
import com.dcm.jarvis.ui.components.TypingDots
import com.dcm.jarvis.ui.components.phaseColor
import com.dcm.jarvis.ui.components.phaseLabel
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing
import com.dcm.jarvis.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class RailAction(val label: String, val icon: ImageVector, val route: String)

val railActions = listOf(
    RailAction("Hablar", Icons.Outlined.Mic, "listen"),
    RailAction("Escribir", Icons.Outlined.ChatBubbleOutline, "chat"),
    RailAction("Ver", Icons.Outlined.PhotoCamera, "camera"),
    RailAction("Lugar", Icons.Outlined.LocationOn, "location"),
    RailAction("Voz", Icons.Outlined.RecordVoiceOver, "voice"),
    RailAction("Ajustes", Icons.Outlined.Settings, "settings")
)

@Composable
fun HomeScreen(vm: JarvisViewModel, onNavigate: (String) -> Unit) {
    val state by vm.state.collectAsState()
    val reducedMotion = rememberReducedMotion()
    val time by produceState(0f) {
        if (reducedMotion) return@produceState
        var start = 0L
        while (true) {
            kotlinx.coroutines.delay(50)
            val now = System.nanoTime()
            if (start == 0L) start = now
            value = (now - start) / 1_000_000_000f
        }
    }
    val clock by produceClock()

    Box(Modifier.fillMaxSize()) {
        StarField(time = time)
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val wide = maxWidth >= 720.dp && maxHeight >= 600.dp
            when {
                wide -> WideHome(vm, state, clock, onNavigate)
                maxHeight < 560.dp -> ShortHome(vm, state, clock, onNavigate)
                else -> CompactHome(vm, state, clock, onNavigate, maxHeight)
            }
        }
    }
}

@Composable
private fun CompactHome(
    vm: JarvisViewModel,
    state: AssistantUiState,
    clock: LocalDateTime,
    onNavigate: (String) -> Unit,
    maxHeight: Dp
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = Spacing.lg, end = 76.dp, top = Spacing.sm, bottom = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            BrandMark()
            Spacer(Modifier.weight(1f))
            StatusPill(state.phase)
        }

        Spacer(Modifier.height(Spacing.xs))
        LocalModeChip(local = state.localMode, onClick = { onNavigate("settings") })

        Spacer(Modifier.height(Spacing.md))
        HomeHero(compact = true, showBody = maxHeight >= 720.dp)
        Spacer(Modifier.height(Spacing.md))
        ClockBlock(clock)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val coreSize = (minOf(maxWidth, maxHeight) * 0.94f).coerceIn(120.dp, 340.dp)
                HoloCore(
                    phase = state.phase,
                    amplitude = state.amplitude,
                    modifier = Modifier.size(coreSize),
                    onTap = { if (state.phase == AssistantPhase.LISTENING) vm.stopListening() else vm.listen() }
                )
            }
        }

        CoreCaption(state)
        Spacer(Modifier.height(Spacing.sm))
        PrimaryAction(vm, state, Modifier.align(Alignment.CenterHorizontally))
        if (hasTranscriptContent(state)) {
            Spacer(Modifier.height(Spacing.sm))
            TranscriptPreview(state, onOpenChat = { onNavigate("chat") })
        }
        Spacer(Modifier.height(Spacing.sm))
        CommandBar(vm, state)
    }
}

@Composable
private fun ShortHome(
    vm: JarvisViewModel,
    state: AssistantUiState,
    clock: LocalDateTime,
    onNavigate: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = Spacing.lg, end = 76.dp, top = Spacing.sm, bottom = Spacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            BrandMark()
            Spacer(Modifier.weight(1f))
            StatusPill(state.phase)
        }

        Spacer(Modifier.height(Spacing.xs))
        LocalModeChip(local = state.localMode, onClick = { onNavigate("settings") })

        Spacer(Modifier.height(Spacing.md))
        HomeHero(compact = true, showBody = false)
        Spacer(Modifier.height(Spacing.sm))
        ClockBlock(clock)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(208.dp),
            contentAlignment = Alignment.Center
        ) {
            HoloCore(
                phase = state.phase,
                amplitude = state.amplitude,
                modifier = Modifier.size(200.dp),
                onTap = { if (state.phase == AssistantPhase.LISTENING) vm.stopListening() else vm.listen() }
            )
        }

        CoreCaption(state)
        Spacer(Modifier.height(Spacing.sm))
        PrimaryAction(vm, state, Modifier.align(Alignment.CenterHorizontally))
        if (hasTranscriptContent(state)) {
            Spacer(Modifier.height(Spacing.sm))
            TranscriptPreview(state, onOpenChat = { onNavigate("chat") })
        }
        Spacer(Modifier.height(Spacing.sm))
        CommandBar(vm, state)
    }
}

@Composable
private fun WideHome(
    vm: JarvisViewModel,
    state: AssistantUiState,
    clock: LocalDateTime,
    onNavigate: (String) -> Unit
) {
    Row(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = Spacing.xl, end = 96.dp, top = Spacing.md, bottom = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xl)
    ) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(showTagline = true)
                Spacer(Modifier.weight(1f))
                StatusPill(state.phase)
            }
            Spacer(Modifier.height(Spacing.xs))
            LocalModeChip(local = state.localMode, onClick = { onNavigate("settings") })
            Spacer(Modifier.height(Spacing.lg))
            HomeHero(compact = false)
            Spacer(Modifier.height(Spacing.md))
            ClockBlock(clock)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val coreSize = (minOf(maxWidth, maxHeight) * 0.92f).coerceIn(180.dp, 380.dp)
                    HoloCore(
                        phase = state.phase,
                        amplitude = state.amplitude,
                        modifier = Modifier.size(coreSize),
                        onTap = { if (state.phase == AssistantPhase.LISTENING) vm.stopListening() else vm.listen() }
                    )
                }
            }
            CoreCaption(state)
            Spacer(Modifier.height(Spacing.md))
            PrimaryAction(vm, state, Modifier.align(Alignment.CenterHorizontally))
        }

        Column(Modifier.width(380.dp).fillMaxHeight()) {
            GlassPanel(Modifier.fillMaxSize(), padding = androidx.compose.foundation.layout.PaddingValues(Spacing.lg)) {
                Column(Modifier.fillMaxSize()) {
                    Text("CONVERSACIÓN", style = MaterialTheme.typography.labelMedium, color = JarvisPalette.TextTertiary)
                    Spacer(Modifier.height(Spacing.sm))
                    TranscriptList(state, Modifier.weight(1f))
                    Spacer(Modifier.height(Spacing.sm))
                    CommandBar(vm, state)
                }
            }
        }
    }
}

@Composable
private fun HomeHero(compact: Boolean, showBody: Boolean = true) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "DCM JARVIS · SISTEMA ACTIVO",
            style = MaterialTheme.typography.labelMedium,
            color = JarvisPalette.Accent,
            letterSpacing = 2.4.sp,
            maxLines = 1
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "Tu asistente holográfico, listo para escuchar",
            style = if (compact) {
                MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 20.sp,
                    lineHeight = 26.sp
                )
            } else {
                MaterialTheme.typography.headlineLarge
            },
            color = JarvisPalette.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        if (showBody) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = if (compact) {
                    "Habla, escribe o toca el núcleo. Hablar, Ver, Lugar y Voz a un toque."
                } else {
                    "Núcleo circular animado al centro, estado de conexión verificado y acceso " +
                        "inmediato a Hablar, Ver, Lugar y Voz desde el panel lateral."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = JarvisPalette.TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PrimaryAction(vm: JarvisViewModel, state: AssistantUiState, modifier: Modifier = Modifier) {
    val listening = state.phase == AssistantPhase.LISTENING
    val thinking = state.phase == AssistantPhase.THINKING
    val label = when {
        listening -> "Detener escucha"
        thinking -> "Procesando…"
        state.phase == AssistantPhase.ERROR -> "Hablar de nuevo"
        else -> "Iniciar conversación"
    }
    Button(
        onClick = { if (listening) vm.stopListening() else vm.listen() },
        enabled = !thinking,
        shape = RoundedCornerShape(percent = 50),
        colors = ButtonDefaults.buttonColors(
            containerColor = JarvisPalette.Accent,
            contentColor = JarvisPalette.BackgroundDeep,
            disabledContainerColor = JarvisPalette.SurfaceRaised,
            disabledContentColor = JarvisPalette.Accent
        ),
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Icon(
            imageVector = if (listening) Icons.Rounded.Stop else Icons.Outlined.Mic,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(text = label, style = MaterialTheme.typography.labelLarge)
    }
}

private fun hasTranscriptContent(state: AssistantUiState): Boolean =
    state.messages.isNotEmpty() ||
        state.transcript.isNotBlank() ||
        state.phase == AssistantPhase.LISTENING ||
        state.phase == AssistantPhase.THINKING ||
        state.phase == AssistantPhase.ERROR

@Composable
private fun ClockBlock(clock: LocalDateTime) {
    val timeText = clock.format(DateTimeFormatter.ofPattern("HH:mm", Locale("es", "ES")))
    val dateText = clock.format(DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale("es", "ES")))
        .replaceFirstChar { it.uppercase() }
    Column {
        Text(
            text = timeText,
            style = MaterialTheme.typography.displayMedium,
            color = JarvisPalette.TextPrimary,
            fontWeight = FontWeight.Light
        )
        Text(
            text = dateText.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = JarvisPalette.Accent,
            letterSpacing = 2.sp
        )
    }
}

@Composable
private fun CoreCaption(state: AssistantUiState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = phaseLabel(state.phase),
            style = MaterialTheme.typography.labelMedium,
            color = phaseColor(state.phase),
            letterSpacing = 3.sp
        )
        Text(
            text = state.statusDetail,
            style = MaterialTheme.typography.bodyMedium,
            color = JarvisPalette.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TranscriptPreview(state: AssistantUiState, onOpenChat: () -> Unit) {
    val listening = state.phase == AssistantPhase.LISTENING
    val thinking = state.phase == AssistantPhase.THINKING
    val text = when {
        listening && state.transcript.isNotBlank() -> state.transcript
        listening -> "Te escucho…"
        thinking -> "Procesando tu solicitud…"
        state.phase == AssistantPhase.ERROR && !state.error.isNullOrBlank() -> state.error
        else -> state.messages.lastOrNull { it.role == ChatRole.ASSISTANT }?.text
            ?: "Puedo abrir apps, llamar, ver por la cámara o conversar contigo."
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(Color(0x0DFFFFFF))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .width(2.dp)
                .height(28.dp)
                .background(phaseColor(state.phase), RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(Spacing.sm))
        if (thinking) {
            TypingDots(Modifier.padding(end = Spacing.xs))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = when {
                state.phase == AssistantPhase.ERROR -> JarvisPalette.Danger
                listening && state.transcript.isNotBlank() -> JarvisPalette.Cyan
                else -> JarvisPalette.TextSecondary
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = Spacing.xs)
        )
        if (state.messages.isNotEmpty()) {
            IconButton(onClick = onOpenChat, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "Abrir conversación",
                    tint = JarvisPalette.TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun TranscriptList(state: AssistantUiState, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        val recent = state.messages.takeLast(6)
        if (recent.isEmpty()) {
            Text(
                "Sin mensajes todavía. Escribe o habla para empezar.",
                style = MaterialTheme.typography.bodyMedium,
                color = JarvisPalette.TextTertiary
            )
        }
        recent.forEach { message ->
            val isUser = message.role == ChatRole.USER
            Text(
                text = if (isUser) "Tú: ${message.text}" else "JARVIS: ${message.text}",
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    message.isError -> JarvisPalette.Danger
                    isUser -> JarvisPalette.TextSecondary
                    else -> JarvisPalette.TextPrimary
                },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (state.phase == AssistantPhase.THINKING) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TypingDots(Modifier.padding(end = Spacing.xs))
                Text("Pensando…", style = MaterialTheme.typography.bodyMedium, color = JarvisPalette.Blue)
            }
        }
    }
}

@Composable
fun CommandBar(vm: JarvisViewModel, state: AssistantUiState) {
    var draft by remember { mutableStateOf("") }
    val listening = state.phase == AssistantPhase.LISTENING
    val continuous = state.listeningMode == ListeningMode.CONTINUOUS
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            modifier = Modifier.weight(1f),
            placeholder = {
                Text(
                    if (listening) "Escuchando…" else "Escribe o dicta",
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisPalette.TextTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            singleLine = true,
            shape = RoundedCornerShape(Radii.panel),
            textStyle = MaterialTheme.typography.bodyLarge,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = {
                if (draft.isNotBlank()) {
                    vm.send(draft)
                    draft = ""
                }
            }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0x14FFFFFF),
                unfocusedContainerColor = Color(0x0DFFFFFF),
                focusedBorderColor = JarvisPalette.Accent.copy(alpha = 0.6f),
                unfocusedBorderColor = JarvisPalette.Border,
                focusedTextColor = JarvisPalette.TextPrimary,
                unfocusedTextColor = JarvisPalette.TextPrimary,
                cursorColor = JarvisPalette.Accent
            ),
            trailingIcon = {
                IconButton(
                    onClick = {
                        if (draft.isNotBlank()) {
                            vm.send(draft)
                            draft = ""
                        }
                    },
                    enabled = draft.isNotBlank(),
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        Icons.Outlined.Send,
                        contentDescription = "Enviar comando",
                        tint = if (draft.isNotBlank()) JarvisPalette.Accent else JarvisPalette.TextTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(percent = 50))
                .background(if (listening) JarvisPalette.Cyan.copy(alpha = 0.22f) else JarvisPalette.Accent.copy(alpha = 0.14f))
                .border(
                    1.dp,
                    if (listening) JarvisPalette.Cyan.copy(alpha = 0.8f) else JarvisPalette.Accent.copy(alpha = 0.55f),
                    RoundedCornerShape(percent = 50)
                ),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = {
                    if (listening) vm.stopListening() else vm.listen()
                },
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = if (listening) Icons.Rounded.Stop else Icons.Outlined.Mic,
                    contentDescription = if (listening) "Detener micrófono" else "Hablar con JARVIS",
                    tint = if (listening) JarvisPalette.Cyan else JarvisPalette.Accent,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
    if (continuous) {
        Text(
            "Escucha continua activa · di «Jarvis» y tu orden",
            style = MaterialTheme.typography.labelSmall,
            color = JarvisPalette.Cyan,
            modifier = Modifier.padding(top = Spacing.xxs)
        )
    } else if (!state.online) {
        Text(
            "Sin conexión: los comandos locales siguen funcionando",
            style = MaterialTheme.typography.labelSmall,
            color = JarvisPalette.Warning,
            modifier = Modifier.padding(top = Spacing.xxs)
        )
    }
}

private fun Modifier.railBorder(color: Color) =
    this.border(1.dp, color, RoundedCornerShape(Radii.panel))

@Composable
fun SideRail(activeRoute: String, onNavigate: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .widthIn(min = 52.dp)
            .clip(RoundedCornerShape(Radii.panel))
            .background(Color(0x99081220))
            .railBorder(JarvisPalette.Border)
            .padding(vertical = Spacing.xs, horizontal = Spacing.xxs),
        verticalArrangement = Arrangement.spacedBy(Spacing.xxs),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        railActions.forEach { action ->
            val active = action.route == activeRoute
            IconButton(
                onClick = { onNavigate(action.route) },
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.label,
                    tint = if (active) JarvisPalette.Accent else JarvisPalette.TextSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun produceClock(): androidx.compose.runtime.State<LocalDateTime> =
    produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1000)
        }
    }
