package com.deskflop.app.presentation.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * Deskflop's hand-crafted dark color scheme.
 *
 * Uses deep navy/charcoal backgrounds with cyan primary and green secondary
 * accents for a premium "command center" aesthetic.
 */
private val DeskflopDarkColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    primaryContainer = PrimaryContainer,
    onPrimaryContainer = OnPrimaryContainer,
    secondary = Secondary,
    onSecondary = OnSecondary,
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = OnSecondaryContainer,
    tertiary = Tertiary,
    onTertiary = OnTertiary,
    tertiaryContainer = TertiaryContainer,
    onTertiaryContainer = OnTertiaryContainer,
    error = Error,
    onError = OnError,
    errorContainer = ErrorContainer,
    onErrorContainer = OnErrorContainer,
    background = Background,
    onBackground = OnBackground,
    surface = Surface,
    onSurface = OnSurface,
    surfaceVariant = SurfaceVariant,
    onSurfaceVariant = OnSurfaceVariant,
    outline = Outline,
    inverseSurface = InverseSurface,
    inverseOnSurface = InverseOnSurface,
    inversePrimary = InversePrimary,
    scrim = Scrim,
)

/**
 * Deskflop application theme.
 *
 * On Android 12+ (API 31), dynamic color is used to match the device wallpaper.
 * On older devices, the hand-crafted [DeskflopDarkColorScheme] is always applied.
 * The app is dark-first — light theme is intentionally not provided.
 *
 * @param dynamicColor Whether to use dynamic color on supported devices.
 * @param content The composable content tree.
 */
@Composable
fun DeskflopTheme(
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            dynamicDarkColorScheme(LocalContext.current)
        }
        else -> DeskflopDarkColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DeskflopTypography,
        content = content,
    )
}
