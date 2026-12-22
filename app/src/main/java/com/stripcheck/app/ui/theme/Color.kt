package com.stripcheck.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val LightSecondary = Color(0x993C3C43)
private val DarkSecondary = Color(0x99EBEBF5)

val LightColors = lightColorScheme(
    primary = Color(0xFF0A7C6E), onPrimary = Color.White,
    primaryContainer = Color(0x1F0A7C6E), onPrimaryContainer = Color(0xFF0A7C6E),
    secondary = Color(0xFF007AFF), onSecondary = Color.White,
    tertiary = Color(0xFFFF9500), onTertiary = Color.Black,
    error = Color(0xFFFF3B30), onError = Color.White,
    background = Color(0xFFF2F2F7), onBackground = Color.Black,
    surface = Color.White, onSurface = Color.Black, onSurfaceVariant = LightSecondary,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE5E5EA),
    outline = LightSecondary, outlineVariant = Color(0xFFC6C6C8), scrim = Color.Black,
)

val DarkColors = darkColorScheme(
    primary = Color(0xFF30C2AE), onPrimary = Color.Black,
    primaryContainer = Color(0x3330C2AE), onPrimaryContainer = Color(0xFF30C2AE),
    secondary = Color(0xFF0A84FF), onSecondary = Color.White,
    tertiary = Color(0xFFFF9F0A), onTertiary = Color.Black,
    error = Color(0xFFFF453A), onError = Color.White,
    background = Color.Black, onBackground = Color.White,
    surface = Color(0xFF1C1C1E), onSurface = Color.White, onSurfaceVariant = DarkSecondary,
    surfaceContainerHigh = Color(0xFF2C2C2E), surfaceContainerHighest = Color(0xFF3A3A3C),
    outline = DarkSecondary, outlineVariant = Color(0xFF38383A), scrim = Color.Black,
)

/** Failed or spurious batch. */
val ColorScheme.failed get() = error

/** Possible match: the user has to compare with the strip. */
val ColorScheme.possible get() = tertiary

/** Not on any list. Blue and never green, so nobody reads it as "safe". */
val ColorScheme.notListed get() = secondary

val ColorScheme.secondaryText get() = onSurfaceVariant
val ColorScheme.separator get() = outlineVariant

/** Input fields and cards that sit on a card. */
val ColorScheme.raised get() = surfaceContainerHigh

/** Tracks of switches and segmented controls. */
val ColorScheme.track get() = surfaceContainerHighest
