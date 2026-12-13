package com.dcm.jarvis.ui.theme

import android.provider.Settings
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Paleta DCM: azul espacial profundo con oro holográfico. */
object JarvisPalette {
    val Background = Color(0xFF050A16)
    val BackgroundDeep = Color(0xFF02060F)
    val Surface = Color(0xFF0B1730)
    val SurfaceGlass = Color(0xCC0A1428)
    val SurfaceRaised = Color(0xFF101F3A)
    val Border = Color(0x33A9C4E8)
    val BorderStrong = Color(0x66F2C14E)
    val TextPrimary = Color(0xFFE7EFFC)
    val TextSecondary = Color(0xFF9DB0C9)
    val TextTertiary = Color(0xFF6B7F99)
    val Accent = Color(0xFFF2C14E)
    val AccentDeep = Color(0xFFB9903A)
    val Cyan = Color(0xFF5FC8E8)
    val Blue = Color(0xFF7FB2E5)
    val Success = Color(0xFF4ADE80)
    val Warning = Color(0xFFFFB86B)
    val Danger = Color(0xFFFF7B72)
}

/** Escala de espaciado 4/8; todo el layout usa estos valores. */
object Spacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
}

object Radii {
    val card = 16.dp
    val panel = 28.dp
}

private val JarvisTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 64.sp,
        lineHeight = 68.sp,
        letterSpacing = (-2).sp,
        fontFeatureSettings = "tnum"
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 44.sp,
        lineHeight = 50.sp,
        letterSpacing = (-1.2).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.4.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 1.6.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 1.2.sp
    )
)

private val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(Radii.card),
    large = RoundedCornerShape(Radii.panel),
    extraLarge = RoundedCornerShape(36.dp)
)

private val JarvisColorScheme = darkColorScheme(
    primary = JarvisPalette.Accent,
    onPrimary = JarvisPalette.BackgroundDeep,
    secondary = JarvisPalette.Cyan,
    onSecondary = JarvisPalette.BackgroundDeep,
    background = JarvisPalette.Background,
    onBackground = JarvisPalette.TextPrimary,
    surface = JarvisPalette.Surface,
    onSurface = JarvisPalette.TextPrimary,
    surfaceVariant = JarvisPalette.SurfaceRaised,
    onSurfaceVariant = JarvisPalette.TextSecondary,
    outline = JarvisPalette.Border,
    error = JarvisPalette.Danger,
    onError = JarvisPalette.BackgroundDeep
)

@Composable
fun JarvisTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JarvisColorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}

/** Respeta la configuración de movimiento reducido del sistema. */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
