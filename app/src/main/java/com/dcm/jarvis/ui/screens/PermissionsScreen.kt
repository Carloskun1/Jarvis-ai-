package com.dcm.jarvis.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.GlassPanel
import com.dcm.jarvis.ui.components.ScreenHeader
import com.dcm.jarvis.ui.components.SectionLabel
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing

private data class PermissionItem(
    val permission: String,
    val title: String,
    val why: String
)

@Composable
fun PermissionsScreen(viewModel: JarvisViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var deniedPermanently by remember { mutableStateOf(false) }

    val items = buildList {
        add(PermissionItem(Manifest.permission.RECORD_AUDIO, "Micrófono", "Hablar con JARVIS y escuchar comandos."))
        add(PermissionItem(Manifest.permission.CAMERA, "Cámara", "Capturar fotos para que el modelo de visión las describa."))
        add(
            PermissionItem(
                Manifest.permission.ACCESS_FINE_LOCATION,
                "Ubicación",
                "Mostrar coordenadas, dirección aproximada y responder «dónde estoy»."
            )
        )
        add(PermissionItem(Manifest.permission.READ_CONTACTS, "Contactos", "Buscar a quién llamar o enviar un mensaje por nombre."))
        add(PermissionItem(Manifest.permission.CALL_PHONE, "Llamadas", "Marcar directamente; si falta, JARVIS abre el marcador."))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(PermissionItem(Manifest.permission.POST_NOTIFICATIONS, "Notificaciones", "Mostrar la notificación del servicio de escucha continua."))
        }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        refresh++
        deniedPermanently = result.values.any { !it }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(JarvisPalette.BackgroundDeep, JarvisPalette.Background)))
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Permisos", eyebrow = "Control del usuario", onBack = onBack)
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = Spacing.md)
            ) {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Text(
                        "JARVIS pide cada permiso solo cuando una función lo necesita. Puedes revocarlos en cualquier momento " +
                            "desde los ajustes de Android; la app seguirá funcionando con menos capacidades.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisPalette.TextSecondary
                    )
                }
                Spacer(Modifier.height(Spacing.lg))
                SectionLabel("Permisos de la aplicación")

                val missing = items.filter {
                    ContextCompat.checkSelfPermission(context, it.permission) != android.content.pm.PackageManager.PERMISSION_GRANTED
                }

                items.forEach { item ->
                    // refresh se usa como dependencia para reevaluar tras responder al diálogo.
                    val granted = remember(refresh) {
                        ContextCompat.checkSelfPermission(context, item.permission) ==
                            android.content.pm.PackageManager.PERMISSION_GRANTED
                    }
                    PermissionRow(item, granted, onRequest = { launcher.launch(arrayOf(item.permission)) })
                    Spacer(Modifier.height(Spacing.xs))
                }

                Spacer(Modifier.height(Spacing.sm))
                if (missing.isNotEmpty()) {
                    SecondaryButton("Solicitar los ${missing.size} pendientes", Modifier.fillMaxWidth()) {
                        launcher.launch(missing.map { it.permission }.toTypedArray())
                    }
                    Spacer(Modifier.height(Spacing.xs))
                }
                if (deniedPermanently) {
                    Text(
                        "Si Android ya no muestra el diálogo, activa el permiso desde los ajustes del sistema.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisPalette.Warning
                    )
                    Spacer(Modifier.height(Spacing.xs))
                }
                SecondaryButton("Abrir ajustes de la app", Modifier.fillMaxWidth()) {
                    viewModel.openAppSettings()
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    "El servicio de escucha continua usa el micrófono en primer plano con una notificación visible, " +
                        "tal como exige Android. Sin micrófono, el servicio no arranca y JARVIS no afirma estar escuchando.",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisPalette.TextTertiary
                )
                Spacer(Modifier.height(Spacing.xl))
            }
        }
    }
}

@Composable
private fun PermissionRow(item: PermissionItem, granted: Boolean, onRequest: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(Color(0x0DFFFFFF))
            .border(1.dp, JarvisPalette.Border, RoundedCornerShape(Radii.card))
            .padding(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(8.dp)
                .background(if (granted) JarvisPalette.Success else JarvisPalette.Warning, CircleShape)
        )
        Spacer(Modifier.width(Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyLarge, color = JarvisPalette.TextPrimary)
            Text(item.why, style = MaterialTheme.typography.bodyMedium, color = JarvisPalette.TextSecondary)
        }
        Spacer(Modifier.width(Spacing.xs))
        Box(
            Modifier
                .clip(RoundedCornerShape(Radii.panel))
                .border(
                    1.dp,
                    if (granted) JarvisPalette.Border else JarvisPalette.Accent.copy(alpha = 0.6f),
                    RoundedCornerShape(Radii.panel)
                )
                .padding(horizontal = Spacing.sm, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (granted) "Concedido" else "Solicitar",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) JarvisPalette.TextTertiary else JarvisPalette.Accent,
                modifier = Modifier.clip(RoundedCornerShape(Radii.panel))
                    .clickableIf(enabled = !granted, onClick = onRequest)
            )
        }
    }
}

private fun Modifier.clickableIf(enabled: Boolean, onClick: () -> Unit): Modifier =
    if (enabled) this.clickable(onClick = onClick) else this
