package app.ryvok

import android.app.KeyguardManager
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow

enum class Level(val title: String, val speed: Float, val hint: String) {
    LOW("Низкая", 4.0f, "Только очень сильный рывок"),
    MID("Средняя", 3.0f, "Подходит большинству"),
    HIGH("Высокая", 2.2f, "Сработает и на слабый рывок, но чаще будет ошибаться"),
}

class AdminReceiver : DeviceAdminReceiver()

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Guard.enabled(context)) GuardService.start(context)
    }
}

/** Настройки и общее состояние */
object Guard {
    /** Текущая скорость движения для шкалы на экране */
    val speed = MutableStateFlow(0f)
    /** Режим проверки: рывок засчитывается, но экран не блокируется */
    val testing = MutableStateFlow(false)
    val testHits = MutableStateFlow(0)
    val pausedUntil = MutableStateFlow(0L)
    val history = MutableStateFlow<List<Long>>(emptyList())

    private fun sp(c: Context) = c.getSharedPreferences("guard", Context.MODE_PRIVATE)
    fun enabled(c: Context) = sp(c).getBoolean("on", false)
    fun setEnabled(c: Context, v: Boolean) = sp(c).edit().putBoolean("on", v).apply()
    fun level(c: Context) = Level.entries.firstOrNull { it.name == sp(c).getString("level", "") } ?: Level.MID
    fun setLevel(c: Context, l: Level) = sp(c).edit().putString("level", l.name).apply()

    fun loadHistory(c: Context) {
        history.value = (sp(c).getString("history", "") ?: "").split(",").mapNotNull { it.toLongOrNull() }
    }
    fun addHistory(c: Context, t: Long) {
        loadHistory(c)
        history.value = (listOf(t) + history.value).take(5)
        sp(c).edit().putString("history", history.value.joinToString(",")).commit()
    }

    fun admin(c: Context) = ComponentName(c, AdminReceiver::class.java)
    fun dpm(c: Context) = c.getSystemService(DevicePolicyManager::class.java)!!
    fun canLock(c: Context) = dpm(c).isAdminActive(admin(c))
    fun hasPin(c: Context) = c.getSystemService(KeyguardManager::class.java)!!.isDeviceSecure
}
