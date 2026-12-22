package com.deck.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DeckBg = Color(0xFF14191F)
val Panel = Color(0xFF1E252E)
val Panel2 = Color(0xFF29313C)
val Accent = Color(0xFF1A9FFF)
val TextDim = Color(0xFF8B929A)
val Good = Color(0xFF5BC46A)
val Warn = Color(0xFFFFA43B)
val Bad = Color(0xFFE5484D)

@Composable
fun DeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.White,
            background = DeckBg,
            onBackground = Color.White,
            surface = Panel,
            onSurface = Color.White,
            surfaceVariant = Panel2,
            onSurfaceVariant = TextDim,
            error = Bad,
        ),
        content = content,
    )
}
