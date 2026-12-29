package com.antigravity.templedash.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val GoldPrimary = Color(0xFFFFCA28)
val TurquoiseAccent = Color(0xFF2CE5D8)
val CrimsonAccent = Color(0xFFE53935)
val JungleDark = Color(0xFF101F13)
val StoneSurface = Color(0xFF1C2920)
val EmeraldSafe = Color(0xFF2CE59B)

private val TempleColorScheme = darkColorScheme(
    primary = GoldPrimary,
    onPrimary = Color(0xFF2A1900),
    secondary = TurquoiseAccent,
    onSecondary = Color(0xFF002422),
    tertiary = EmeraldSafe,
    background = JungleDark,
    onBackground = Color(0xFFFFF8E7),
    surface = StoneSurface,
    onSurface = Color(0xFFFFF8E7),
    surfaceVariant = Color(0xFF263829),
    onSurfaceVariant = Color(0xFFC6D4C2),
    outline = Color(0xFF4F6B50),
    error = Color(0xFFFF6B6B)
)

private val TempleTypography = Typography(
    displaySmall = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 36.sp,
        letterSpacing = 1.5.sp
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        letterSpacing = 0.5.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 18.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        letterSpacing = 0.6.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp
    )
)

@Composable
fun TempleDashTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TempleColorScheme,
        typography = TempleTypography,
        content = content
    )
}
