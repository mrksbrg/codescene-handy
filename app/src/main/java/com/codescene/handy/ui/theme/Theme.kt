package com.codescene.handy.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

// CodeScene brand (Figma palette)
object Cs {
    val Navy = Color(0xFF162C53)
    val NavyDeep = Color(0xFF102C56)
    val Bg = Color(0xFF0B1A33)
    val Card = Color(0xFF13264A)
    val CardBorder = Color(0xFF223A66)
    val Teal = Color(0xFF398598)
    val TealGrad = Color(0xFF3A8498)
    val Aqua = Color(0xFF5ED5D9)
    val TextPrimary = Color(0xFFF2F4F8)
    val TextSecondary = Color(0xFFB3BCCD)
    val TextMuted = Color(0xFF7D8AA6)

    // Semantic data-viz colors
    val Red = Color(0xFFF4263E)
    val Orange = Color(0xFFFF961B)
    val Yellow = Color(0xFFFFCD1D)
    val Green = Color(0xFF3DD68C)
    val Blue = Color(0xFF1B76FF)
    val Violet = Color(0xFF782CE4)
}

/** Continuous Code Health color: red (1) → orange (4) → yellow (6.5) → green (9+). */
fun healthColor(score: Double): Color {
    val s = score.coerceIn(1.0, 10.0).toFloat()
    return when {
        s < 4f -> lerp(Cs.Red, Cs.Orange, (s - 1f) / 3f)
        s < 6.5f -> lerp(Cs.Orange, Cs.Yellow, (s - 4f) / 2.5f)
        s < 9f -> lerp(Cs.Yellow, Cs.Green, (s - 6.5f) / 2.5f)
        else -> Cs.Green
    }
}

fun classificationLabel(id: String?): String = when (id) {
    "healthy-code" -> "Healthy"
    "problematic-code" -> "Problematic"
    "unhealthy-code" -> "Unhealthy"
    else -> "Unknown"
}

private val CsTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 56.sp, letterSpacing = 0.01.em),
    headlineMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 26.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Medium, fontSize = 20.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, letterSpacing = (-0.02).em),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelSmall = TextStyle(fontSize = 11.sp, letterSpacing = 0.18.em, fontWeight = FontWeight.Medium),
)

@Composable
fun CodeSceneTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Cs.Aqua,
            onPrimary = Cs.Navy,
            secondary = Cs.Teal,
            background = Cs.Bg,
            onBackground = Cs.TextPrimary,
            surface = Cs.Card,
            onSurface = Cs.TextPrimary,
            surfaceVariant = Cs.Card,
            onSurfaceVariant = Cs.TextSecondary,
            surfaceContainer = Cs.Navy,
            outline = Cs.CardBorder,
        ),
        typography = CsTypography,
        content = content,
    )
}
