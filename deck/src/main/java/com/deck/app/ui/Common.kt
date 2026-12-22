package com.deck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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

fun formatTime(ms: Long): String = SimpleDateFormat("HH:mm", RU).format(Date(ms))
fun formatDate(ms: Long): String = SimpleDateFormat("EEEE, d MMMM", RU).format(Date(ms))

fun formatMinutes(min: Int): String = when {
    min <= 0 -> "—"
    min < 60 -> "$min мин"
    else -> "${min / 60} ч ${min % 60} мин"
}

fun printerStatus(s: PrinterState): String = when (s.conn) {
    Conn.NOT_CONFIGURED -> "не настроен"
    Conn.CONNECTING -> "подключение…"
    Conn.ERROR -> "нет связи"
    Conn.CONNECTED -> when (s.gcodeState) {
        "RUNNING" -> "${s.percent}% · ${formatMinutes(s.remainingMin)}"
        "PREPARE" -> "подготовка"
        "PAUSE" -> "пауза, ${s.percent}%"
        "FINISH" -> "готово"
        "FAILED" -> "ошибка печати"
        "IDLE" -> "свободен"
        else -> "…"
    }
}

@Composable
fun RoundButton(icon: ImageVector, desc: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(Panel).clickable(enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (enabled) Ink else Panel2, modifier = Modifier.size(24.dp)) }
}

@Composable
fun PillButton(text: String, modifier: Modifier = Modifier, bg: Color = Panel, fg: Color = Ink, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(if (enabled) bg else Panel)
            .clickable(enabled, onClick = onClick).padding(horizontal = 22.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) fg else TextDim, fontSize = 15.sp, maxLines = 1) }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Назад", onClick = onBack)
        Spacer(Modifier.width(16.dp))
        Text(title, fontSize = 22.sp, modifier = Modifier.weight(1f))
        trailing()
    }
}
