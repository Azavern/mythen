package com.mythen.android.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Exact DESIGN.md section 3 color tokens.
val LightBackground = Color(0xFFF7F9FC)
val LightSurface = Color(0xFFFFFFFF)
val LightForeground = Color(0xFF172333)
val LightAccent = Color(0xFF005A69)
val LightWarning = Color(0xFF884000)
val LightDanger = Color(0xFFAE1638)

val DarkBackground = Color(0xFF10151D)
val DarkSurface = Color(0xFF192332)
val DarkForeground = Color(0xFFF1F5FA)
val DarkAccent = Color(0xFF83E4EC)
val DarkWarning = Color(0xFFFFCA82)
val DarkDanger = Color(0xFFFFB3C1)

@Immutable
data class MythenSemanticColors(
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val border: Color,
    val subtleText: Color,
)

private val LightSemanticColors = MythenSemanticColors(
    warning = LightWarning,
    onWarning = LightSurface,
    warningContainer = Color(0xFFFFF3E6),
    danger = LightDanger,
    onDanger = LightSurface,
    dangerContainer = Color(0xFFFCE8EC),
    accentContainer = Color(0xFFE3F2F5),
    onAccentContainer = LightForeground,
    border = Color(0xFF5F6E82),
    subtleText = Color(0xFF3E4C5E),
)

private val DarkSemanticColors = MythenSemanticColors(
    warning = DarkWarning,
    onWarning = DarkBackground,
    warningContainer = Color(0xFF332614),
    danger = DarkDanger,
    onDanger = DarkBackground,
    dangerContainer = Color(0xFF381A22),
    accentContainer = Color(0xFF18343B),
    onAccentContainer = DarkForeground,
    border = Color(0xFF7D90A8),
    subtleText = Color(0xFFC5D0DE),
)

val LocalMythenSemanticColors = staticCompositionLocalOf { LightSemanticColors }

private val MythenLightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = LightSurface,
    primaryContainer = Color(0xFFE3F2F5),
    onPrimaryContainer = LightForeground,
    secondary = LightAccent,
    onSecondary = LightSurface,
    secondaryContainer = Color(0xFFEBF2F7),
    onSecondaryContainer = LightForeground,
    background = LightBackground,
    onBackground = LightForeground,
    surface = LightSurface,
    onSurface = LightForeground,
    surfaceVariant = Color(0xFFEAF0F6),
    onSurfaceVariant = Color(0xFF3E4C5E),
    outline = Color(0xFF5F6E82),
    outlineVariant = Color(0xFFC7D2DF),
    error = LightDanger,
    onError = LightSurface,
    errorContainer = Color(0xFFFCE8EC),
    onErrorContainer = LightDanger,
)

private val MythenDarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkBackground,
    primaryContainer = Color(0xFF18343B),
    onPrimaryContainer = DarkForeground,
    secondary = DarkAccent,
    onSecondary = DarkBackground,
    secondaryContainer = Color(0xFF212E40),
    onSecondaryContainer = DarkForeground,
    background = DarkBackground,
    onBackground = DarkForeground,
    surface = DarkSurface,
    onSurface = DarkForeground,
    surfaceVariant = Color(0xFF223043),
    onSurfaceVariant = Color(0xFFC5D0DE),
    outline = Color(0xFF7D90A8),
    outlineVariant = Color(0xFF35465D),
    error = DarkDanger,
    onError = DarkBackground,
    errorContainer = Color(0xFF381A22),
    onErrorContainer = DarkDanger,
)

private val MythenShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(12.dp),
)

private val MythenTypography = Typography(
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
)

val MythenMonospaceStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
)

object MythenSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val minTouch = 48.dp
    val cardRadius = 12.dp
}

@Composable
fun MythenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) MythenDarkColorScheme else MythenLightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalMythenSemanticColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = MythenShapes,
            typography = MythenTypography,
            content = content,
        )
    }
}

object MythenThemeDefaults {
    val semanticColors: MythenSemanticColors
        @Composable get() = LocalMythenSemanticColors.current
}
