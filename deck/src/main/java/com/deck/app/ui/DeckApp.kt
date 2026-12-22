package com.deck.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel

enum class Tab(val title: String, val icon: ImageVector) {
    HOME("Главная", Icons.Rounded.Home),
    APPS("Приложения", Icons.Rounded.Apps),
    PRINTER("Принтер", Icons.Rounded.Print),
    SETTINGS("Настройки", Icons.Rounded.Settings),
}

@Composable
fun DeckApp(vm: DeckViewModel) {
    val tab by vm.tab.collectAsState()

    // Deck — это главный экран: «Назад» всегда ведёт на главную, а не закрывает его
    BackHandler { vm.tab.value = Tab.HOME }

    Row(
        Modifier
            .fillMaxSize()
            .background(DeckBg)
            .windowInsetsPadding(WindowInsets.displayCutout)
    ) {
        Sidebar(tab) { vm.tab.value = it }
        Box(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(16.dp)
        ) {
            when (tab) {
                Tab.HOME -> HomeScreen(vm)
                Tab.APPS -> AppsScreen(vm)
                Tab.PRINTER -> PrinterScreen(vm)
                Tab.SETTINGS -> SettingsScreen(vm)
            }
        }
    }
}

@Composable
private fun Sidebar(selected: Tab, onSelect: (Tab) -> Unit) {
    val now by rememberNow()
    val battery by rememberBattery()
    Column(
        Modifier
            .width(92.dp)
            .fillMaxHeight()
            .background(Panel)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Tab.entries.forEach { t ->
            val active = t == selected
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (active) Accent.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelect(t) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, null, tint = if (active) Accent else TextDim, modifier = Modifier.size(26.dp))
                Spacer(Modifier.height(4.dp))
                Text(t.title, fontSize = 10.sp, color = if (active) Color.White else TextDim, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(formatTime(now), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "${battery.level}%" + if (battery.charging) " ⚡" else "",
            fontSize = 12.sp,
            color = if (battery.level <= 15 && !battery.charging) Bad else TextDim,
        )
    }
}
