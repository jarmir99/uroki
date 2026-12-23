package com.deck.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel

@Composable
fun LookScreen(vm: DeckViewModel) {
    val look by vm.look.collectAsState()
    val now by rememberNow()

    Column(Modifier.fillMaxSize()) {
        TopBar("Оформление", { vm.screen.value = Screen.HOME })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Choice("Тема", Palette.entries, look.palette, { it.title }, { it.bg }, { vm.setLook(look.copy(palette = it)) }) { p ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (c in listOf(p.ink, p.accent, p.panel2)) Box(Modifier.size(24.dp).clip(CircleShape).background(c))
                }
            }
            Choice("Часы", ClockStyle.entries, look.clock, { it.title }, { null }, { vm.setLook(look.copy(clock = it)) }) {
                Box(Modifier.scale(if (it == ClockStyle.BOLD || it == ClockStyle.ANALOG) .42f else .58f).wrapContentSize(unbounded = true)) { DeckClock(it, now, false) }
            }
            Choice("Программы", TileStyle.entries, look.tiles, { it.title }, { null }, { vm.setLook(look.copy(tiles = it)) }) {
                Box(Modifier.scale(.72f).wrapContentSize(unbounded = true)) {
                    Box(Modifier.requiredWidth(if (it == TileStyle.LIST) 180.dp else 116.dp)) {
                        AppTile(it, "Музыка", null, false, {}, {})
                    }
                }
            }
            Toggle("Снег", look.snow) { vm.setLook(look.copy(snow = it)) }
        }
    }
}

@Composable
private fun <T> Choice(
    title: String, all: List<T>, selected: T, name: (T) -> String, bg: (T) -> Color?,
    onPick: (T) -> Unit, sample: @Composable (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 17.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (v in all) {
                val on = v == selected
                val shape = RoundedCornerShape(20.dp)
                Column(Modifier.clip(shape).clickable { onPick(v) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier.size(148.dp, 96.dp).clip(shape).background(bg(v) ?: Bg)
                            .border(if (on) 2.dp else 1.dp, if (on) Ink else Panel2, shape),
                        contentAlignment = Alignment.Center,
                    ) { sample(v) }
                    Text(name(v), Modifier.padding(vertical = 6.dp), fontSize = 13.sp, color = if (on) Ink else TextDim)
                }
            }
        }
    }
}
