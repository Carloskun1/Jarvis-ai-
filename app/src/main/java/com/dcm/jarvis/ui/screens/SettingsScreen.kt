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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcm.jarvis.domain.ai.AiProviderId
import com.dcm.jarvis.domain.assistant.DiagnosticRow
import com.dcm.jarvis.system.wake.WakeEngineState
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.GlassPanel
import com.dcm.jarvis.ui.components.InfoRow
import com.dcm.jarvis.ui.components.ScreenHeader
import com.dcm.jarvis.ui.components.SectionLabel
import com.dcm.jarvis.ui.components.SettingRow
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: JarvisViewModel,
    onBack: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenPermissions: () -> Unit
) {
    val settings by viewModel.settings.collectAsState()
    val assistant by viewModel.state.collectAsState()
    var baseUrl by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var model by remember(settings.model) { mutableStateOf(settings.model) }
    var visionModel by remember(settings.visionModel) { mutableStateOf(settings.visionModel) }
    var geminiModel by remember(settings.geminiModel) { mutableStateOf(settings.geminiModel) }
    var geminiVision by remember(settings.geminiVisionModel) { mutableStateOf(settings.geminiVisionModel) }
    var apiKey by remember { mutableStateOf("") }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var contextWindow by remember(settings.contextWindow) { mutableFloatStateOf(settings.contextWindow.toFloat()) }
    var savedNotice by remember { mutableStateOf<String?>(null) }
    var wakeSensitivity by remember(settings.wakeSensitivity) { mutableFloatStateOf(settings.wakeSensitivity) }
    var endSilenceMs by remember(settings.endOfSpeechSilenceMillis) {
        mutableFloatStateOf(settings.endOfSpeechSilenceMillis.toFloat())
    }
    val diagnostics by viewModel.diagnostics.collectAsState()
    val selfTestRunning by viewModel.selfTestRunning.collectAsState()
    val selfTestReport by viewModel.selfTestReport.collectAsState()

    LaunchedEffect(assistant.conversationPhase) { viewModel.refreshDiagnostics() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(JarvisPalette.BackgroundDeep, JarvisPalette.Background)))
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Ajustes", eyebrow = "DCM JARVIS", onBack = onBack)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.md)
            ) {
                SectionLabel("Modo local")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (settings.localMode) JarvisPalette.Accent else JarvisPalette.Cyan)
                            )
                            Text(
                                text = if (settings.localMode) "MODO LOCAL ACTIVO" else "MODO IA",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (settings.localMode) JarvisPalette.Accent else JarvisPalette.Cyan,
                                letterSpacing = 1.6.sp
                            )
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            text = if (settings.localMode) {
                                "Las órdenes se interpretan en el teléfono con reglas y palabras clave. " +
                                    "No se envía audio ni texto a ningún proveedor y no hace falta ninguna clave API."
                            } else {
                                "Las frases que no son comandos locales se envían al proveedor de IA configurado abajo."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisPalette.TextSecondary
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        SettingRow(
                            title = "Solo comandos locales (sin IA)",
                            description = "Activo por defecto: apps, música, volumen, linterna, batería y conexión funcionan sin Internet.",
                            checked = settings.localMode
                        ) { viewModel.setLocalMode(it) }
                        SettingRow(
                            title = "Preferir reconocimiento sin conexión",
                            description = if (assistant.onDeviceRecognitionAvailable) {
                                "Android ofrece reconocimiento en el dispositivo; JARVIS lo usa cuando está disponible."
                            } else {
                                "Este teléfono no ofrece reconocimiento en el dispositivo: el sistema puede usar la red para dictar."
                            },
                            checked = settings.preferOfflineRecognition
                        ) { viewModel.setPreferOfflineRecognition(it) }
                        Spacer(Modifier.height(Spacing.xs))
                        InfoRow("Palabra clave", "Vosk · local")
                        InfoRow("Reconocimiento", "Android · español")
                        InfoRow("Idioma", settings.recognizerLocale)
                        InfoRow(
                            "En el dispositivo",
                            if (assistant.onDeviceRecognitionAvailable) "Disponible" else "No disponible"
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "Con el modo local activo, JARVIS no abre conexiones a proveedores de IA: la batería, la " +
                                "conexión y los comandos se resuelven en el teléfono.",
                            style = MaterialTheme.typography.bodySmall,
                            color = JarvisPalette.TextTertiary
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.lg))

                SectionLabel("Inteligencia artificial (opcional)")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        Text(
                            "Opcional. Con el modo local activo no se usa ninguna clave ni se envía nada a la nube.",
                            style = MaterialTheme.typography.bodySmall,
                            color = JarvisPalette.TextTertiary
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Text("Proveedor", style = MaterialTheme.typography.bodyLarge, color = JarvisPalette.TextPrimary)
                        Spacer(Modifier.height(Spacing.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            ProviderChip(
                                label = "OpenAI compatible",
                                selected = settings.provider == AiProviderId.OPENAI_COMPATIBLE,
                                modifier = Modifier.weight(1f)
                            ) { viewModel.setProvider(AiProviderId.OPENAI_COMPATIBLE) }
                            ProviderChip(
                                label = "Google Gemini",
                                selected = settings.provider == AiProviderId.GEMINI,
                                modifier = Modifier.weight(1f)
                            ) { viewModel.setProvider(AiProviderId.GEMINI) }
                        }
                        Spacer(Modifier.height(Spacing.sm))

                        if (settings.provider == AiProviderId.OPENAI_COMPATIBLE) {
                            JarvisField("URL base", baseUrl, { baseUrl = it }, KeyboardType.Uri,
                                hint = "https://api.openai.com/v1 · también Ollama/LM Studio")
                            Spacer(Modifier.height(Spacing.xs))
                            JarvisField("Modelo de texto", model, { model = it })
                            Spacer(Modifier.height(Spacing.xs))
                            JarvisField("Modelo de visión", visionModel, { visionModel = it })
                        } else {
                            JarvisField("Modelo de texto", geminiModel, { geminiModel = it })
                            Spacer(Modifier.height(Spacing.xs))
                            JarvisField("Modelo de visión", geminiVision, { geminiVision = it })
                        }

                        Spacer(Modifier.height(Spacing.sm))
                        SecondaryButton("Guardar modelos", Modifier.fillMaxWidth()) {
                            viewModel.setBaseUrl(baseUrl)
                            viewModel.setModel(model)
                            viewModel.setVisionModel(visionModel)
                            viewModel.setGeminiModel(geminiModel)
                            viewModel.setGeminiVisionModel(geminiVision)
                            savedNotice = "Modelos guardados"
                        }

                        Spacer(Modifier.height(Spacing.md))
                        Text(
                            "Clave API (${if (settings.provider == AiProviderId.GEMINI) "Gemini" else "OpenAI-compatible"})",
                            style = MaterialTheme.typography.bodyLarge,
                            color = JarvisPalette.TextPrimary
                        )
                        Spacer(Modifier.height(Spacing.xxs))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(
                                        if (settings.hasActiveKey) JarvisPalette.Success else JarvisPalette.Warning,
                                        CircleShape
                                    )
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(
                                if (settings.hasActiveKey) "Clave configurada y cifrada en el dispositivo"
                                else "Sin clave: la conversación con IA está desactivada",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisPalette.TextSecondary
                            )
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            placeholder = { Text("Pega aquí la clave nueva", color = JarvisPalette.TextTertiary) },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            shape = RoundedCornerShape(Radii.card),
                            colors = fieldColors()
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            PrimaryButton("Guardar clave", Modifier.weight(1f)) {
                                viewModel.saveApiKey(settings.provider, apiKey) {
                                    apiKey = ""
                                    savedNotice = "Clave guardada cifrada"
                                }
                            }
                            SecondaryButton("Eliminar", Modifier.weight(1f)) {
                                viewModel.clearKey(settings.provider)
                                savedNotice = "Clave eliminada"
                            }
                        }
                        savedNotice?.let {
                            Spacer(Modifier.height(Spacing.xs))
                            Text(it, style = MaterialTheme.typography.labelSmall, color = JarvisPalette.Success)
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("Conversación")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Memoria de contexto", style = MaterialTheme.typography.bodyLarge, color = JarvisPalette.TextPrimary)
                            Text("${contextWindow.toInt()} mensajes", style = MaterialTheme.typography.bodyMedium, color = JarvisPalette.Accent)
                        }
                        Slider(
                            value = contextWindow,
                            onValueChange = { contextWindow = it },
                            valueRange = 0f..40f,
                            steps = 7,
                            onValueChangeFinished = { viewModel.setContextWindow(contextWindow.toInt()) },
                            colors = SliderDefaults.colors(
                                thumbColor = JarvisPalette.Accent,
                                activeTrackColor = JarvisPalette.Accent,
                                inactiveTrackColor = Color(0xFF16233B)
                            )
                        )
                        SettingRow(
                            title = "Guardar historial en el dispositivo",
                            description = "Base de datos local; nunca se sube a un servidor propio.",
                            checked = settings.saveHistory,
                            onCheckedChange = { viewModel.setSaveHistory(it) }
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("Voz y reconocimiento")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        NavigationRow("Configurar voz y volumen", onOpenVoice)
                        Spacer(Modifier.height(Spacing.sm))
                        Text("Idioma del reconocimiento", style = MaterialTheme.typography.bodyLarge, color = JarvisPalette.TextPrimary)
                        Spacer(Modifier.height(Spacing.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            listOf("es-ES" to "España", "es-MX" to "México", "es-US" to "EE. UU.").forEach { (tag, label) ->
                                ProviderChip(
                                    label = label,
                                    selected = settings.recognizerLocale == tag,
                                    modifier = Modifier.weight(1f)
                                ) { viewModel.setLocale(tag) }
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        SettingRow(
                            title = "Escucha continua en la app",
                            description = "Mantiene el micrófono abierto mientras usas la app. La escucha con el teléfono bloqueado la controla «Activación por voz».",
                            checked = settings.continuousListening,
                            onCheckedChange = { viewModel.setContinuousListening(it) }
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        SettingRow(
                            title = "Conversación continua",
                            description = "Después de responder vuelve a escuchar sin repetir «Jarvis». Se corta con «adiós», «eso es todo» o al pausar el micrófono.",
                            checked = settings.continuousConversation,
                            onCheckedChange = { viewModel.setContinuousConversation(it) }
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            "Fin de frase · ${settings.endOfSpeechSilenceMillis} ms",
                            style = MaterialTheme.typography.bodyLarge,
                            color = JarvisPalette.TextPrimary
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "Silencio que espera antes de dar tu orden por terminada. Menos tiempo procesa antes; más tiempo tolera pausas al hablar.",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisPalette.TextTertiary
                        )
                        Slider(
                            value = endSilenceMs,
                            onValueChange = { endSilenceMs = it },
                            onValueChangeFinished = {
                                viewModel.setEndOfSpeechSilence(endSilenceMs.roundToInt())
                            },
                            valueRange = 400f..2500f,
                            steps = 20,
                            colors = SliderDefaults.colors(
                                thumbColor = JarvisPalette.Accent,
                                activeTrackColor = JarvisPalette.Accent.copy(alpha = 0.8f),
                                inactiveTrackColor = JarvisPalette.Border
                            )
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("Activación por voz")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        WakeStatusBanner(
                            state = assistant.wakeState,
                            detail = assistant.wakeDetail,
                            enabled = settings.wakeWordEnabled,
                            micLevel = assistant.micLevel,
                            micTesting = assistant.micTestActive,
                            onRetry = { viewModel.retryWakeModel() }
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        SettingRow(
                            title = "Escuchar «Jarvis» siempre",
                            description = "Servicio en primer plano con notificación persistente. El audio se procesa en el teléfono y no se envía a Gemini.",
                            checked = settings.wakeWordEnabled,
                            onCheckedChange = { viewModel.setWakeEnabled(it) }
                        )
                        SettingRow(
                            title = "Atenuar la música al llamarme",
                            description = "Pide foco de audio con atenuación: Spotify u otra app bajan el volumen y conservan su sesión.",
                            checked = settings.duckMediaWhileListening,
                            onCheckedChange = { viewModel.setDuckMedia(it) }
                        )
                        SettingRow(
                            title = "Responder con el teléfono bloqueado",
                            description = "Usa la respuesta hablada y el reconocimiento con la pantalla bloqueada, sin saltarse el bloqueo seguro.",
                            checked = settings.wakeAnswerWhileLocked,
                            onCheckedChange = { viewModel.setWakeAnswerLocked(it) }
                        )

                        Spacer(Modifier.height(Spacing.md))
                        Text(
                            "Sensibilidad · ${(wakeSensitivity * 100).toInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = JarvisPalette.TextPrimary
                        )
                        Slider(
                            value = wakeSensitivity,
                            onValueChange = { wakeSensitivity = it },
                            onValueChangeFinished = { viewModel.setWakeSensitivity(wakeSensitivity) },
                            valueRange = 0.1f..0.95f,
                            colors = SliderDefaults.colors(
                                thumbColor = JarvisPalette.Accent,
                                activeTrackColor = JarvisPalette.Accent.copy(alpha = 0.8f),
                                inactiveTrackColor = JarvisPalette.Border
                            )
                        )
                        Text(
                            "Más sensibilidad detecta «Jarvis» desde más lejos y también acepta más falsos positivos.",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisPalette.TextTertiary
                        )

                        Spacer(Modifier.height(Spacing.md))
                        Text(
                            "Respuesta de activación",
                            style = MaterialTheme.typography.labelLarge,
                            color = JarvisPalette.TextPrimary
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            listOf("A sus órdenes", "Le escucho", "Dígame").forEach { phrase ->
                                ProviderChip(
                                    label = phrase,
                                    selected = settings.wakeResponse == phrase,
                                    modifier = Modifier.weight(1f)
                                ) { viewModel.setWakeResponse(phrase) }
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        SecondaryButton("Probar la respuesta hablada", Modifier.fillMaxWidth()) {
                            viewModel.testWakeResponse()
                        }

                        Spacer(Modifier.height(Spacing.md))
                        Text(
                            "Prueba de micrófono",
                            style = MaterialTheme.typography.labelLarge,
                            color = JarvisPalette.TextPrimary
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        SecondaryButton(
                            if (assistant.micTestActive) "Midiendo 5 segundos…" else "Medir el micrófono 5 segundos",
                            Modifier.fillMaxWidth()
                        ) { viewModel.testMicrophone() }
                        assistant.micTestResult?.let { verdict ->
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                verdict,
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisPalette.TextSecondary
                            )
                        }

                        Spacer(Modifier.height(Spacing.md))
                        Text(
                            "Motor de palabra clave",
                            style = MaterialTheme.typography.labelLarge,
                            color = JarvisPalette.TextPrimary
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "Motor local Vosk: detecta «Jarvis» en el propio dispositivo, sin clave, sin cuenta y sin enviar audio a ningún servidor. La primera activación descarga un modelo de voz pequeño en español (~40 MB); después funciona siempre sin conexión.",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisPalette.TextTertiary
                        )

                        Spacer(Modifier.height(Spacing.md))
                        NavigationRow("Ajustes de batería de Android") {
                            viewModel.openBatterySettings()
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "Ninguna app puede prometer escucha infinita: si el sistema cierra el servicio por batería, el estado del motor dejará de decir «escuchando».",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisPalette.TextTertiary
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("System diagnostics")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (diagnostics?.allOk == true) JarvisPalette.Cyan
                                        else JarvisPalette.Warning
                                    )
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(
                                "DCM JARVIS · SYSTEM DIAGNOSTICS",
                                style = MaterialTheme.typography.labelMedium,
                                color = JarvisPalette.Cyan,
                                letterSpacing = 1.6.sp
                            )
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "Estado leído del teléfono ahora mismo, no una simulación.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisPalette.TextSecondary
                        )

                        val report = diagnostics
                        if (report == null) {
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                "Sin lectura todavía: pulsa «Actualizar diagnóstico».",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisPalette.TextTertiary
                            )
                        } else {
                            Spacer(Modifier.height(Spacing.sm))
                            InfoRow("Fase", report.phase)
                            report.rows.forEach { DiagnosticLine(it) }
                            if (report.timings.isNotEmpty()) {
                                Spacer(Modifier.height(Spacing.sm))
                                Text(
                                    "LATENCIA",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisPalette.TextTertiary,
                                    letterSpacing = 1.4.sp
                                )
                                Spacer(Modifier.height(Spacing.xs))
                                report.timings.forEach { DiagnosticLine(it) }
                            }
                            if (report.errors.isNotEmpty()) {
                                Spacer(Modifier.height(Spacing.sm))
                                Text(
                                    "ÚLTIMOS EVENTOS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisPalette.TextTertiary,
                                    letterSpacing = 1.4.sp
                                )
                                Spacer(Modifier.height(Spacing.xs))
                                report.errors.takeLast(4).asReversed().forEach { line ->
                                    Text(
                                        "· $line",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = JarvisPalette.Warning
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(Spacing.sm))
                        SecondaryButton("Actualizar diagnóstico", Modifier.fillMaxWidth()) {
                            viewModel.refreshDiagnostics()
                        }
                        Spacer(Modifier.height(Spacing.xs))
                        SecondaryButton(
                            if (selfTestRunning) "Probando micrófono y voz…"
                            else "Prueba automática de voz",
                            Modifier.fillMaxWidth()
                        ) { viewModel.runSelfTest() }
                        selfTestReport?.let { text ->
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                text,
                                style = MaterialTheme.typography.labelSmall,
                                color = JarvisPalette.TextSecondary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("Permisos y privacidad")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        NavigationRow("Administrar permisos", onOpenPermissions)
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "Al borrar los datos se eliminan conversaciones, mensajes y claves guardadas en este dispositivo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = JarvisPalette.TextSecondary
                        )
                        Spacer(Modifier.height(Spacing.xs))
                        SecondaryButton("Borrar todos los datos", Modifier.fillMaxWidth()) {
                            showDeleteDialog = true
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("Acerca de")
                GlassPanel(Modifier.fillMaxWidth()) {
                    Column {
                        InfoRow("Aplicación", "DCM JARVIS")
                        InfoRow("Desarrollador", "DCM")
                        InfoRow("Compañía", "DCM SOFTWARE")
                        InfoRow("Paquete", "com.dcm.jarvis")
                        InfoRow("Versión", "1.0.0")
                        InfoRow("Android mínimo", "8.0 (API 26)")
                        Spacer(Modifier.height(Spacing.xs))
                        Text(
                            "Con el modo local activo, todo lo que ejecuta JARVIS ocurre en el teléfono: abrir apps, " +
                                "música, volumen, linterna, batería, conexión, hora, fecha, cámara y ubicación. " +
                                "Solo la conversación libre con IA, el análisis de imágenes y la búsqueda en Internet " +
                                "necesitan red y un proveedor configurado.",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisPalette.TextTertiary
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = JarvisPalette.Surface,
            titleContentColor = JarvisPalette.TextPrimary,
            textContentColor = JarvisPalette.TextSecondary,
            title = { Text("¿Borrar todos los datos?") },
            text = { Text("Se borrarán el historial y las claves API guardadas. No se puede deshacer.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAllData()
                    viewModel.clearKey(AiProviderId.OPENAI_COMPATIBLE)
                    viewModel.clearKey(AiProviderId.GEMINI)
                    showDeleteDialog = false
                }) { Text("Borrar", color = JarvisPalette.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancelar", color = JarvisPalette.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun WakeStatusBanner(
    state: WakeEngineState,
    detail: String,
    enabled: Boolean,
    micLevel: Float,
    micTesting: Boolean,
    onRetry: () -> Unit
) {
    val statusLabel: String
    val statusColor: Color
    when {
        micTesting -> {
            statusLabel = "PRUEBA DE MICRÓFONO"
            statusColor = JarvisPalette.Accent
        }
        !enabled -> {
            statusLabel = "ESCUCHA DESACTIVADA"
            statusColor = JarvisPalette.TextTertiary
        }
        state == WakeEngineState.LISTENING -> {
            statusLabel = "ESCUCHANDO «JARVIS»"
            statusColor = JarvisPalette.Success
        }
        state == WakeEngineState.STARTING -> {
            statusLabel = "INICIANDO MOTOR"
            statusColor = JarvisPalette.Accent
        }
        state == WakeEngineState.DOWNLOADING -> {
            statusLabel = "PREPARANDO MODELO DE VOZ"
            statusColor = JarvisPalette.Accent
        }
        state == WakeEngineState.MODEL_MISSING -> {
            statusLabel = "FALTA EL MODELO DE VOZ"
            statusColor = JarvisPalette.Warning
        }
        state == WakeEngineState.MIC_ERROR -> {
            statusLabel = "MICRÓFONO NO DISPONIBLE"
            statusColor = JarvisPalette.Danger
        }
        else -> {
            statusLabel = "MOTOR EN PAUSA"
            statusColor = JarvisPalette.TextTertiary
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(Modifier.size(Spacing.sm))
            Text(
                statusLabel,
                style = MaterialTheme.typography.labelLarge,
                color = statusColor
            )
            Spacer(Modifier.weight(1f))
            Text(
                "VOSK · LOCAL",
                style = MaterialTheme.typography.labelSmall,
                color = JarvisPalette.TextTertiary
            )
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            detail,
            style = MaterialTheme.typography.bodyMedium,
            color = JarvisPalette.TextSecondary
        )
        if (state == WakeEngineState.MODEL_MISSING && enabled) {
            TextButton(onClick = onRetry, contentPadding = PaddingValues(0.dp)) {
                Text(
                    "Reintentar descarga",
                    style = MaterialTheme.typography.labelLarge,
                    color = JarvisPalette.Accent
                )
            }
        }
        if (micTesting) {
            Spacer(Modifier.height(Spacing.sm))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(Radii.panel))
                    .background(Color(0xFF101B2E))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(micLevel.coerceIn(0.02f, 1f))
                        .height(10.dp)
                        .clip(RoundedCornerShape(Radii.panel))
                        .background(JarvisPalette.Accent)
                )
            }
        }
    }
}

@Composable
private fun ProviderChip(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(Radii.panel))
            .background(if (selected) JarvisPalette.Accent.copy(alpha = 0.14f) else Color(0x0DFFFFFF))
            .border(
                1.dp,
                if (selected) JarvisPalette.Accent.copy(alpha = 0.7f) else JarvisPalette.Border,
                RoundedCornerShape(Radii.panel)
            )
            .clickable(onClick = onClick)
            .padding(vertical = Spacing.sm),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) JarvisPalette.Accent else JarvisPalette.TextSecondary
        )
    }
}

@Composable
private fun NavigationRow(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(Color(0x0DFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.md)
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = JarvisPalette.TextPrimary)
    }
}

@Composable
private fun JarvisField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    hint: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label, color = JarvisPalette.TextTertiary) },
        placeholder = hint?.let { { Text(it, color = JarvisPalette.TextTertiary) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(Radii.card),
        colors = fieldColors()
    )
}

@Composable
private fun DiagnosticLine(row: DiagnosticRow) {
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(vertical = Spacing.xxs)) {
        Box(
            Modifier
                .padding(top = 6.dp)
                .size(6.dp)
                .clip(CircleShape)
                .background(if (row.ok) JarvisPalette.Cyan else JarvisPalette.Warning)
        )
        Spacer(Modifier.width(Spacing.xs))
        Column(Modifier.weight(1f)) {
            Text(
                row.label,
                style = MaterialTheme.typography.bodyMedium,
                color = JarvisPalette.TextPrimary
            )
            Text(
                row.value,
                style = MaterialTheme.typography.labelSmall,
                color = if (row.ok) JarvisPalette.TextTertiary else JarvisPalette.Warning
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = Color(0x14FFFFFF),
    unfocusedContainerColor = Color(0x0AFFFFFF),
    focusedBorderColor = JarvisPalette.Accent.copy(alpha = 0.6f),
    unfocusedBorderColor = JarvisPalette.Border,
    focusedTextColor = JarvisPalette.TextPrimary,
    unfocusedTextColor = JarvisPalette.TextPrimary,
    cursorColor = JarvisPalette.Accent
)
