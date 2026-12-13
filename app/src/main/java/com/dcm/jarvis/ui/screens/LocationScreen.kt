package com.dcm.jarvis.ui.screens

import android.Manifest
import android.content.pm.PackageManager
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dcm.jarvis.ui.JarvisViewModel
import com.dcm.jarvis.ui.components.GlassIconButton
import com.dcm.jarvis.ui.components.GlassPanel
import com.dcm.jarvis.ui.components.ScreenHeader
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing

@Composable
fun LocationScreen(vm: JarvisViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val fix by vm.location.collectAsState()
    val locating by vm.locating.collectAsState()
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { resultMap ->
        granted = resultMap.values.any { it }
        if (granted) vm.refreshLocation()
    }

    LaunchedEffect(granted) {
        if (granted && fix == null) vm.refreshLocation()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(JarvisPalette.BackgroundDeep, JarvisPalette.Background)))
    ) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(title = "Lugar", eyebrow = "GPS · Fused Location", onBack = onBack) {
                if (granted) {
                    GlassIconButton(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = "Actualizar ubicación",
                        onClick = { vm.refreshLocation() }
                    )
                }
            }

            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.md)
                    .navigationBarsPadding()
            ) {
                if (!granted) {
                    PermissionCard(
                        onRequest = {
                            launcher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    )
                } else {
                    GlassPanel(Modifier.fillMaxWidth(), padding = PaddingValues(Spacing.lg)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(
                                            if (locating) JarvisPalette.Blue else JarvisPalette.Accent,
                                            CircleShape
                                        )
                                )
                                Spacer(Modifier.width(Spacing.xs))
                                Text(
                                    if (locating) "OBTENIENDO POSICIÓN" else "POSICIÓN ACTUAL",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = JarvisPalette.TextTertiary
                                )
                            }
                            Spacer(Modifier.height(Spacing.md))
                            Text(
                                text = fix?.coordinatesText ?: "--.----- , --.-----",
                                style = MaterialTheme.typography.displayMedium,
                                color = JarvisPalette.TextPrimary,
                                fontWeight = FontWeight.Light,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(Spacing.sm))
                            Text(
                                text = fix?.address ?: when {
                                    locating -> "Consultando el GPS…"
                                    fix == null -> "Sin posición todavía."
                                    else -> "Dirección no disponible (sin conexión o sin geocodificador)."
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = JarvisPalette.TextSecondary,
                                textAlign = TextAlign.Center
                            )
                            if (fix != null) {
                                Spacer(Modifier.height(Spacing.sm))
                                Text(
                                    "Precisión aproximada: ±${fix!!.accuracyMeters.toInt()} m",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisPalette.TextTertiary
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(Spacing.md))
                    ActionRow("Preguntar a JARVIS por este lugar") { vm.askAboutLocation(); onBack() }
                    Spacer(Modifier.height(Spacing.xs))
                    ActionRow("Abrir en el mapa") {
                        val url = fix?.mapsUrl
                        if (url != null) vm.openUrl(url)
                        else vm.refreshLocation()
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    ActionRow("Actualizar posición") { vm.refreshLocation() }
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        "La ubicación se obtiene solo cuando abres esta pantalla o pides «dónde estoy». " +
                            "No se envía al proveedor de IA salvo que tú lo pidas en una conversación.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = JarvisPalette.TextTertiary
                    )
                }
                Spacer(Modifier.height(Spacing.lg))
            }
        }
    }
}

@Composable
private fun ActionRow(label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radii.card))
            .background(Color(0x0DFFFFFF))
            .border(1.dp, JarvisPalette.Border, RoundedCornerShape(Radii.card))
            .clickable(onClick = onClick)
            .padding(horizontal = Spacing.md, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(JarvisPalette.Accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.material3.Icon(
                Icons.Outlined.MyLocation,
                contentDescription = null,
                tint = JarvisPalette.Accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = JarvisPalette.TextPrimary)
    }
}

@Composable
private fun PermissionCard(onRequest: () -> Unit) {
    GlassPanel(Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.material3.Icon(
                Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = JarvisPalette.Accent,
                modifier = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "Permiso de ubicación",
                style = MaterialTheme.typography.headlineMedium,
                color = JarvisPalette.TextPrimary
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                "Para mostrarte coordenadas y la dirección aproximada necesito acceso al GPS.",
                style = MaterialTheme.typography.bodyMedium,
                color = JarvisPalette.TextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(Spacing.md))
            Box(
                Modifier
                    .clip(RoundedCornerShape(Radii.panel))
                    .background(JarvisPalette.Accent)
                    .clickable(onClick = onRequest)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            ) {
                Text("Permitir ubicación", style = MaterialTheme.typography.labelLarge, color = JarvisPalette.BackgroundDeep)
            }
        }
    }
}
