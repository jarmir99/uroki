package com.deck.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel
import com.deck.app.data.PrinterConfig

@Composable
fun SettingsScreen(vm: DeckViewModel) {
    val ctx = LocalContext.current
    val cfg by vm.printerConfig.collectAsState()
    val printer by vm.printer.state.collectAsState()
    val keepOn by vm.keepScreenOn.collectAsState()

    var ip by remember(cfg) { mutableStateOf(cfg.ip) }
    var serial by remember(cfg) { mutableStateOf(cfg.serial) }
    var code by remember(cfg) { mutableStateOf(cfg.code) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Настройки", fontSize = 24.sp, fontWeight = FontWeight.SemiBold)

        Section("Принтер Bambu A1 mini") {
            Text(
                "На принтере: Настройки → LAN Only Mode (вкл) → Developer Mode (вкл). " +
                    "Там же видны IP и код доступа. Серийный номер — в Настройки → Device или в Bambu Studio.",
                fontSize = 13.sp, color = TextDim,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    ip, { ip = it }, Modifier.weight(1f), singleLine = true,
                    label = { Text("IP-адрес") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    serial, { serial = it }, Modifier.weight(1f), singleLine = true,
                    label = { Text("Серийный номер") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                OutlinedTextField(
                    code, { code = it }, Modifier.weight(1f), singleLine = true,
                    label = { Text("Код доступа") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.savePrinter(PrinterConfig(ip, serial, code)) }) { Text("Сохранить и подключиться") }
                StatusChip(printer)
            }
            printer.error?.let { Text(it, fontSize = 13.sp, color = TextDim) }
        }

        Section("Экран") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Не гасить экран", fontSize = 16.sp)
                    Text("Удобно, когда A34 стоит на подставке. Часы слегка сдвигаются, чтобы не выжигать экран.",
                        fontSize = 12.sp, color = TextDim)
                }
                Switch(checked = keepOn, onCheckedChange = { vm.setKeepScreenOn(it) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    try {
                        ctx.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                        ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                }) { Text("Сделать Deck главным экраном") }
                OutlinedButton(onClick = { vm.reloadApps() }) { Text("Обновить список приложений") }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .widthIn(max = 900.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Panel)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        content()
    }
}
