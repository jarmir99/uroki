package com.deck.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LaptopWindows
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel
import com.deck.app.printer.Conn
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun HomeScreen(vm: DeckViewModel, world: SnowWorld) {
    val density = LocalDensity.current.density
    val now by rememberNow()
    val pc by vm.pc.state.collectAsState()
    val icons by vm.pc.icons.collectAsState()
    val tiles by vm.tiles.collectAsState()
    val printer by vm.printer.state.collectAsState()
    val look by vm.look.collectAsState()

    // часы раз в минуту чуть сдвигаются, чтобы AMOLED не выгорал
    val minute = (now / 60_000L).toInt()
    val dx = (minute % 5) * 2
    val dy = (minute / 5 % 5) * 2

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(212.dp).fillMaxHeight()) {
            Box(Modifier.offset(dx.dp, dy.dp)) { DeckClock(look.clock, now) }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LinkIcon(Icons.Rounded.LaptopWindows, "Компьютер: " + if (pc.connected) pc.name else "нет связи",
                    if (pc.connected) Link.ON else Link.WAIT) { vm.screen.value = Screen.SETTINGS }
                LinkIcon(Icons.Rounded.Print, "Принтер: " + printerStatus(printer),
                    when (printer.conn) { Conn.CONNECTED -> Link.ON; Conn.NOT_CONFIGURED -> Link.OFF; else -> Link.WAIT },
                    if (printer.isActiveJob) printer.percent / 100f else null) { vm.screen.value = Screen.PRINTER }
                if (printer.isActiveJob) Column {
                    Text("${printer.percent}%", fontSize = 16.sp)
                    Text(if (printer.isPaused) "пауза" else formatMinutes(printer.remainingMin), fontSize = 13.sp, color = TextDim, maxLines = 1)
                }
            }
        }

        Column(Modifier.weight(1f).fillMaxHeight().alpha(if (pc.connected) 1f else 0.35f)) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (look.tiles == TileStyle.LIST) 2 else 4),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tiles, key = { it }) { id ->
                    LaunchedEffect(id, pc.connected) { if (pc.connected) vm.pc.requestIcon(id) }
                    val name = pc.apps.firstOrNull { it.id == id }?.name ?: ""
                    AppTile(look.tiles, name, icons[id], pc.connected, { vm.screen.value = Screen.PICKER }) { vm.pc.launch(id) }
                }
                item(key = "+") {
                    Box(
                        Modifier.fillMaxWidth().height(look.tiles.height.dp).clip(RoundedCornerShape(24.dp))
                            .clickable(pc.connected) { vm.screen.value = Screen.PICKER },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Add, "Добавить программу", tint = TextDim, modifier = Modifier.size(28.dp)) }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RoundButton(Icons.Rounded.SkipPrevious, "Предыдущий трек", pc.connected) { vm.pc.media("prev") }
                RoundButton(Icons.Rounded.PlayArrow, "Пуск или пауза", pc.connected) { vm.pc.media("play") }
                RoundButton(Icons.Rounded.SkipNext, "Следующий трек", pc.connected) { vm.pc.media("next") }
                Spacer(Modifier.weight(1f).height(1.dp).onGloballyPositioned {
                    val b = it.boundsInRoot() // здесь снеговика не закрывают кнопки
                    world.gapLeft = b.left / density
                    world.gapRight = b.right / density
                })
                RoundButton(Icons.Rounded.Palette, "Оформление") { vm.screen.value = Screen.LOOK }
                RoundButton(Icons.Rounded.Settings, "Настройки") { vm.screen.value = Screen.SETTINGS }
            }
        }

        VolumeBar(pc.volume, pc.muted, pc.connected, vm.pc::setVolume, vm.pc::toggleMute)
    }
}

@Composable
fun AppIcon(name: String, icon: ImageBitmap?, size: Int) {
    if (icon != null) Image(icon, null, Modifier.size(size.dp))
    else Box(Modifier.size(size.dp).clip(CircleShape).background(Panel2), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), fontSize = (size / 2.4f).sp)
    }
}

@Composable
private fun VolumeBar(volume: Float?, muted: Boolean, connected: Boolean, onSet: (Float) -> Unit, onMute: () -> Unit) {
    var local by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    // после отпускания ещё секунду показываем своё значение, чтобы полоса не дёргалась
    LaunchedEffect(dragging) { if (!dragging && local != null) { delay(1000); local = null } }
    val enabled = connected && volume != null
    val v = local ?: volume ?: 0f
    val set by rememberUpdatedState(onSet)

    Column(
        Modifier.width(76.dp).fillMaxHeight().alpha(if (enabled) 1f else 0.35f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Panel)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        dragging = true
                        fun apply(y: Float) {
                            val x = (1f - y / size.height).coerceIn(0f, 1f)
                            local = x
                            set(x)
                        }
                        apply(down.position.y)
                        while (true) {
                            val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            apply(c.position.y)
                            c.consume()
                        }
                        dragging = false
                    }
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(Modifier.fillMaxWidth().fillMaxHeight(v).background(if (muted) Panel2 else Ink))
        }
        Spacer(Modifier.height(8.dp))
        Text(if (volume == null) "—" else "${(v * 100).roundToInt()}", fontSize = 16.sp)
        Spacer(Modifier.height(8.dp))
        RoundButton(
            if (muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            "Выключить или включить звук", enabled, onMute,
        )
    }
}
