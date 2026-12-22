package com.stripcheck.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/** The colours of the design, by name. */
object Palette {
    val ivory = Color(0xFFF6F0E4)
    val ink = Color(0xFF1F1B16)
    val clay = Color(0xFFD97757)
    val turmeric = Color(0xFFF0B44A)
    val leaf = Color(0xFF2C7262)
    val crimson = Color(0xFFA3142E)
    val blue = Color(0xFF1F5FA8)
    val bark = Color(0xFF574E43)

    /** Text and icons on ink. */
    val paper = Color(0xFFFBF8F2)

    /** The one highlighted thing on ink. */
    val lamp = Color(0xFFF8C868)

    /** Links. Clay itself is too light to read as text. */
    val rust = Color(0xFF8A3B1F)
    val hint = Color(0xFF6B6155)

    /** Glass where there is nothing to blur, and its edge. */
    val glass = Color(0xFFFDFAF4)
    val glassEdge = Color(0xFFE3D8C6)
    val switchOff = Color(0xFFBDB2A2)
    val shade = Color(0xFF543016)
    val paleBlue = Color(0xFFD5E5F6)
    val deepBlue = Color(0xFF143F70)

    /** Behind the camera. */
    val night = Color(0xFF2B2119)
    val nightText = Color(0xFFEDE5D8)
}

val AppColors = lightColorScheme(
    primary = Palette.clay, onPrimary = Palette.ink,
    primaryContainer = Palette.clay.copy(alpha = 0.26f), onPrimaryContainer = Palette.ink,
    secondary = Palette.blue, onSecondary = Color.White,
    tertiary = Palette.turmeric, onTertiary = Palette.ink,
    error = Palette.crimson, onError = Color.White,
    background = Palette.ivory, onBackground = Palette.ink,
    surface = Palette.glass, onSurface = Palette.ink, onSurfaceVariant = Palette.bark,
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Palette.glassEdge,
    outline = Palette.bark, outlineVariant = Palette.shade.copy(alpha = 0.16f), scrim = Palette.ink,
)

/** Failed or spurious batch. */
val ColorScheme.failed get() = error

/** Possible match: the user has to compare with the strip. */
val ColorScheme.possible get() = tertiary

/** Not on any list. Blue and never green, so nobody reads it as "safe". */
val ColorScheme.notListed get() = secondary

val ColorScheme.secondaryText get() = onSurfaceVariant
val ColorScheme.separator get() = outlineVariant
val ColorScheme.link get() = Palette.rust
