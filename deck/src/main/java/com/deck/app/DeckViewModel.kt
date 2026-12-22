package com.deck.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deck.app.data.AppEntry
import com.deck.app.data.AppRepository
import com.deck.app.data.Prefs
import com.deck.app.data.PrinterConfig
import com.deck.app.printer.BambuClient
import com.deck.app.ui.Tab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DeckViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = Prefs(app)

    val tab = MutableStateFlow(Tab.HOME)
    val apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val favorites = MutableStateFlow(prefs.favorites)
    val keepScreenOn = MutableStateFlow(prefs.keepScreenOn)
    val printerConfig = MutableStateFlow(prefs.printer())
    val printer = BambuClient(viewModelScope)

    private var appsJob: Job? = null

    init {
        printer.connect(printerConfig.value)
        reloadApps()
    }

    fun reloadApps() {
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            apps.value = withContext(Dispatchers.IO) { AppRepository.load(getApplication<Application>()) }
        }
    }

    /** @return true если приложение добавлено в избранное, false если убрано */
    fun toggleFavorite(pkg: String): Boolean {
        val set = favorites.value.toMutableSet()
        val added = set.add(pkg)
        if (!added) set.remove(pkg)
        favorites.value = set
        prefs.favorites = set
        return added
    }

    fun savePrinter(c: PrinterConfig) {
        val clean = PrinterConfig(c.ip.trim(), c.serial.trim().uppercase(), c.code.trim())
        prefs.savePrinter(clean)
        printerConfig.value = clean
        printer.connect(clean)
    }

    fun setKeepScreenOn(v: Boolean) {
        keepScreenOn.value = v
        prefs.keepScreenOn = v
    }

    override fun onCleared() {
        printer.disconnect()
    }
}
