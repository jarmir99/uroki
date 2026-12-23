package com.deck.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

enum class Palette(
    val title: String, val bg: Color, val panel: Color, val panel2: Color,
    val ink: Color, val dim: Color, val accent: Color, val snow: Color,
) {
    NIGHT("Ночь", Color.Black, Color(0xFF141415), Color(0xFF2A2A2D), Color(0xFFF4F4F5), Color(0xFF8E8E94), Color(0xFFD97757), Color(0xFFD5DAE2)),
    PINE("Хвоя", Color(0xFF07100C), Color(0xFF10201A), Color(0xFF21392D), Color(0xFFE9F3EC), Color(0xFF86A393), Color(0xFF7FC79A), Color(0xFFCFE0D7)),
    ICE("Лёд", Color(0xFF060D16), Color(0xFF0F1B2A), Color(0xFF20354D), Color(0xFFEAF2FB), Color(0xFF869EB8), Color(0xFF7DB7F0), Color(0xFFCCDDF0)),
    CHERRY("Вишня", Color(0xFF12070B), Color(0xFF221018), Color(0xFF40202C), Color(0xFFFBECEF), Color(0xFFB08D98), Color(0xFFEE6C84), Color(0xFFEBD6DC)),
    DAY("День", Color(0xFFE9EDF2), Color(0xFFFBFCFD), Color(0xFFCBD3DD), Color(0xFF171B21), Color(0xFF5F6975), Color(0xFFC4552F), Color.White),
}

enum class ClockStyle(val title: String) { THIN("Тонкие"), BOLD("Крупные"), ANALOG("Стрелки"), DOTS("Точки"), FLIP("Табло"), WORDS("Словами") }
enum class TileStyle(val title: String, val height: Int) { CARDS("Карточки", 116), ICONS("Иконки", 108), CIRCLES("Круги", 116), LARGE("Без подписей", 104), LIST("Список", 64) }

data class Look(
    val palette: Palette = Palette.NIGHT,
    val clock: ClockStyle = ClockStyle.THIN,
    val tiles: TileStyle = TileStyle.CARDS,
    val snow: Boolean = true,
)

val LocalPalette = compositionLocalOf { Palette.NIGHT }

val Bg: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.bg
val Panel: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panel
val Panel2: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panel2
val Ink: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.ink
val TextDim: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.dim
val Accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
/** Цвет Claude и опасных действий, одинаковый во всех темах */
val Coral = Color(0xFFD97757)

@Composable
fun DeckTheme(palette: Palette, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(
            colorScheme = darkColorScheme(
                primary = Ink, onPrimary = Bg, background = Bg, onBackground = Ink,
                surface = Bg, onSurface = Ink, surfaceVariant = Panel, onSurfaceVariant = TextDim,
                surfaceContainerHigh = Panel, surfaceContainerHighest = Panel2, outline = TextDim, error = Coral,
            ),
        ) { Surface(color = Bg, contentColor = Ink, content = content) }
    }
}
