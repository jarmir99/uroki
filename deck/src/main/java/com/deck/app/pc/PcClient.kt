package com.deck.app.pc

import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.deck.app.data.PcConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap

data class PcApp(val id: String, val name: String)
data class FoundPc(val name: String, val host: String, val port: Int)

data class PcState(
    val connected: Boolean = false,
    val name: String = "",
    val volume: Float? = null,
    val muted: Boolean = false,
    val apps: List<PcApp> = emptyList(),
)

/** Связь с программой DeckPC на компьютере: TCP, строки JSON. */
class PcClient(private val scope: CoroutineScope) {
    val state = MutableStateFlow(PcState())
    val icons = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val claude = MutableSharedFlow<String>(extraBufferCapacity = 4)
    /** Компьютер больше не узнаёт этот телефон — нужно подключиться заново */
    val denied = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Текущий адрес компьютера: мог измениться после переподключения */
    @Volatile var host = ""
        private set
    private val requested = ConcurrentHashMap.newKeySet<String>()
    private var job: Job? = null
    @Volatile private var socket: Socket? = null
    private val out = Channel<String>(64, BufferOverflow.DROP_OLDEST)
    private val volume = Channel<Float>(Channel.CONFLATED)

    fun connect(cfg: PcConfig) {
        disconnect()
        if (!cfg.isValid) return
        job = scope.launch(Dispatchers.IO) {
            var host = cfg.host
            while (isActive) {
                try {
                    session(host, cfg)
                } catch (_: DeniedException) {
                    denied.tryEmit(Unit)
                    return@launch
                } catch (_: IOException) {
                } catch (_: org.json.JSONException) {
                }
                state.update { it.copy(connected = false) }
                delay(1500)
                // роутер мог выдать компьютеру другой IP
                discover(1200).firstOrNull { it.name == cfg.name }?.let { host = it.host }
            }
        }
    }

    private class DeniedException : Exception()

    private suspend fun session(host: String, cfg: PcConfig) {
        Socket().use { s ->
            socket = s
            this.host = host
            s.tcpNoDelay = true
            s.connect(InetSocketAddress(host, cfg.port), 4000)
            s.soTimeout = 15_000
            val writer = s.getOutputStream()
            fun write(o: String) = synchronized(writer) { writer.write((o + "\n").toByteArray()); writer.flush() }
            write(JSONObject().put("t", "hello").put("token", cfg.token).toString())
            while (out.tryReceive().isSuccess) Unit // команды, накопленные без связи, не выполняем
            requested.clear()

            fun pump(block: suspend () -> Unit) = scope.launch(Dispatchers.IO) {
                try { while (isActive) block() } catch (_: IOException) { try { s.close() } catch (_: Exception) {} }
            }
            val jobs = listOf(
                pump { write(out.receive()) },
                pump { write("""{"t":"vol","v":${volume.receive()}}"""); delay(40) },
                pump { delay(5000); write("""{"t":"ping"}""") },
            )
            try {
                val r = s.getInputStream().bufferedReader()
                while (true) handle(JSONObject(r.readLine() ?: throw IOException("closed")))
            } finally {
                jobs.forEach { it.cancel() }
            }
        }
    }

    private fun handle(m: JSONObject) {
        when (m.optString("t")) {
            "denied" -> throw DeniedException()
            "welcome" -> state.update { it.copy(connected = true, name = m.optString("name")) }
            "state" -> state.update {
                it.copy(
                    volume = if (m.has("vol")) m.getDouble("vol").toFloat() else null,
                    muted = m.optBoolean("muted"),
                )
            }
            "apps" -> {
                val a = m.getJSONArray("items")
                val list = List(a.length()) { i -> a.getJSONObject(i).let { PcApp(it.getString("id"), it.getString("name")) } }
                state.update { it.copy(apps = list) }
            }
            "icon" -> {
                val png = m.optString("png")
                if (png.isNotEmpty()) {
                    val b = Base64.decode(png, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(b, 0, b.size)?.let { bmp ->
                        icons.update { it + (m.getString("id") to bmp.asImageBitmap()) }
                    }
                }
            }
            "claude" -> claude.tryEmit(m.optString("text"))
        }
    }

    fun disconnect() {
        job?.cancel(); job = null
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        state.value = PcState()
    }

    private fun send(o: JSONObject) { out.trySend(o.toString()) }
    fun setVolume(v: Float) { volume.trySend(v.coerceIn(0f, 1f)) }
    fun toggleMute() = send(JSONObject().put("t", "mute"))
    fun media(k: String) = send(JSONObject().put("t", "media").put("k", k))
    fun launch(id: String) = send(JSONObject().put("t", "launch").put("id", id))
    fun openClaude() = send(JSONObject().put("t", "openclaude"))
    fun requestIcon(id: String) {
        if (id !in icons.value && requested.add(id)) send(JSONObject().put("t", "icon").put("id", id))
    }

    companion object {
        /** Сопряжение по коду с экрана компьютера. null — код не подошёл. */
        suspend fun pair(host: String, port: Int, code: String): PcConfig? = withContext(Dispatchers.IO) {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), 4000)
                s.soTimeout = 8000
                val req = JSONObject().put("t", "pair").put("code", code).put("name", Build.MODEL)
                s.getOutputStream().write((req.toString() + "\n").toByteArray())
                val r: BufferedReader = s.getInputStream().bufferedReader()
                val m = JSONObject(r.readLine() ?: throw IOException("closed"))
                if (m.optString("t") != "paired") return@use null
                val name = JSONObject(r.readLine() ?: "{}").optString("name")
                PcConfig(host, port, m.getString("token"), name)
            }
        }

        suspend fun discover(timeoutMs: Int = 1500): List<FoundPc> = withContext(Dispatchers.IO) {
            val found = LinkedHashMap<String, FoundPc>()
            try {
                DatagramSocket().use { s ->
                    s.broadcast = true
                    val q = "DECK?".toByteArray()
                    s.send(DatagramPacket(q, q.size, InetAddress.getByName("255.255.255.255"), 47800))
                    val end = System.currentTimeMillis() + timeoutMs
                    val buf = ByteArray(1024)
                    while (true) {
                        val left = (end - System.currentTimeMillis()).toInt()
                        if (left <= 0) break
                        s.soTimeout = left
                        val p = DatagramPacket(buf, buf.size)
                        s.receive(p)
                        val o = JSONObject(String(p.data, 0, p.length))
                        val host = p.address.hostAddress ?: continue
                        found[host] = FoundPc(o.getString("deck"), host, o.getInt("port"))
                    }
                }
            } catch (_: SocketTimeoutException) {
            } catch (_: Exception) {
            }
            found.values.toList()
        }
    }
}
