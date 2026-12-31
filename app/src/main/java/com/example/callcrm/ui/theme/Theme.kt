package com.example.callcrm.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CallCrmLightColorScheme = lightColorScheme(
    primary = MaroonPrimary,
    onPrimary = Color.White,
    primaryContainer = MaroonContainerLight,
    onPrimaryContainer = OnMaroonContainerLight,
    secondary = GoldAccent,
    onSecondary = Color(0xFF281D00),
    secondaryContainer = GoldContainerLight,
    onSecondaryContainer = OnGoldContainerLight,
    tertiary = MaroonHeaderEnd,
    onTertiary = Color.White,
    background = IvoryBackground,
    onBackground = TextPrimaryLight,
    surface = PearlSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = SoftRoseSurface,
    onSurfaceVariant = TextSecondaryLight,
    outline = CardBorderLight,
    outlineVariant = CardBorderLight,
    error = StatusRed,
    onError = Color.White,
    errorContainer = StatusRedContainerLight,
    onErrorContainer = StatusRed
)

private val CallCrmDarkColorScheme = darkColorScheme(
    primary = MaroonPrimary,
    onPrimary = Color.White,
    primaryContainer = MaroonContainerDark,
    onPrimaryContainer = OnMaroonContainerDark,
    secondary = GoldAccent,
    onSecondary = Color(0xFF1F1600),
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = OnGoldContainerDark,
    tertiary = GoldBright,
    onTertiary = Color(0xFF241A00),
    background = ObsidianBackground,
    onBackground = TextPrimaryDark,
    surface = VelvetSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = VelvetSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = CardBorderDark,
    outlineVariant = Color(0x2EC59B27),
    error = StatusRedBright,
    onError = Color(0xFF450A0A),
    errorContainer = StatusRedContainerDark,
    onErrorContainer = Color(0xFFFCA5A5)
)

val CallCrmShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val LocalIsDarkTheme = compositionLocalOf { false }

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    val spec = tween<Color>(durationMillis = 280, easing = FastOutSlowInEasing)
    return target.copy(
        primary = animateColorAsState(target.primary, spec, label = "theme_primary").value,
        onPrimary = animateColorAsState(target.onPrimary, spec, label = "theme_onPrimary").value,
        primaryContainer = animateColorAsState(target.primaryContainer, spec, label = "theme_primaryContainer").value,
        onPrimaryContainer = animateColorAsState(target.onPrimaryContainer, spec, label = "theme_onPrimaryContainer").value,
        secondary = animateColorAsState(target.secondary, spec, label = "theme_secondary").value,
        onSecondary = animateColorAsState(target.onSecondary, spec, label = "theme_onSecondary").value,
        secondaryContainer = animateColorAsState(target.secondaryContainer, spec, label = "theme_secondaryContainer").value,
        onSecondaryContainer = animateColorAsState(target.onSecondaryContainer, spec, label = "theme_onSecondaryContainer").value,
        background = animateColorAsState(target.background, spec, label = "theme_background").value,
        onBackground = animateColorAsState(target.onBackground, spec, label = "theme_onBackground").value,
        surface = animateColorAsState(target.surface, spec, label = "theme_surface").value,
        onSurface = animateColorAsState(target.onSurface, spec, label = "theme_onSurface").value,
        surfaceVariant = animateColorAsState(target.surfaceVariant, spec, label = "theme_surfaceVariant").value,
        onSurfaceVariant = animateColorAsState(target.onSurfaceVariant, spec, label = "theme_onSurfaceVariant").value,
        outline = animateColorAsState(target.outline, spec, label = "theme_outline").value,
        outlineVariant = animateColorAsState(target.outlineVariant, spec, label = "theme_outlineVariant").value
    )
}

@Composable
fun CallCrmTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val targetScheme = if (darkTheme) CallCrmDarkColorScheme else CallCrmLightColorScheme
    val animatedScheme = animateColorScheme(targetScheme)

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = animatedScheme,
            typography = CallCrmTypography,
            shapes = CallCrmShapes,
            content = content
        )
    }
}

@Composable
fun RanLankaTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) = CallCrmTheme(themeMode = themeMode, content = content)
