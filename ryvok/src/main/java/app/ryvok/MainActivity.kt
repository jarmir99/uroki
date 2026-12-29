package app.ryvok

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Blue = Color(0xFF3D5AFE)
private val Green = Color(0xFF2EAD5B)

class MainActivity : ComponentActivity() {
    private var tick by mutableIntStateOf(0) // перечитать разрешения после возврата в приложение
    private var turnOnAfterAdmin = false

    private val askAdmin = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (turnOnAfterAdmin && Guard.canLock(this)) turnOn()
        turnOnAfterAdmin = false
        tick++
    }
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Guard.loadHistory(this)
        if (Guard.enabled(this)) GuardService.start(this)
        setContent { App() }
    }

    override fun onResume() { super.onResume(); tick++ }
    // сразу при выходе с экрана: onStop система может задержать на несколько секунд
    override fun onPause() { super.onPause(); Guard.testing.value = false }

    private fun requestAdmin() = askAdmin.launch(
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, Guard.admin(this))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Нужно только для того, чтобы заблокировать экран при рывке."))

    private fun turnOn() {
        Guard.setEnabled(this, true)
        GuardService.start(this)
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun toggle(on: Boolean) {
        if (!on) { Guard.testing.value = false; Guard.setEnabled(this, false); GuardService.stop(this) }
        else if (Guard.canLock(this)) turnOn()
        else { turnOnAfterAdmin = true; requestAdmin() }
        tick++
    }

    private fun open(i: Intent) = try { startActivity(i) } catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }

    @SuppressLint("BatteryLife")
    @Composable
    private fun App() {
        val dark = isSystemInDarkTheme()
        val ink = if (dark) Color(0xFFF2F2F4) else Color(0xFF15161A)
        MaterialTheme(if (dark) darkColorScheme(primary = Blue, onPrimary = Color.White) else lightColorScheme(primary = Blue)) {
            CompositionLocalProvider(LocalContentColor provides ink) {
                val state = remember(tick) {
                    val pm = getSystemService(PowerManager::class.java)
                    listOf(Guard.enabled(this), Guard.canLock(this), Guard.hasPin(this), pm.isIgnoringBatteryOptimizations(packageName))
                }
                val (saved, canLock, hasPin, battery) = state
                val on = saved && canLock
                val paused by Guard.pausedUntil.collectAsState()
                var level by remember { mutableStateOf(Guard.level(this)) }
                val history by Guard.history.collectAsState()

                Column(
                    Modifier.fillMaxSize().background(if (dark) Color.Black else Color(0xFFF4F5F7)).safeDrawingPadding()
                        .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Рывок", Modifier.padding(start = 8.dp, top = 40.dp, bottom = 12.dp), fontSize = 36.sp, fontWeight = FontWeight.SemiBold)

                    Card {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (!on) "Защита выключена" else if (paused > 0) "Защита на паузе" else "Защита включена",
                                    fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                                Dim("Если телефон вырвут из рук, экран сразу заблокируется")
                            }
                            Switch(on, ::toggle, Modifier.padding(start = 12.dp))
                        }
                        if (on && paused > 0) Button("Снять с паузы") { GuardService.start(this@MainActivity, GuardService.RESUME) }
                    }

                    if (!hasPin) Card {
                        Text("Нет PIN-кода", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Dim("Без PIN-кода или пароля экран просто погаснет, и телефон сможет открыть кто угодно.")
                        Button("Поставить PIN-код") { open(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD)) }
                    }
                    if (on && !battery) Card {
                        Text("Samsung может усыпить защиту", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Dim("Разреши приложению работать в фоне, иначе через время оно перестанет следить.")
                        Button("Разрешить") {
                            open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
                        }
                    }

                    Card {
                        Text("Чувствительность", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LocalContentColor.current.copy(alpha = .07f)).padding(4.dp)) {
                            for (l in Level.entries) {
                                val sel = l == level
                                Box(
                                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (sel) Blue else Color.Transparent)
                                        .clickable {
                                            level = l
                                            Guard.setLevel(this@MainActivity, l)
                                            if (on) GuardService.start(this@MainActivity)
                                        }.padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) { Text(l.title, fontSize = 15.sp, color = if (sel) Color.White else LocalContentColor.current) }
                            }
                        }
                        Dim(level.hint)
                    }

                    if (on && paused == 0L) TestCard(level)

                    if (history.isNotEmpty()) Card {
                        Text("Последние блокировки", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        val f = SimpleDateFormat("d MMMM, HH:mm", Locale.forLanguageTag("ru"))
                        for (t in history) Dim(f.format(Date(t)))
                    }

                    if (canLock && !on) Card {
                        Text("Перед удалением приложения", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Dim("Сначала забери у него право блокировать экран, иначе Android не даст его удалить.")
                        Button("Забрать право") {
                            Guard.dpm(this@MainActivity).removeActiveAdmin(Guard.admin(this@MainActivity))
                            window.decorView.postDelayed({ tick++ }, 500)
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun TestCard(level: Level) {
    val testing by Guard.testing.collectAsState()
    Card {
        Text("Проверка", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        if (!testing) {
            Dim("Дёргай телефон сам и смотри, сработает ли защита. Экран при этом не блокируется.")
            Button("Начать проверку") { Guard.testHits.value = 0; Guard.testing.value = true }
        } else {
            TestMeter(level)
            Button("Закончить проверку") { Guard.testing.value = false }
        }
    }
}

/** Отдельно, чтобы экран обновлялся вместе с датчиком только во время проверки */
@Composable
private fun TestMeter(level: Level) {
    val hits by Guard.testHits.collectAsState()
    val speed by Guard.speed.collectAsState()
    var best by remember(level) { mutableStateOf(0f) }
    // самый пик датчик может проскочить между кадрами, поэтому при срабатывании ставим не меньше порога
    best = maxOf(best, speed, if (hits > 0) level.speed else 0f)
    val bar by animateFloatAsState((speed / level.speed).coerceIn(0f, 1f), label = "bar")
    Box(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).background(LocalContentColor.current.copy(alpha = .1f))) {
        Box(Modifier.fillMaxWidth(bar).fillMaxHeight().clip(RoundedCornerShape(7.dp)).background(if (bar > .95f) Green else Blue))
    }
    Text(if (hits > 0) "Сработало раз: $hits" else "Пока не сработало", fontSize = 17.sp, color = if (hits > 0) Green else LocalContentColor.current)
    Dim("Самый сильный рывок: ${(best / level.speed * 100).toInt()}% от нужного. Держи телефон крепко, над кроватью или диваном.")
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(if (isSystemInDarkTheme()) Color(0xFF17181B) else Color.White).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp), content = content,
)

@Composable
private fun Dim(text: String) = Text(text, fontSize = 14.sp, lineHeight = 20.sp, color = LocalContentColor.current.copy(alpha = .65f))

@Composable
private fun Button(text: String, onClick: () -> Unit) = Box(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Blue.copy(alpha = if (isSystemInDarkTheme()) .35f else .12f))
        .clickable(onClick = onClick).padding(14.dp),
    contentAlignment = Alignment.Center,
) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (isSystemInDarkTheme()) Color.White else Blue) }
