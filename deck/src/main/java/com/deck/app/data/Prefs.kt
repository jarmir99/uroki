package com.deck.app.data

import android.content.Context
import com.deck.app.ui.ClockStyle
import com.deck.app.ui.Look
import com.deck.app.ui.Palette
import com.deck.app.ui.TileStyle
import org.json.JSONArray

data class PrinterConfig(val ip: String = "", val serial: String = "", val code: String = "") {
    val isValid: Boolean get() = ip.isNotBlank() && serial.isNotBlank() && code.isNotBlank()
}

data class PcConfig(val host: String = "", val port: Int = 47801, val token: String = "", val name: String = "") {
    val isValid: Boolean get() = host.isNotBlank() && token.isNotBlank()
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("deck2", Context.MODE_PRIVATE)
    private fun str(k: String) = sp.getString(k, "") ?: ""

    /** Плитки: id программ на ПК в порядке добавления */
    var tiles: List<String>
        get() = try {
            JSONArray(str("tiles").ifBlank { "[]" }).let { a -> List(a.length()) { a.getString(it) } }
        } catch (_: Exception) { emptyList() }
        set(v) = sp.edit().putString("tiles", JSONArray(v).toString()).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean("keep_screen_on", true)
        set(v) = sp.edit().putBoolean("keep_screen_on", v).apply()

    var look: Look
        get() = Look(
            Palette.entries.firstOrNull { it.name == str("look_palette") } ?: Palette.NIGHT,
            ClockStyle.entries.firstOrNull { it.name == str("look_clock") } ?: ClockStyle.THIN,
            TileStyle.entries.firstOrNull { it.name == str("look_tiles") } ?: TileStyle.CARDS,
            sp.getBoolean("look_snow", true),
        )
        set(l) = sp.edit().putString("look_palette", l.palette.name).putString("look_clock", l.clock.name)
            .putString("look_tiles", l.tiles.name).putBoolean("look_snow", l.snow).apply()

    var claudeSound: Boolean
        get() = sp.getBoolean("claude_sound", true)
        set(v) = sp.edit().putBoolean("claude_sound", v).apply()

    var pc: PcConfig
        get() = PcConfig(str("pc_host"), sp.getInt("pc_port", 47801), str("pc_token"), str("pc_name"))
        set(c) = sp.edit().putString("pc_host", c.host).putInt("pc_port", c.port)
            .putString("pc_token", c.token).putString("pc_name", c.name).apply()

    var printer: PrinterConfig
        get() = PrinterConfig(str("printer_ip"), str("printer_serial"), str("printer_code"))
        set(c) = sp.edit().putString("printer_ip", c.ip).putString("printer_serial", c.serial)
            .putString("printer_code", c.code).apply()
}
