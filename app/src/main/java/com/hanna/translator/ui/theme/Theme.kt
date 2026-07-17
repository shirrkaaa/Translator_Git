package com.hanna.translator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val LightColorScheme = lightColorScheme(
    primary = Teal,
    secondary = Jade,
    error = Ruby,
    background = Mist,
    surface = Paper,
    surfaceVariant = Panel,
    onPrimary = Paper,
    onSecondary = Paper,
    onError = Paper,
    onBackground = Ink,
    onSurface = Ink,
    onSurfaceVariant = Muted
)

@Composable
fun TranslatorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        content = content
    )
}
