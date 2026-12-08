package io.github.sparkcyf.voicesipagent.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** App theme: fixed blue scheme around seed #4D78AC (RGB 77, 120, 172), never wallpaper colours. */
@Composable
internal fun GatewayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

// Material 3 roles at their tonal-spot tones (tone = CIELAB L*): primary hue 271 with the seed itself as
// the light primary, secondary 16 chroma, tertiary teal at hue 211, blue-grey neutrals. Errors keep M3 defaults.
private val LightColors = lightColorScheme(
    primary = Color(0xFF4D78AC),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD4E3FF),
    onPrimaryContainer = Color(0xFF001D35),
    inversePrimary = Color(0xFFA4C9FF),
    secondary = Color(0xFF4F5F78),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD4E3FF),
    onSecondaryContainer = Color(0xFF081C31),
    tertiary = Color(0xFF0F6872),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFA4EFF9),
    onTertiaryContainer = Color(0xFF001F23),
    background = Color(0xFFF7F9FF),
    onBackground = Color(0xFF181C22),
    surface = Color(0xFFF7F9FF),
    onSurface = Color(0xFF181C22),
    surfaceVariant = Color(0xFFDAE3F3),
    onSurfaceVariant = Color(0xFF3F4754),
    surfaceTint = Color(0xFF4D78AC),
    inverseSurface = Color(0xFF2D3138),
    inverseOnSurface = Color(0xFFECF1FA),
    outline = Color(0xFF6F7786),
    outlineVariant = Color(0xFFBEC7D7),
    surfaceBright = Color(0xFFF7F9FF),
    surfaceDim = Color(0xFFD5DAE3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFEFF4FD),
    surfaceContainer = Color(0xFFE9EEF7),
    surfaceContainerHigh = Color(0xFFE4E8F2),
    surfaceContainerHighest = Color(0xFFDEE3EC),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFA4C9FF),
    onPrimary = Color(0xFF003257),
    primaryContainer = Color(0xFF03497B),
    onPrimaryContainer = Color(0xFFD4E3FF),
    inversePrimary = Color(0xFF0E61A0),
    secondary = Color(0xFFB7C7E4),
    onSecondary = Color(0xFF203148),
    secondaryContainer = Color(0xFF37485F),
    onSecondaryContainer = Color(0xFFD4E3FF),
    tertiary = Color(0xFF88D2DD),
    onTertiary = Color(0xFF01363C),
    tertiaryContainer = Color(0xFF014F57),
    onTertiaryContainer = Color(0xFFA4EFF9),
    background = Color(0xFF0F141A),
    onBackground = Color(0xFFDEE3EC),
    surface = Color(0xFF0F141A),
    onSurface = Color(0xFFDEE3EC),
    surfaceVariant = Color(0xFF3F4754),
    onSurfaceVariant = Color(0xFFBEC7D7),
    surfaceTint = Color(0xFFA4C9FF),
    inverseSurface = Color(0xFFDEE3EC),
    inverseOnSurface = Color(0xFF2D3138),
    outline = Color(0xFF8991A0),
    outlineVariant = Color(0xFF3F4754),
    surfaceBright = Color(0xFF353940),
    surfaceDim = Color(0xFF0F141A),
    surfaceContainerLowest = Color(0xFF090E16),
    surfaceContainerLow = Color(0xFF181C22),
    surfaceContainer = Color(0xFF1C2026),
    surfaceContainerHigh = Color(0xFF262A31),
    surfaceContainerHighest = Color(0xFF31353C),
)
