package com.deck.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel
import com.deck.app.printer.BambuCamera
import com.deck.app.printer.CamEvent
import com.deck.app.printer.Conn

@Composable
fun PrinterScreen(vm: DeckViewModel) {
    val cfg by vm.printerConfig.collectAsState()
    val s by vm.printer.state.collectAsState()
    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var camMsg by remember { mutableStateOf("Подключаюсь к камере…") }
    var askStop by remember { mutableStateOf(false) }

    LaunchedEffect(cfg) { // камера работает, только пока открыт этот экран
        frame = null
        if (cfg.isValid) BambuCamera.frames(cfg.ip, cfg.code).collect {
            when (it) {
                is CamEvent.Frame -> frame = it.image
                is CamEvent.Error -> { frame = null; camMsg = it.message }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("Принтер", { vm.screen.value = Screen.HOME })
        if (!cfg.isValid) {
            Column(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Text("Принтер ещё не настроен", fontSize = 24.sp, fontWeight = FontWeight.Light)
                PillButton("Настроить") { vm.screen.value = Screen.SETTINGS }
            }
            return@Column
        }
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Box(
                Modifier.weight(1.2f).fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(Panel),
                contentAlignment = Alignment.Center,
            ) {
                frame?.let { Image(it, "Камера принтера", Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    ?: Text(camMsg, color = TextDim, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(20.dp))
            }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (s.isActiveJob) {
                    Text("${s.percent}%", fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.Light)
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Panel2)) {
                        Box(Modifier.fillMaxWidth(s.percent.coerceIn(0, 100) / 100f).fillMaxHeight().background(Ink))
                    }
                    if (s.taskName.isNotBlank()) Text(s.taskName, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Осталось ${formatMinutes(s.remainingMin)}, слой ${s.layer} из ${s.totalLayers}", fontSize = 14.sp, color = TextDim)
                } else {
                    Text(printerStatus(s), fontSize = 32.sp, fontWeight = FontWeight.Light)
                    s.error?.let { Text(it, fontSize = 13.sp, color = TextDim) }
                }
                Text("Сопло ${temp(s.nozzle, s.nozzleTarget)}, стол ${temp(s.bed, s.bedTarget)}", fontSize = 14.sp, color = TextDim)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (s.isPaused) PillButton("Дальше", Modifier.weight(1f)) { vm.printer.resume() }
                    else PillButton("Пауза", Modifier.weight(1f), enabled = s.isPrinting) { vm.printer.pause() }
                    PillButton("Стоп", Modifier.weight(1f), fg = Coral, enabled = s.isActiveJob) { askStop = true }
                }
                PillButton(
                    if (s.lightOn) "Свет включён" else "Свет выключен", Modifier.fillMaxWidth(),
                    if (s.lightOn) Ink else Panel, if (s.lightOn) Color.Black else Ink, s.conn == Conn.CONNECTED,
                ) { vm.printer.setLight(!s.lightOn) }
            }
        }
    }

    if (askStop) AlertDialog(
        onDismissRequest = { askStop = false },
        title = { Text("Остановить печать?") },
        text = { Text("Продолжить её потом будет нельзя.") },
        confirmButton = { TextButton({ vm.printer.stop(); askStop = false }) { Text("Остановить", color = Coral) } },
        dismissButton = { TextButton({ askStop = false }) { Text("Отмена") } },
    )
}

private fun temp(now: Double, target: Double) = "${now.toInt()}°" + if (target > 0) " из ${target.toInt()}°" else ""
