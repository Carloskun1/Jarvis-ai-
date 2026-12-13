package com.dcm.jarvis.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.dcm.jarvis.domain.ai.ChatRole
import com.dcm.jarvis.domain.assistant.AssistantPhase
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.GlassIconButton
import com.dcm.jarvis.ui.components.GlassPanel
import com.dcm.jarvis.ui.components.ScreenHeader
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@Composable
fun CameraScreen(vm: JarvisViewModel, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by vm.settings.collectAsState()
    val busy by vm.imageBusy.collectAsState()
    val state by vm.state.collectAsState()
    var captured by remember { mutableStateOf(false) }

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torch by remember { mutableStateOf(false) }
    var captureError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(granted) {
        if (!granted) return@LaunchedEffect
        runCatching {
            val provider = awaitCameraProvider(context)
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            provider.unbindAll()
            camera = provider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                imageCapture
            )
        }.onFailure {
            captureError = "No se pudo iniciar la cámara: ${it.message ?: "error desconocido"}"
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { camera?.cameraControl?.enableTorch(false) }
            runCatching {
                val provider = ProcessCameraProvider.getInstance(context).get()
                provider.unbindAll()
            }
        }
    }

    Box(Modifier.fillMaxSize().background(JarvisPalette.BackgroundDeep)) {
        if (granted) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color(0x99000000),
                            0.22f to Color.Transparent,
                            0.7f to Color.Transparent,
                            1f to Color(0xE6050A16)
                        )
                    )
            )
        }

        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Ver", eyebrow = "Cámara JARVIS", onBack = onBack) {
                if (granted) {
                    GlassIconButton(
                        icon = if (torch) Icons.Outlined.FlashOn else Icons.Outlined.FlashOff,
                        contentDescription = if (torch) "Apagar flash" else "Encender flash",
                        onClick = {
                            torch = !torch
                            runCatching { camera?.cameraControl?.enableTorch(torch) }
                        },
                        tint = if (torch) JarvisPalette.Accent else JarvisPalette.TextPrimary
                    )
                }
            }

            if (!granted) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    GlassPanel(Modifier.fillMaxWidth()) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                "La cámara necesita tu permiso",
                                style = MaterialTheme.typography.headlineMedium,
                                color = JarvisPalette.TextPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(Spacing.xs))
                            Text(
                                "JARVIS usa la cámara solo cuando pulsas el botón de captura. " +
                                    "Las fotos se envían al proveedor de visión que configures y se guardan en la conversación.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = JarvisPalette.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(Spacing.md))
                            TextButton(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Permitir cámara", color = JarvisPalette.Accent)
                            }
                        }
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!settings.hasActiveKey) {
                        GlassPanel(
                            Modifier.fillMaxWidth(),
                            padding = androidx.compose.foundation.layout.PaddingValues(Spacing.sm)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Para analizar imágenes hace falta una clave API.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = JarvisPalette.Warning,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(Spacing.xs))
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(Radii.card))
                                        .clickable { onOpenSettings() }
                                        .padding(horizontal = Spacing.sm, vertical = Spacing.xs)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        androidx.compose.material3.Icon(
                                            Icons.Outlined.Settings,
                                            contentDescription = null,
                                            tint = JarvisPalette.Accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Ajustes", style = MaterialTheme.typography.labelLarge, color = JarvisPalette.Accent)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                    }

                    val latest = state.messages.lastOrNull { it.role == ChatRole.ASSISTANT }?.text
                    val analysisText = when {
                        captureError != null -> captureError
                        busy || (captured && state.phase == AssistantPhase.THINKING) -> "Analizando imagen…"
                        captured && latest != null -> latest
                        else -> "Encuadra y pulsa para que JARVIS describa lo que ve."
                    }
                    Text(
                        text = analysisText.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (captureError != null) JarvisPalette.Danger else JarvisPalette.TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = Spacing.md)
                    )

                    Spacer(Modifier.height(Spacing.md))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(78.dp)
                                .clip(CircleShape)
                                .border(2.dp, JarvisPalette.Accent.copy(alpha = 0.85f), CircleShape)
                                .clickable(enabled = !busy && settings.hasActiveKey) {
                                    captureError = null
                                    captured = true
                                    capture(
                                        context = context,
                                        imageCapture = imageCapture,
                                        onSaved = { uri -> vm.analyzeImage(uri) },
                                        onError = { message -> captureError = message }
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (busy || !settings.hasActiveKey) JarvisPalette.TextTertiary.copy(alpha = 0.4f)
                                        else JarvisPalette.Accent.copy(alpha = 0.85f)
                                    )
                            ) {
                                androidx.compose.material3.Icon(
                                    Icons.Outlined.PhotoCamera,
                                    contentDescription = "Capturar y analizar",
                                    tint = JarvisPalette.BackgroundDeep,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(26.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(Spacing.sm))
                }
            }
        }
    }
}

private fun capture(
    context: Context,
    imageCapture: ImageCapture,
    onSaved: (Uri) -> Unit,
    onError: (String) -> Unit
) {
    val file = File(context.cacheDir, "jarvis_capture_${System.currentTimeMillis()}.jpg")
    val options = ImageCapture.OutputFileOptions.Builder(file).build()
    imageCapture.takePicture(
        options,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                onSaved(Uri.fromFile(file))
            }

            override fun onError(exception: ImageCaptureException) {
                onError("No se pudo capturar la foto: ${exception.message ?: "error desconocido"}")
            }
        }
    )
}

private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(context)
            future.addListener(
                {
                    runCatching { future.get() }
                        .onSuccess { if (cont.isActive) cont.resume(it) }
                        .onFailure { if (cont.isActive) cont.resumeWithException(it) }
                },
                ContextCompat.getMainExecutor(context)
            )
        }
    }
