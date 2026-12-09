package com.zalmoxis.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Zalmoxis dark palette follows KILN's charcoal-and-lime visual language:
 * charcoal structure, restrained lime actions/focus, and high-contrast warm text.
 */
internal val ZalmoxisDarkColors = darkColorScheme(
    primary = Color(0xFFC2FA59),
    onPrimary = Color(0xFF0B0E0D),
    primaryContainer = Color(0xFF303A23),
    onPrimaryContainer = Color(0xFFE7F3C7),
    secondary = Color(0xFFA7B58C),
    onSecondary = Color(0xFF1B2410),
    secondaryContainer = Color(0xFF293123),
    onSecondaryContainer = Color(0xFFDCE7CA),
    tertiary = Color(0xFFC4EF66),
    onTertiary = Color(0xFF1B2410),
    background = Color(0xFF0B0E0D),
    onBackground = Color(0xFFF1F2EF),
    surface = Color(0xFF191E1C),
    onSurface = Color(0xFFF1F2EF),
    surfaceVariant = Color(0xFF242B27),
    onSurfaceVariant = Color(0xFFA8B4AE),
    inverseSurface = Color(0xFFF1F2EF),
    inverseOnSurface = Color(0xFF101110),
    inversePrimary = Color(0xFF536D2D),
    error = Color(0xFFFFB4A9),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD4),
    outline = Color(0xFF717972),
    outlineVariant = Color(0xFF34403A),
    scrim = Color(0x99000000),
)

private val ZalmoxisLightColors = lightColorScheme(
    primary = Color(0xFF456515),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0EDC9),
    onPrimaryContainer = Color(0xFF26380B),
    secondary = Color(0xFF526344),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE2E9D9),
    onSecondaryContainer = Color(0xFF20291A),
    tertiary = Color(0xFF5C641F),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F9F4),
    onBackground = Color(0xFF191D17),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF191D17),
    surfaceVariant = Color(0xFFEBEFE6),
    onSurfaceVariant = Color(0xFF454B40),
    inverseSurface = Color(0xFF2E332B),
    inverseOnSurface = Color(0xFFF0F2EB),
    inversePrimary = Color(0xFFC2FA59),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF74796F),
    outlineVariant = Color(0xFFD0D6CA),
    scrim = Color(0x99000000),
)

private val ZalmoxisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
internal fun ZalmoxisTheme(
    themeMode: ZalmoxisThemeMode = ZalmoxisThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val useDarkColors = when (themeMode) {
        ZalmoxisThemeMode.SYSTEM -> isSystemInDarkTheme()
        ZalmoxisThemeMode.LIGHT -> false
        ZalmoxisThemeMode.DARK -> true
    }
    MaterialTheme(
        colorScheme = if (useDarkColors) ZalmoxisDarkColors else ZalmoxisLightColors,
        shapes = ZalmoxisShapes,
        content = content,
    )
}
