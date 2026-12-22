package com.deck.app.data

import android.content.Context

data class PrinterConfig(val ip: String = "", val serial: String = "", val code: String = "") {
    val isValid: Boolean get() = ip.isNotBlank() && serial.isNotBlank() && code.isNotBlank()
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("deck", Context.MODE_PRIVATE)

    var favorites: Set<String>
        get() = sp.getStringSet("favorites", emptySet())?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet("favorites", value).apply()

    var keepScreenOn: Boolean
        get() = sp.getBoolean("keep_screen_on", true)
        set(value) = sp.edit().putBoolean("keep_screen_on", value).apply()

    fun printer() = PrinterConfig(
        ip = sp.getString("printer_ip", "") ?: "",
        serial = sp.getString("printer_serial", "") ?: "",
        code = sp.getString("printer_code", "") ?: "",
    )

    fun savePrinter(c: PrinterConfig) {
        sp.edit()
            .putString("printer_ip", c.ip)
            .putString("printer_serial", c.serial)
            .putString("printer_code", c.code)
            .apply()
    }
}
