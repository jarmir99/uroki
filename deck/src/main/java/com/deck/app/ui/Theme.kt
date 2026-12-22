package com.deck.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Чёрный, белый, серый и один цвет-акцент — только для Claude и важных действий
val Bg = Color.Black
val Panel = Color(0xFF141415)
val Panel2 = Color(0xFF2A2A2D)
val Ink = Color(0xFFF4F4F5)
val TextDim = Color(0xFF8E8E94)
val Coral = Color(0xFFD97757)

@Composable
fun DeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Ink, onPrimary = Color.Black, background = Bg, onBackground = Ink,
            surface = Bg, onSurface = Ink, surfaceVariant = Panel, onSurfaceVariant = TextDim,
            surfaceContainerHigh = Panel, outline = Panel2, error = Coral,
        ),
    ) { Surface(color = Bg, contentColor = Ink, content = content) }
}
