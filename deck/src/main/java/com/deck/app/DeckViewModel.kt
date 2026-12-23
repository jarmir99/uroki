package com.deck.app

import android.app.Application
import android.content.Context
import android.media.RingtoneManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deck.app.data.PcConfig
import com.deck.app.data.Prefs
import com.deck.app.data.PrinterConfig
import com.deck.app.pc.PcClient
import com.deck.app.printer.BambuClient
import com.deck.app.ui.Look
import com.deck.app.ui.Screen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class DeckViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = Prefs(app)

    val screen = MutableStateFlow(Screen.HOME)
    val tiles = MutableStateFlow(prefs.tiles)
    val keepScreenOn = MutableStateFlow(prefs.keepScreenOn)
    val look = MutableStateFlow(prefs.look)
    val claudeSound = MutableStateFlow(prefs.claudeSound)
    val pcConfig = MutableStateFlow(prefs.pc)
    val printerConfig = MutableStateFlow(prefs.printer)
    /** Текст последнего ответа; null — оповещения нет */
    val claudeAlert = MutableStateFlow<String?>(null)

    val pc = PcClient(viewModelScope)
    val printer = BambuClient(viewModelScope)

    init {
        pc.connect(pcConfig.value)
        printer.connect(printerConfig.value)
        viewModelScope.launch {
            pc.claude.collect { text ->
                claudeAlert.value = text
                if (claudeSound.value) signal()
            }
        }
        viewModelScope.launch { pc.denied.collect { savePc(PcConfig()) } }
    }

    private fun signal() {
        val ctx = getApplication<Application>()
        try {
            RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        } catch (_: Exception) {
        }
        @Suppress("DEPRECATION")
        (ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
            ?.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun toggleTile(id: String) {
        val t = tiles.value
        tiles.value = if (id in t) t - id else t + id
        prefs.tiles = tiles.value
    }

    fun savePc(c: PcConfig) {
        prefs.pc = c
        pcConfig.value = c
        pc.connect(c)
        screen.value = Screen.HOME
    }

    fun savePrinter(c: PrinterConfig) {
        val clean = PrinterConfig(c.ip.trim(), c.serial.trim().uppercase(), c.code.trim())
        prefs.printer = clean
        printerConfig.value = clean
        printer.connect(clean)
    }

    fun setKeepScreenOn(v: Boolean) { keepScreenOn.value = v; prefs.keepScreenOn = v }
    fun setLook(l: Look) { look.value = l; prefs.look = l }
    fun setClaudeSound(v: Boolean) { claudeSound.value = v; prefs.claudeSound = v }

    override fun onCleared() {
        pc.disconnect()
        printer.disconnect()
    }
}
