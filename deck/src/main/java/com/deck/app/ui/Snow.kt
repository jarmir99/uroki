package com.deck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

private class Flake(val x: Float, val y: Float, val r: Float, val speed: Float, val sway: Float, val phase: Float, val alpha: Float)

/** Сугроб у нижнего края и мелкие падающие точки. Лежит под кнопками и не мешает нажатиям. */
@Composable
fun Snow() {
    val color = LocalPalette.current.snow
    val flakes = remember {
        val rnd = Random(7)
        List(70) {
            val near = rnd.nextFloat() // 0 — далёкая мелкая снежинка, 1 — близкая
            Flake(rnd.nextFloat(), rnd.nextFloat(), .7f + near * 1.1f, 9f + near * 17f, 4f + rnd.nextFloat() * 9f, rnd.nextFloat() * 6.28f, .3f + near * .55f)
        }
    }
    var t by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = System.nanoTime()
        while (true) { // 30 кадров в секунду хватает, а телефон не греется
            t = (System.nanoTime() - start) / 1e9f
            delay(33)
        }
    }
    val back = remember { Path() }
    val front = remember { Path() }

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val dp = 1.dp.toPx()
        // сугроб медленно ползёт в сторону, чтобы не выжигать экран
        fun drift(p: Path, base: Float, amp: Float, shift: Float) {
            p.rewind()
            p.moveTo(0f, h)
            var x = 0f
            while (x <= w + 6 * dp) {
                val u = x / dp + shift
                // модуль синуса даёт округлые холмики, а не волну
                val hills = .55f * abs(sin(u / 61f)) + .3f * abs(sin(u / 26f + 1.3f)) + .15f * sin(u / 140f)
                p.lineTo(x, h - (base + amp * hills) * dp)
                x += 3 * dp
            }
            p.lineTo(w + 6 * dp, h)
            p.close()
        }
        for (f in flakes) {
            val y = (f.y * h + t * f.speed * dp) % (h + 8 * dp) - 4 * dp
            val x = f.x * w + sin(t * .6f + f.phase) * f.sway * dp
            drawCircle(color, f.r * dp, Offset(x, y), alpha = f.alpha)
        }
        drift(back, 7f, 13f, 300f - t * .10f)
        drawPath(back, color, alpha = .5f)
        drift(front, 3f, 12f, t * .16f)
        drawPath(front, color, alpha = 1f)
    }
}
