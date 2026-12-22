package com.deck.app.ui

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel
import com.deck.app.data.AppRepository
import com.deck.app.printer.PrinterState

@Composable
fun HomeScreen(vm: DeckViewModel) {
    val ctx = LocalContext.current
    val now by rememberNow()
    val battery by rememberBattery()
    val printer by vm.printer.state.collectAsState()
    val apps by vm.apps.collectAsState()
    val favs by vm.favorites.collectAsState()
    var torchOn by remember { mutableStateOf(false) }

    // лёгкий сдвиг часов раз в минуту, чтобы AMOLED не выжигался
    val minute = (now / 60_000L).toInt()
    val shiftX = ((minute % 5) - 2) * 3
    val shiftY = (((minute / 5) % 5) - 2) * 3

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(
            Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.offset(shiftX.dp, shiftY.dp)) {
                Text(formatTime(now), fontSize = 104.sp, fontWeight = FontWeight.Light, lineHeight = 104.sp)
                Text(formatDate(now), fontSize = 22.sp, color = TextDim)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (battery.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryFull,
                        null,
                        tint = if (battery.level <= 15 && !battery.charging) Bad else TextDim,
                    )
                    Text(
                        " ${battery.level}%" + if (battery.charging) " · заряжается" else "",
                        color = TextDim, fontSize = 16.sp,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickTile(
                    if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                    "Фонарик", torchOn,
                ) { if (setTorch(ctx, !torchOn)) torchOn = !torchOn }
                QuickTile(Icons.Rounded.Wifi, "Wi-Fi") { openSettings(ctx, Settings.ACTION_WIFI_SETTINGS) }
                QuickTile(Icons.Rounded.Bluetooth, "Bluetooth") { openSettings(ctx, Settings.ACTION_BLUETOOTH_SETTINGS) }
                QuickTile(Icons.Rounded.Settings, "Система") { openSettings(ctx, Settings.ACTION_SETTINGS) }
            }
        }

        Column(
            Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PrinterCard(printer) { vm.tab.value = Tab.PRINTER }
            Text("Избранное", fontSize = 15.sp, color = TextDim)
            val favApps = apps.filter { it.packageName in favs }
            if (favApps.isEmpty()) {
                Text(
                    "Во вкладке «Приложения» удерживай значок, чтобы добавить его сюда.",
                    color = TextDim, fontSize = 13.sp,
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(favApps, key = { it.packageName }) { app ->
                        Column(
                            Modifier
                                .width(76.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { AppRepository.launch(ctx, app.packageName) }
                                .padding(6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(app.icon, app.label, Modifier.size(52.dp))
                            Text(app.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PrinterCard(s: PrinterState, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Print, null, tint = Accent)
            Text("  Bambu A1 mini", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            StatusChip(s)
        }
        if (s.isActiveJob) {
            if (s.taskName.isNotBlank()) {
                Text(s.taskName, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            LinearProgressIndicator(
                progress = { s.percent / 100f },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = if (s.isPaused) Warn else Accent,
                trackColor = Panel2,
                strokeCap = StrokeCap.Round,
            )
            Text("${s.percent}% · осталось ${formatMinutes(s.remainingMin)}", fontSize = 13.sp, color = TextDim)
        } else if (s.error != null) {
            Text(s.error, fontSize = 12.sp, color = TextDim, maxLines = 2)
        } else {
            Text(
                "Сопло ${s.nozzle.toInt()}° · Стол ${s.bed.toInt()}°",
                fontSize = 13.sp, color = TextDim,
            )
        }
    }
}

@Composable
private fun QuickTile(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .width(84.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) Accent else Panel)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = if (active) Color.White else Color.White.copy(alpha = 0.85f))
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 11.sp, color = if (active) Color.White else TextDim, maxLines = 1)
    }
}

private fun openSettings(ctx: Context, action: String) {
    try {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}

private fun setTorch(ctx: Context, on: Boolean): Boolean = try {
    val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = cm.cameraIdList.firstOrNull {
        cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }
    if (id != null) { cm.setTorchMode(id, on); true } else false
} catch (_: Exception) {
    false
}
