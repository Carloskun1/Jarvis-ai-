package com.dcm.jarvis.ui.screens

import android.content.Intent
import android.speech.tts.Voice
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.GlassPanel
import com.dcm.jarvis.ui.components.ScreenHeader
import com.dcm.jarvis.ui.components.SectionLabel
import com.dcm.jarvis.ui.components.SettingRow
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing

@Composable
fun VoiceScreen(vm: JarvisViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val voices by vm.voices.collectAsState()
    val context = LocalContext.current
    var rate by remember(settings.ttsRate) { mutableFloatStateOf(settings.ttsRate) }
    var pitch by remember(settings.ttsPitch) { mutableFloatStateOf(settings.ttsPitch) }
    var volume by remember { mutableIntStateOf(vm.mediaVolume()) }
    val maxVolume = remember { vm.maxMediaVolume() }

    LaunchedEffect(Unit) { vm.refreshVoices() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(JarvisPalette.BackgroundDeep, JarvisPalette.Background)))
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Voz", eyebrow = "Text To Speech · español", onBack = onBack)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.md)
                    .navigationBarsPadding()
            ) {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        SettingRow(
                            title = "Responder en voz alta",
                            description = "Si lo desactivas, JARVIS solo mostrará el texto.",
                            checked = settings.speakReplies,
                            onCheckedChange = { vm.setSpeakReplies(it) }
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        SliderRow(
                            label = "Velocidad",
                            valueText = String.format("%.2f×", rate),
                            value = rate,
                            range = 0.5f..2f,
                            onChange = { rate = it },
                            onCommit = { vm.setTtsRate(rate) }
                        )
                        SliderRow(
                            label = "Tono",
                            valueText = String.format("%.2f", pitch),
                            value = pitch,
                            range = 0.5f..2f,
                            onChange = { pitch = it },
                            onCommit = { vm.setTtsPitch(pitch) }
                        )
                        SliderRow(
                            label = "Volumen multimedia",
                            valueText = "$volume / $maxVolume",
                            value = volume.toFloat(),
                            range = 0f..maxVolume.toFloat().coerceAtLeast(1f),
                            onChange = { volume = it.toInt() },
                            onCommit = { vm.setMediaVolume(volume) }
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            PrimaryButton("Probar voz", Modifier.weight(1f)) { vm.testVoice() }
                            SecondaryButton("Detener", Modifier.weight(1f)) { vm.stopSpeaking() }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("Voces en español del sistema")
                GlassPanel(Modifier.fillMaxWidth(), padding = PaddingValues(Spacing.sm)) {
                    Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        if (voices.isEmpty()) {
                            Text(
                                "No hay voces en español disponibles. Instala una voz en los ajustes de " +
                                    "síntesis de voz del sistema.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisPalette.TextSecondary
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            SecondaryButton("Abrir ajustes de voz del sistema", Modifier.fillMaxWidth()) {
                                runCatching {
                                    context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                                }
                            }
                        } else {
                            voices.forEach { voice ->
                                VoiceRow(
                                    voice = voice,
                                    selected = settings.ttsVoice == voice.name,
                                    onClick = {
                                        vm.setTtsVoice(voice.name)
                                        vm.testVoice()
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.md))
                Text(
                    "La voz usa el motor TextToSpeech del teléfono. Algunas voces requieren descargar datos " +
                        "o conexión a Internet; JARVIS respeta la que elijas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisPalette.TextTertiary
                )
                Spacer(Modifier.height(Spacing.lg))
            }
        }
    }
}

@Composable
private fun VoiceRow(voice: Voice, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(Radii.card))
            .background(if (selected) JarvisPalette.Accent.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.sm, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(22.dp)
                .border(1.dp, if (selected) JarvisPalette.Accent else JarvisPalette.Border, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(Icons.Outlined.Check, contentDescription = null, tint = JarvisPalette.Accent, modifier = Modifier.size(14.dp))
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                voice.name,
                style = MaterialTheme.typography.bodyMedium,
                color = JarvisPalette.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                buildString {
                    append(voice.locale.toLanguageTag())
                    if (voice.isNetworkConnectionRequired) append(" · requiere red")
                },
                style = MaterialTheme.typography.labelSmall,
                color = JarvisPalette.TextTertiary
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onCommit: () -> Unit
) {
    Column(Modifier.padding(vertical = Spacing.xxs)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = JarvisPalette.TextSecondary)
            Text(valueText, style = MaterialTheme.typography.bodyMedium, color = JarvisPalette.Accent)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            onValueChangeFinished = onCommit,
            colors = SliderDefaults.colors(
                thumbColor = JarvisPalette.Accent,
                activeTrackColor = JarvisPalette.Accent,
                inactiveTrackColor = Color(0xFF16233B)
            )
        )
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Radii.panel))
            .background(JarvisPalette.Accent)
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = JarvisPalette.BackgroundDeep)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Radii.panel))
            .border(1.dp, JarvisPalette.BorderStrong, RoundedCornerShape(Radii.panel))
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = JarvisPalette.Accent)
    }
}
