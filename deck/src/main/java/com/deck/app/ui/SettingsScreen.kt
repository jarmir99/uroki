package com.deck.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel
import com.deck.app.data.PcConfig
import com.deck.app.data.PrinterConfig

@Composable
fun SettingsScreen(vm: DeckViewModel) {
    val pc by vm.pcConfig.collectAsState()
    val cfg by vm.printerConfig.collectAsState()
    val printer by vm.printer.state.collectAsState()
    val keepOn by vm.keepScreenOn.collectAsState()
    val sound by vm.claudeSound.collectAsState()
    var ip by remember(cfg) { mutableStateOf(cfg.ip) }
    var serial by remember(cfg) { mutableStateOf(cfg.serial) }
    var code by remember(cfg) { mutableStateOf(cfg.code) }

    Column(Modifier.fillMaxSize()) {
        TopBar("Настройки", { vm.screen.value = Screen.HOME })
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Toggle("Не гасить экран", keepOn, vm::setKeepScreenOn)
                Toggle("Звук, когда Claude ответил", sound, vm::setClaudeSound)
                PillButton("Оформление", Modifier.fillMaxWidth()) { vm.screen.value = Screen.LOOK }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Компьютер", fontSize = 13.sp, color = TextDim)
                        Text(pc.name.ifBlank { "не подключён" }, fontSize = 17.sp)
                    }
                    if (pc.isValid) PillButton("Отключить") { vm.savePc(PcConfig()) }
                }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Принтер A1 mini: ${printerStatus(printer)}", fontSize = 17.sp)
                Text("На принтере включи LAN Only Mode, затем Developer Mode.", fontSize = 13.sp, color = TextDim)
                Field("IP-адрес", ip, KeyboardType.Uri) { ip = it }
                Field("Серийный номер", serial, KeyboardType.Ascii) { serial = it }
                Field("Код доступа", code, KeyboardType.Ascii) { code = it }
                PillButton("Сохранить", Modifier.fillMaxWidth(), Ink, Bg) { vm.savePrinter(PrinterConfig(ip, serial, code)) }
                printer.error?.let { Text(it, fontSize = 13.sp, color = Coral) }
            }
        }
    }
}

@Composable
fun Toggle(text: String, on: Boolean, set: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 17.sp)
        Switch(on, set)
    }
}
