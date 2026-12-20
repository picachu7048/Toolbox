package com.example.asciibinaryapp.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color

@Composable
private fun transition(target: Color) =
    animateColorAsState(target, tween(180), label = "Toolbox colors")

@Composable
fun ToolboxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkColors else LightColors
    val background by transition(palette.background)
    val surface by transition(palette.surface)
    val panels by transition(palette.surfaceVariant)
    val accent by transition(palette.primaryContainer)

    MaterialTheme(
        colorScheme = palette.copy(
            background = background,
            surface = surface,
            surfaceVariant = panels,
            primaryContainer = accent
        ),
        typography = Typography,
        content = content
    )
}
