package com.stripcheck.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView

@Composable
fun StripCheckTheme(reducedMotion: Boolean, haptics: Boolean, content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) DarkColors else LightColors
    val hindi = LocalConfiguration.current.locales[0].language == "hi"
    val view = LocalView.current
    val feedback = remember(view, haptics) { Haptics(view, haptics) }
    MaterialTheme(colorScheme = colors, typography = appTypography(hindi), shapes = MaterialShapes) {
        CompositionLocalProvider(
            LocalReducedMotion provides reducedMotion,
            LocalHaptics provides feedback,
            LocalContentColor provides colors.onSurface,
            content = content,
        )
    }
}
