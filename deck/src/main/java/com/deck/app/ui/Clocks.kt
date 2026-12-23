package com.deck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// без этого Android добавляет крупным цифрам лишние поля сверху и снизу
private val TIGHT = TextStyle(
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Часы шириной 212 dp в выбранном стиле, снизу дата */
@Composable
fun DeckClock(style: ClockStyle, now: Long, showDate: Boolean = true) {
    val c = Calendar.getInstance().apply { timeInMillis = now }
    val h = c.get(Calendar.HOUR_OF_DAY)
    val m = c.get(Calendar.MINUTE)
    val s = c.get(Calendar.SECOND)
    val hh = "%02d".format(h)
    val mm = "%02d".format(m)

    Column(Modifier.width(212.dp)) {
        when (style) {
            ClockStyle.THIN -> Text("$hh:$mm", fontSize = 72.sp, lineHeight = 76.sp, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false)
            ClockStyle.BOLD -> {
                Text(hh, fontSize = 104.sp, lineHeight = 92.sp, fontWeight = FontWeight.Black, letterSpacing = (-4).sp, style = TIGHT)
                Text(mm, fontSize = 104.sp, lineHeight = 92.sp, fontWeight = FontWeight.Black, letterSpacing = (-4).sp, style = TIGHT, color = Accent)
            }
            ClockStyle.ANALOG -> Analog(h, m, s)
            ClockStyle.DOTS -> Dots("$hh:$mm")
            ClockStyle.FLIP -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Flap(hh); Flap(mm) }
            ClockStyle.WORDS -> {
                Text(hourWords(h), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Medium)
                Text(minuteWords(m), fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Light, color = Accent)
            }
        }
        if (showDate) {
            Spacer(Modifier.height(if (style == ClockStyle.THIN) 0.dp else 10.dp))
            Text(formatDate(now), fontSize = 16.sp, color = TextDim)
        }
    }
}

@Composable
private fun Analog(h: Int, m: Int, s: Int) {
    val ink = Ink
    val dim = TextDim
    val accent = Accent
    val panel = Panel
    Canvas(Modifier.size(176.dp).semantics { contentDescription = "%02d:%02d".format(h, m) }) {
        val r = size.minDimension / 2
        fun at(turn: Float, k: Float) = center + Offset(sin(turn * 2 * PI).toFloat(), -cos(turn * 2 * PI).toFloat()) * (r * k)
        drawCircle(panel, r)
        for (i in 0 until 12) {
            val big = i % 3 == 0
            drawLine(if (big) ink else dim, at(i / 12f, if (big) .78f else .84f), at(i / 12f, .9f), (if (big) 3 else 2).dp.toPx(), StrokeCap.Round)
        }
        drawLine(ink, center, at((h % 12 + m / 60f) / 12f, .5f), 7.dp.toPx(), StrokeCap.Round)
        drawLine(ink, center, at((m + s / 60f) / 60f, .72f), 4.dp.toPx(), StrokeCap.Round)
        drawLine(accent, at(s / 60f + .5f, .14f), at(s / 60f, .8f), 1.5.dp.toPx(), StrokeCap.Round)
        drawCircle(accent, 4.dp.toPx())
    }
}

@Composable
private fun Flap(text: String) {
    val gap = Bg
    Box(Modifier.size(102.dp, 112.dp).clip(RoundedCornerShape(16.dp)).background(Panel), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 72.sp, lineHeight = 76.sp, fontWeight = FontWeight.SemiBold)
        Box(Modifier.fillMaxWidth().height(2.dp).background(gap))
    }
}

// цифры 5×7, каждая строка — 5 бит
private val FONT = arrayOf(
    intArrayOf(14, 17, 19, 21, 25, 17, 14), intArrayOf(4, 12, 4, 4, 4, 4, 14), intArrayOf(14, 17, 1, 2, 4, 8, 31),
    intArrayOf(31, 2, 4, 2, 1, 17, 14), intArrayOf(2, 6, 10, 18, 31, 2, 2), intArrayOf(31, 16, 30, 1, 1, 17, 14),
    intArrayOf(6, 8, 16, 30, 17, 17, 14), intArrayOf(31, 1, 2, 4, 8, 8, 8), intArrayOf(14, 17, 17, 14, 17, 17, 14),
    intArrayOf(14, 17, 17, 15, 1, 2, 12),
)

@Composable
private fun Dots(time: String) {
    val on = Ink
    val off = Panel2.copy(alpha = .55f)
    val accent = Accent
    Canvas(Modifier.size(212.dp, 62.dp).semantics { contentDescription = time }) {
        val step = size.width / 25
        fun dot(x: Int, y: Int, c: Color) = drawCircle(c, step * .38f, Offset((x + .5f) * step, (y + .5f) * step))
        var x = 0
        for (ch in time) {
            if (ch == ':') {
                dot(x, 2, accent); dot(x, 4, accent)
                x += 2
            } else {
                val g = FONT[ch - '0']
                for (y in 0 until 7) for (i in 0 until 5) dot(x + i, y, if (g[y] shr (4 - i) and 1 == 1) on else off)
                x += 6
            }
        }
    }
}

private val TEENS = listOf("ноль", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять", "десять",
    "одиннадцать", "двенадцать", "тринадцать", "четырнадцать", "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать")
private val TENS = listOf("", "", "двадцать", "тридцать", "сорок", "пятьдесят")

private fun words(n: Int) = if (n < 20) TEENS[n] else TENS[n / 10] + if (n % 10 > 0) " " + TEENS[n % 10] else ""
private fun hourWords(h: Int) = words(h)
private fun minuteWords(m: Int) = when {
    m == 0 -> "ровно"
    m < 10 -> "ноль " + words(m)
    else -> words(m)
}
