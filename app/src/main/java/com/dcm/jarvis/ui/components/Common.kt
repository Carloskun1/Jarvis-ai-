package com.dcm.jarvis.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dcm.jarvis.ui.theme.JarvisPalette
import com.dcm.jarvis.ui.theme.Radii
import com.dcm.jarvis.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Marca DCM JARVIS con anillo holográfico dibujado. */
@Composable
fun BrandMark(modifier: Modifier = Modifier, showTagline: Boolean = false) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        Canvas(Modifier.size(38.dp)) {
            val r = size.minDimension / 2f
            drawCircle(JarvisPalette.Accent.copy(alpha = 0.16f), radius = r)
            drawCircle(JarvisPalette.Accent.copy(alpha = 0.55f), radius = r * 0.86f, style = Stroke(1.2.dp.toPx()))
            drawCircle(JarvisPalette.Blue.copy(alpha = 0.35f), radius = r * 0.62f, style = Stroke(1.dp.toPx()))
            rotate(-40f) {
                drawArc(
                    color = JarvisPalette.Accent,
                    startAngle = 0f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(center.x - r * 0.86f, center.y - r * 0.86f),
                    size = Size(r * 1.72f, r * 1.72f),
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            drawCircle(JarvisPalette.Accent, radius = 2.6.dp.toPx())
        }
        Column {
            Text(
                text = "DCM",
                style = MaterialTheme.typography.labelMedium,
                color = JarvisPalette.Accent,
                letterSpacing = 4.sp
            )
            Text(
                text = "JARVIS",
                style = MaterialTheme.typography.titleMedium,
                color = JarvisPalette.TextPrimary,
                letterSpacing = 5.sp,
                maxLines = 1
            )
            if (showTagline) {
                Text(
                    text = "DCM SOFTWARE",
                    style = MaterialTheme.typography.labelSmall,
                    color = JarvisPalette.TextTertiary,
                    letterSpacing = 2.sp
                )
            }
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = JarvisPalette.TextTertiary,
        modifier = modifier.padding(bottom = Spacing.xs)
    )
}

@Composable
fun SettingRow(
    title: String,
    description: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = JarvisPalette.TextPrimary)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = JarvisPalette.TextSecondary
                )
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = JarvisPalette.BackgroundDeep,
                checkedTrackColor = JarvisPalette.Accent,
                uncheckedThumbColor = JarvisPalette.TextSecondary,
                uncheckedTrackColor = Color(0xFF16233B),
                uncheckedBorderColor = JarvisPalette.Border
            )
        )
    }
}

@Composable
fun InfoRow(label: String, value: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.xxs),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = JarvisPalette.TextSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = JarvisPalette.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Miniatura local de una imagen capturada, sin dependencias externas. */
@Composable
fun LocalImage(uriText: String, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, uriText) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openInputStream(android.net.Uri.parse(uriText))?.use { stream ->
                    val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeStream(stream, null, options)?.asImageBitmap()
                }
            }.getOrNull()
        }
    }
    val image = bitmap
    if (image != null) {
        androidx.compose.foundation.Image(
            bitmap = image,
            contentDescription = "Imagen analizada por JARVIS",
            modifier = modifier.clip(RoundedCornerShape(Radii.card)),
            contentScale = ContentScale.Crop
        )
    } else {
        Spacer(
            modifier
                .height(120.dp)
                .background(JarvisPalette.Surface, RoundedCornerShape(Radii.card))
        )
    }
}

/** Indicador de escritura del asistente. */
@Composable
fun TypingDots(modifier: Modifier = Modifier) {
    val reducedMotion = com.dcm.jarvis.ui.theme.rememberReducedMotion()
    val time = androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    androidx.compose.runtime.LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        val start = System.currentTimeMillis()
        while (true) {
            time.floatValue = (System.currentTimeMillis() - start) / 1000f
            kotlinx.coroutines.delay(80)
        }
    }
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            val alpha = if (reducedMotion) 0.75f else 0.3f + 0.7f * ((kotlin.math.sin(time.floatValue * 2.4f - i * 0.7f) + 1f) / 2f)
            Spacer(
                Modifier
                    .size(7.dp)
                    .background(JarvisPalette.Accent.copy(alpha = alpha), CircleShape)
                    .border(1.dp, JarvisPalette.Accent.copy(alpha = 0.35f), CircleShape)
            )
        }
    }
}
