package com.deck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel
import com.deck.app.pc.FoundPc
import com.deck.app.pc.PcClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PairScreen(vm: DeckViewModel) {
    val scope = rememberCoroutineScope()
    var found by remember { mutableStateOf<List<FoundPc>>(emptyList()) }
    var host by remember { mutableStateOf("") }
    var touched by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            found = PcClient.discover()
            if (!touched && host.isBlank()) found.firstOrNull()?.let { host = it.host }
            delay(1500)
        }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Подключение к компьютеру", fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(14.dp))
            Text("Запусти DeckPC на компьютере и введи код из его окна. Телефон и компьютер должны быть в одной сети Wi-Fi.",
                color = TextDim, fontSize = 16.sp)
            Spacer(Modifier.height(20.dp))
            if (found.isEmpty()) Text("Ищу компьютер…", color = TextDim, fontSize = 16.sp)
            found.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(if (p.host == host) Panel else Bg)
                        .clickable { host = p.host; touched = true }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(p.name, Modifier.weight(1f), fontSize = 17.sp)
                    if (p.host == host) Icon(Icons.Rounded.Check, null, Modifier.size(20.dp))
                }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Field("Код с компьютера", code, KeyboardType.Number) { code = it.filter(Char::isDigit).take(6) }
            Field("IP компьютера", host, KeyboardType.Uri) { host = it.trim(); touched = true }
            PillButton(
                if (busy) "Подключаю…" else "Подключить", Modifier.fillMaxWidth(), Ink, Color.Black,
                enabled = code.length == 6 && host.isNotBlank() && !busy,
            ) {
                busy = true
                message = null
                scope.launch {
                    try {
                        val port = found.firstOrNull { it.host == host }?.port ?: 47801
                        val cfg = PcClient.pair(host, port, code)
                        if (cfg == null) message = "Код не подошёл. Проверь его в окне DeckPC." else vm.savePc(cfg)
                    } catch (e: Exception) {
                        message = "Компьютер не отвечает. Проверь, что DeckPC запущен и разрешён в брандмауэре Windows."
                    }
                    busy = false
                }
            }
            message?.let { Text(it, color = Coral, fontSize = 14.sp) }
        }
    }
}

@Composable
fun Field(label: String, value: String, type: KeyboardType, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value, onChange, modifier.fillMaxWidth(), singleLine = true, label = { Text(label) },
        shape = RoundedCornerShape(16.dp), keyboardOptions = KeyboardOptions(keyboardType = type),
    )
}

@Composable
fun PickerScreen(vm: DeckViewModel) {
    val pc by vm.pc.state.collectAsState()
    val icons by vm.pc.icons.collectAsState()
    val tiles by vm.tiles.collectAsState()
    var q by remember { mutableStateOf("") }
    val shown = pc.apps.filter { it.name.contains(q.trim(), true) }.sortedBy { it.id !in tiles }

    Column(Modifier.fillMaxSize()) {
        TopBar("Программы", { vm.screen.value = Screen.HOME }) {
            Field("Поиск", q, KeyboardType.Text, Modifier.width(260.dp)) { q = it }
        }
        if (pc.apps.isEmpty()) Text(if (pc.connected) "Загружаю список…" else "Нет связи с компьютером", color = TextDim)
        LazyVerticalGrid(
            GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(shown, key = { it.id }) { app ->
                LaunchedEffect(app.id) { vm.pc.requestIcon(app.id) }
                val on = app.id in tiles
                Row(
                    Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (on) Panel2 else Panel).clickable { vm.toggleTile(app.id) }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIcon(app.name, icons[app.id], 32)
                    Spacer(Modifier.width(12.dp))
                    Text(app.name, Modifier.weight(1f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (on) Icon(Icons.Rounded.Check, "Добавлено", Modifier.size(20.dp))
                }
            }
        }
    }
}
