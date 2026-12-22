package com.deck.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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

    if (!cfg.isValid) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Принтер ещё не настроен", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text("Укажи IP, серийный номер и код доступа в настройках.", color = TextDim)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { vm.tab.value = Tab.SETTINGS }) { Text("Открыть настройки") }
        }
        return
    }

    var frame by remember { mutableStateOf<ImageBitmap?>(null) }
    var camMsg by remember { mutableStateOf("Подключение к камере…") }
    var showStopDialog by remember { mutableStateOf(false) }

    // камера работает только пока открыта эта вкладка
    LaunchedEffect(cfg) {
        frame = null
        BambuCamera.frames(cfg.ip, cfg.code).collect { ev ->
            when (ev) {
                is CamEvent.Frame -> { frame = ev.image; camMsg = "" }
                is CamEvent.Error -> camMsg = ev.message
            }
        }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // --- камера ---
        Box(
            Modifier
                .weight(1.25f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            val img = frame
            if (img != null) {
                Image(img, "Камера принтера", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Videocam, null, tint = TextDim, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(camMsg, color = TextDim, fontSize = 13.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            if (img != null) {
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Bad)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) { Text("LIVE", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }

        // --- статус и управление ---
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Bambu A1 mini", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                StatusChip(s)
            }
            if (s.conn != Conn.CONNECTED && s.error != null) {
                Text(s.error ?: "", color = TextDim, fontSize = 13.sp)
            }
            if (s.taskName.isNotBlank()) {
                Text(s.taskName, fontSize = 15.sp, maxLines = 2)
            }
            LinearProgressIndicator(
                progress = { s.percent / 100f },
                modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)),
                color = if (s.isPaused) Warn else Accent,
                trackColor = Panel2,
                strokeCap = StrokeCap.Round,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${s.percent}%", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                InfoItem(Icons.Rounded.Schedule, formatMinutes(s.remainingMin))
                InfoItem(Icons.Rounded.Layers, if (s.totalLayers > 0) "${s.layer}/${s.totalLayers}" else "—")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TempBox("Сопло", s.nozzle, s.nozzleTarget, Modifier.weight(1f))
                TempBox("Стол", s.bed, s.bedTarget, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (s.isPaused) {
                    ActionButton("Продолжить", Icons.Rounded.PlayArrow, Accent, true, Modifier.weight(1f)) { vm.printer.resume() }
                } else {
                    ActionButton("Пауза", Icons.Rounded.Pause, Accent, s.isPrinting, Modifier.weight(1f)) { vm.printer.pause() }
                }
                ActionButton("Стоп", Icons.Rounded.Stop, Bad, s.isActiveJob, Modifier.weight(1f)) { showStopDialog = true }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(
                    if (s.lightOn) "Свет: вкл" else "Свет: выкл",
                    Icons.Rounded.Lightbulb,
                    if (s.lightOn) Warn else Panel2,
                    s.conn == Conn.CONNECTED,
                    Modifier.weight(1f),
                ) { vm.printer.setLight(!s.lightOn) }
                ActionButton("Обновить", Icons.Rounded.Refresh, Panel2, s.conn == Conn.CONNECTED, Modifier.weight(1f)) {
                    vm.printer.requestFullStatus()
                }
            }
        }
    }

    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text("Остановить печать?") },
            text = { Text("Печать будет прервана, продолжить её потом будет нельзя.") },
            confirmButton = {
                TextButton(onClick = { vm.printer.stop(); showStopDialog = false }) { Text("Остановить", color = Bad) }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialog = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun InfoItem(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = TextDim, modifier = Modifier.size(18.dp))
        Text(" $text", fontSize = 15.sp, color = TextDim)
    }
}

@Composable
private fun TempBox(label: String, now: Double, target: Double, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Panel)
            .padding(12.dp)
    ) {
        Text(label, fontSize = 12.sp, color = TextDim)
        Text("${now.toInt()}°", fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(if (target > 0) "цель ${target.toInt()}°" else "выкл", fontSize = 12.sp, color = TextDim)
    }
}

@Composable
private fun ActionButton(
    text: String,
    icon: ImageVector,
    color: Color,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(52.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = color,
            contentColor = Color.White,
            disabledContainerColor = Panel,
            disabledContentColor = TextDim,
        ),
    ) {
        Icon(icon, null, modifier = Modifier.size(20.dp))
        Text("  $text", fontSize = 14.sp, maxLines = 1)
    }
}
