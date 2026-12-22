package com.deck.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.deck.app.DeckViewModel
import com.deck.app.call.CallSession
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

private val PERMISSIONS = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)

@Composable
fun CallScreen(vm: DeckViewModel) {
    val ctx = LocalContext.current
    fun granted() = PERMISSIONS.all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
    var ok by remember { mutableStateOf(granted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ok = granted() }
    LaunchedEffect(Unit) { if (!ok) ask.launch(PERMISSIONS) }

    if (ok) ActiveCall(vm)
    else Column(Modifier.fillMaxSize()) {
        TopBar("Звонок", { vm.screen.value = Screen.HOME })
        Text("Для звонка нужны камера и микрофон телефона.", fontSize = 17.sp)
        Spacer(Modifier.height(16.dp))
        PillButton("Разрешить") { ask.launch(PERMISSIONS) }
        Spacer(Modifier.height(12.dp))
        Text("Если окно не появляется, включи их в настройках приложения Deck.", fontSize = 14.sp, color = TextDim)
    }
}

@Composable
private fun ActiveCall(vm: DeckViewModel) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val owner = LocalLifecycleOwner.current
    val call = remember { CallSession(ctx.applicationContext, vm.pcConfig.value, vm.pc.host) }
    val mic by call.mic.collectAsState()
    val cam by call.camera.collectAsState()
    val sound by call.sound.collectAsState()
    val aStatus by call.audioStatus.collectAsState()
    val vStatus by call.videoStatus.collectAsState()
    var front by remember { mutableStateOf(true) }
    val preview = remember { PreviewView(ctx).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    var camError by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        call.start()
        onDispose { view.keepScreenOn = false; call.stop() }
    }

    val executor = remember { Executors.newSingleThreadExecutor() }
    DisposableEffect(Unit) { onDispose { executor.shutdown() } }
    val analysis = remember {
        ImageAnalysis.Builder()
            .setResolutionSelector(ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)).build())
            .setOutputImageRotationEnabled(true)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            .also { it.setAnalyzer(executor, call::onFrame) }
    }
    DisposableEffect(front, cam) {
        val future = ProcessCameraProvider.getInstance(ctx)
        var active = true
        future.addListener({
            if (!active) return@addListener
            try {
                val p = future.get()
                p.unbindAll()
                if (cam) {
                    val pv = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                    p.bindToLifecycle(owner, if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, pv, analysis)
                }
                camError = ""
            } catch (e: Exception) {
                camError = "Камера телефона не запустилась"
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose { active = false; if (future.isDone) try { future.get().unbindAll() } catch (_: Exception) {} }
    }
    LaunchedEffect(Unit) { // телефон могли перевернуть
        while (true) { view.display?.let { analysis.targetRotation = it.rotation }; delay(500) }
    }

    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.fillMaxHeight().aspectRatio(16f / 10f, true).clip(RoundedCornerShape(26.dp)).background(Panel),
            contentAlignment = Alignment.Center,
        ) {
            if (cam) AndroidView({ preview }, Modifier.fillMaxSize()) else Text("Камера выключена", color = TextDim)
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text("Звонок", fontSize = 30.sp, fontWeight = FontWeight.Light)
            Spacer(Modifier.height(4.dp))
            val problems = listOf(vStatus, aStatus, camError).filter { it.isNotBlank() }.distinct()
            if (problems.isEmpty()) Text("В Zoom или Teams выбери камеру Deck Camera и микрофон CABLE Output", fontSize = 13.sp, lineHeight = 18.sp, color = TextDim)
            problems.forEach { Text(it, fontSize = 13.sp, lineHeight = 18.sp, color = Coral) }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CallKey(if (mic) Icons.Rounded.Mic else Icons.Rounded.MicOff, "Микрофон", mic, Modifier.weight(1f)) { call.mic.value = !mic }
                CallKey(if (cam) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff, "Камера", cam, Modifier.weight(1f)) { call.camera.value = !cam }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CallKey(if (sound) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff, "Звук", sound, Modifier.weight(1f)) { call.sound.value = !sound }
                CallKey(Icons.Rounded.Cameraswitch, "Сменить", false, Modifier.weight(1f)) { front = !front }
            }
            Spacer(Modifier.height(10.dp))
            PillButton("Отключить A34", Modifier.fillMaxWidth(), Coral, Color.Black) { vm.screen.value = Screen.HOME }
        }
    }
}

@Composable
private fun CallKey(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(80.dp).clip(RoundedCornerShape(22.dp)).background(if (on) Ink else Panel).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(26.dp), tint = if (on) Color.Black else Ink)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 13.sp, color = if (on) Color.Black else TextDim, maxLines = 1)
    }
}
