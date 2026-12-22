package com.deck.app.ui

import android.content.Context
import android.os.BatteryManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.printer.Conn
import com.deck.app.printer.PrinterState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val RU = Locale.forLanguageTag("ru")

@Composable
fun rememberNow(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(1000 - value % 1000)
    }
}

data class Battery(val level: Int, val charging: Boolean)

@Composable
fun rememberBattery(): State<Battery> {
    val ctx = LocalContext.current
    return produceState(readBattery(ctx)) {
        while (true) {
            value = readBattery(ctx)
            delay(30_000)
        }
    }
}

private fun readBattery(ctx: Context): Battery {
    val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    return Battery(bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY), bm.isCharging)
}

fun formatTime(ms: Long): String = SimpleDateFormat("HH:mm", RU).format(Date(ms))

fun formatDate(ms: Long): String =
    SimpleDateFormat("EEEE, d MMMM", RU).format(Date(ms)).replaceFirstChar { it.uppercase() }

fun formatMinutes(min: Int): String = when {
    min <= 0 -> "—"
    min < 60 -> "$min мин"
    else -> "${min / 60} ч ${min % 60} мин"
}

fun statusText(s: PrinterState): Pair<String, Color> = when (s.conn) {
    Conn.NOT_CONFIGURED -> "Не настроен" to TextDim
    Conn.CONNECTING -> "Подключение…" to Warn
    Conn.ERROR -> "Нет связи" to Bad
    Conn.CONNECTED -> when (s.gcodeState) {
        "RUNNING" -> "Печатает" to Accent
        "PREPARE" -> "Подготовка" to Accent
        "PAUSE" -> "Пауза" to Warn
        "FINISH" -> "Готово" to Good
        "FAILED" -> "Ошибка печати" to Bad
        "IDLE" -> "Свободен" to Good
        "" -> "Получаю данные…" to TextDim
        else -> s.gcodeState to TextDim
    }
}

@Composable
fun StatusChip(s: PrinterState) {
    val (text, color) = statusText(s)
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.18f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}
