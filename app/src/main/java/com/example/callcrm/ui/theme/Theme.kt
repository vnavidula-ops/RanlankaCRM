package com.example.callcrm.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
    tertiary = MaroonLight,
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
    primary = MaroonLight,
    onPrimary = Color.White,
    primaryContainer = MaroonContainerDark,
    onPrimaryContainer = OnMaroonContainerDark,
    secondary = GoldBright,
    onSecondary = Color(0xFF2A1F00),
    secondaryContainer = GoldContainerDark,
    onSecondaryContainer = OnGoldContainerDark,
    tertiary = GoldAccent,
    onTertiary = Color(0xFF2A1F00),
    background = ObsidianBackground,
    onBackground = TextPrimaryDark,
    surface = VelvetSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = VelvetSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    outline = CardBorderDark,
    outlineVariant = CardBorderDark,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = StatusRedContainerDark,
    onErrorContainer = Color(0xFFFCA5A5)
)

val CallCrmShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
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

    MaterialTheme(
        colorScheme = if (darkTheme) CallCrmDarkColorScheme else CallCrmLightColorScheme,
        typography = CallCrmTypography,
        shapes = CallCrmShapes,
        content = content
    )
}
