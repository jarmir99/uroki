package com.deck.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deck.app.DeckViewModel

enum class Screen { HOME, PICKER, PRINTER, LOOK, SETTINGS }

@Composable
fun DeckApp(vm: DeckViewModel) {
    val screen by vm.screen.collectAsState()
    val pc by vm.pcConfig.collectAsState()
    val alert by vm.claudeAlert.collectAsState()

    BackHandler {
        if (vm.claudeAlert.value != null) vm.claudeAlert.value = null else vm.screen.value = Screen.HOME
    }

    val look by vm.look.collectAsState()
    val world = remember { SnowWorld() }
    val play = look.snow && screen == Screen.HOME && pc.isValid && alert == null
    Box(Modifier.fillMaxSize().background(Bg).then(if (play) Modifier.snowTouch(world) else Modifier)) {
        if (look.snow) Snow(world, play)
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout).imePadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            when (screen) {
                Screen.HOME -> if (pc.isValid) HomeScreen(vm, world) else PairScreen(vm)
                Screen.PICKER -> PickerScreen(vm)
                Screen.PRINTER -> PrinterScreen(vm)
                Screen.LOOK -> LookScreen(vm)
                Screen.SETTINGS -> SettingsScreen(vm)
            }
        }
        AnimatedVisibility(alert != null, enter = fadeIn(tween(250)), exit = fadeOut(tween(200))) {
            ClaudeAlert(alert ?: "", { vm.claudeAlert.value = null }) {
                vm.pc.openClaude()
                vm.claudeAlert.value = null
            }
        }
    }
}

@Composable
private fun ClaudeAlert(text: String, onDismiss: () -> Unit, onOpen: () -> Unit) {
    val pulse by rememberInfiniteTransition(label = "p").animateFloat(
        0.85f, 1.15f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "s",
    )
    Box(
        Modifier.fillMaxSize().background(Bg)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss)
            .padding(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(28.dp).scale(pulse).clip(CircleShape).background(Coral))
            Spacer(Modifier.height(28.dp))
            Text("Claude ответил", fontSize = 44.sp, fontWeight = FontWeight.Light)
            if (text.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(text, color = TextDim, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(28.dp))
            PillButton("Открыть на компьютере", bg = Coral, fg = Color.Black, onClick = onOpen)
        }
    }
}
