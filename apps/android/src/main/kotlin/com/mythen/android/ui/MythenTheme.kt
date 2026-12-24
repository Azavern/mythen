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
    val surfaceSubtle: Color,
    val surfaceElevated: Color,
    val surfaceCode: Color,
    val success: Color,
    val onSuccess: Color,
    val successContainer: Color,
    val warning: Color,
    val onWarning: Color,
    val warningContainer: Color,
    val danger: Color,
    val onDanger: Color,
    val dangerContainer: Color,
    val accentContainer: Color,
    val onAccentContainer: Color,
    val neutralContainer: Color,
    val onNeutralContainer: Color,
    val border: Color,
    val borderSubtle: Color,
    val subtleText: Color,
)

private val LightSemanticColors = MythenSemanticColors(
    surfaceSubtle = Color(0xFFEEF2F7),
    surfaceElevated = LightSurface,
    surfaceCode = Color(0xFFEAF0F6),
    success = Color(0xFF0E6B42),
    onSuccess = LightSurface,
    successContainer = Color(0xFFE6F4ED),
    warning = LightWarning,
    onWarning = LightSurface,
    warningContainer = Color(0xFFFFF3E6),
    danger = LightDanger,
    onDanger = LightSurface,
    dangerContainer = Color(0xFFFCE8EC),
    accentContainer = Color(0xFFE2F2F5),
    onAccentContainer = Color(0xFF00434F),
    neutralContainer = Color(0xFFE8EEF5),
    onNeutralContainer = Color(0xFF2B3A4D),
    border = Color(0xFF8C9BAE),
    borderSubtle = Color(0xFFD7E0EA),
    subtleText = Color(0xFF4A596B),
)

private val DarkSemanticColors = MythenSemanticColors(
    surfaceSubtle = Color(0xFF151C27),
    surfaceElevated = Color(0xFF1F2B3D),
    surfaceCode = Color(0xFF0C1118),
    success = Color(0xFF7BE0A8),
    onSuccess = DarkBackground,
    successContainer = Color(0xFF142E22),
    warning = DarkWarning,
    onWarning = DarkBackground,
    warningContainer = Color(0xFF332614),
    danger = DarkDanger,
    onDanger = DarkBackground,
    dangerContainer = Color(0xFF381A22),
    accentContainer = Color(0xFF163239),
    onAccentContainer = Color(0xFFA8F0F6),
    neutralContainer = Color(0xFF233044),
    onNeutralContainer = Color(0xFFD0DAE6),
    border = Color(0xFF60748C),
    borderSubtle = Color(0xFF29374B),
    subtleText = Color(0xFFB5C2D2),
)

val LocalMythenSemanticColors = staticCompositionLocalOf { LightSemanticColors }

private val MythenLightColorScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = LightSurface,
    primaryContainer = Color(0xFFE2F2F5),
    onPrimaryContainer = Color(0xFF00434F),
    secondary = LightAccent,
    onSecondary = LightSurface,
    secondaryContainer = Color(0xFFE8EEF5),
    onSecondaryContainer = LightForeground,
    background = LightBackground,
    onBackground = LightForeground,
    surface = LightSurface,
    onSurface = LightForeground,
    surfaceVariant = Color(0xFFEAF0F6),
    onSurfaceVariant = Color(0xFF4A596B),
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = Color(0xFFF3F6FA),
    surfaceContainer = LightSurface,
    surfaceContainerHigh = Color(0xFFEEF2F7),
    surfaceContainerHighest = Color(0xFFE6ECF3),
    outline = Color(0xFF8C9BAE),
    outlineVariant = Color(0xFFD7E0EA),
    error = LightDanger,
    onError = LightSurface,
    errorContainer = Color(0xFFFCE8EC),
    onErrorContainer = LightDanger,
)

private val MythenDarkColorScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkBackground,
    primaryContainer = Color(0xFF163239),
    onPrimaryContainer = Color(0xFFA8F0F6),
    secondary = DarkAccent,
    onSecondary = DarkBackground,
    secondaryContainer = Color(0xFF233044),
    onSecondaryContainer = DarkForeground,
    background = DarkBackground,
    onBackground = DarkForeground,
    surface = DarkSurface,
    onSurface = DarkForeground,
    surfaceVariant = Color(0xFF223043),
    onSurfaceVariant = Color(0xFFB5C2D2),
    surfaceContainerLowest = Color(0xFF0C1118),
    surfaceContainerLow = Color(0xFF151C27),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = Color(0xFF1F2B3D),
    surfaceContainerHighest = Color(0xFF26354A),
    outline = Color(0xFF60748C),
    outlineVariant = Color(0xFF29374B),
    error = DarkDanger,
    onError = DarkBackground,
    errorContainer = Color(0xFF381A22),
    onErrorContainer = DarkDanger,
)

private val MythenShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(14.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

private val MythenTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.2).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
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
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
    ),
)

val MythenMonospaceStyle = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 19.sp,
)

object MythenSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val section = 20.dp
    val xl = 24.dp
    val minTouch = 48.dp
    val cardRadius = 14.dp
    val controlRadius = 10.dp
    val maxContentWidth = 600.dp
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
