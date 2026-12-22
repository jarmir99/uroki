package com.deck.app.printer

import com.deck.app.data.PrinterConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.MqttSecurityException
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import java.util.UUID
import kotlin.concurrent.thread

enum class Conn { NOT_CONFIGURED, CONNECTING, CONNECTED, ERROR }

data class PrinterState(
    val conn: Conn = Conn.NOT_CONFIGURED,
    val error: String? = null,
    val gcodeState: String = "",
    val taskName: String = "",
    val percent: Int = 0,
    val remainingMin: Int = 0,
    val layer: Int = 0,
    val totalLayers: Int = 0,
    val nozzle: Double = 0.0,
    val nozzleTarget: Double = 0.0,
    val bed: Double = 0.0,
    val bedTarget: Double = 0.0,
    val lightOn: Boolean = false,
) {
    val isPrinting get() = gcodeState == "RUNNING" || gcodeState == "PREPARE"
    val isPaused get() = gcodeState == "PAUSE"
    val isActiveJob get() = isPrinting || isPaused
}

/**
 * Связь с Bambu Lab A1 mini по локальной сети (MQTT через TLS, порт 8883).
 * На принтере должен быть включён «LAN Only» + «Developer Mode».
 */
class BambuClient(private val scope: CoroutineScope) {

    private val _state = MutableStateFlow(PrinterState())
    val state: StateFlow<PrinterState> = _state

    @Volatile private var client: MqttClient? = null
    @Volatile private var serial = ""
    private var job: Job? = null

    private val lock = Any()
    private var merged = JSONObject() // A1 присылает только изменившиеся поля — собираем полную картину

    fun connect(cfg: PrinterConfig) {
        disconnect()
        if (!cfg.isValid) {
            _state.value = PrinterState(conn = Conn.NOT_CONFIGURED)
            return
        }
        serial = cfg.serial
        _state.value = PrinterState(conn = Conn.CONNECTING)

        job = scope.launch(Dispatchers.IO) {
            while (isActive) {
                var c: MqttClient? = null
                try {
                    c = MqttClient(
                        "ssl://${cfg.ip}:8883",
                        "deck-" + UUID.randomUUID().toString().take(8),
                        MemoryPersistence(),
                    )
                    val opts = MqttConnectOptions().apply {
                        userName = "bblp"
                        password = cfg.code.toCharArray()
                        socketFactory = Tls.trustAll().socketFactory
                        isHttpsHostnameVerificationEnabled = false
                        isCleanSession = true
                        connectionTimeout = 10
                        keepAliveInterval = 30
                        isAutomaticReconnect = true
                    }
                    val mc = c
                    mc.setCallback(object : MqttCallbackExtended {
                        override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                            if (reconnect) subscribeAndPush(mc)
                            _state.update { it.copy(conn = Conn.CONNECTED, error = null) }
                        }

                        override fun connectionLost(cause: Throwable?) {
                            _state.update { it.copy(conn = Conn.CONNECTING, error = "Связь потеряна, переподключаюсь…") }
                        }

                        override fun messageArrived(topic: String?, message: MqttMessage) {
                            handle(message.payload)
                        }

                        override fun deliveryComplete(token: IMqttDeliveryToken?) {}
                    })
                    mc.connect(opts)
                    client = mc
                    subscribeAndPush(mc)
                    _state.update { it.copy(conn = Conn.CONNECTED, error = null) }
                    return@launch
                } catch (e: Exception) {
                    try { c?.close() } catch (_: Exception) {}
                    _state.update { it.copy(conn = Conn.ERROR, error = describe(e)) }
                    delay(5000)
                }
            }
        }
    }

    fun disconnect() {
        job?.cancel()
        job = null
        val c = client
        client = null
        synchronized(lock) { merged = JSONObject() }
        if (c != null) {
            thread(isDaemon = true) {
                try { c.disconnect(1000) } catch (_: Exception) {}
                try { c.close() } catch (_: Exception) {}
            }
        }
    }

    fun pause() = printCommand("pause")
    fun resume() = printCommand("resume")
    fun stop() = printCommand("stop")

    fun setLight(on: Boolean) {
        val sys = JSONObject()
            .put("sequence_id", "0")
            .put("command", "ledctrl")
            .put("led_node", "chamber_light")
            .put("led_mode", if (on) "on" else "off")
            .put("led_on_time", 500)
            .put("led_off_time", 500)
            .put("loop_times", 0)
            .put("interval_time", 0)
        publish(JSONObject().put("system", sys))
        _state.update { it.copy(lightOn = on) }
    }

    fun requestFullStatus() {
        client?.let { c -> scope.launch(Dispatchers.IO) { pushAll(c) } }
    }

    // ---------------------------------------------------------------------

    private fun printCommand(cmd: String) {
        publish(JSONObject().put("print", JSONObject().put("sequence_id", "0").put("command", cmd).put("param", "")))
    }

    private fun publish(obj: JSONObject) {
        val c = client ?: return
        scope.launch(Dispatchers.IO) { send(c, obj) }
    }

    private fun send(c: MqttClient, obj: JSONObject) {
        try {
            if (c.isConnected) {
                c.publish("device/$serial/request", MqttMessage(obj.toString().toByteArray()).apply { qos = 0 })
            }
        } catch (_: Exception) {
        }
    }

    private fun subscribeAndPush(c: MqttClient) {
        try {
            c.subscribe("device/$serial/report", 0)
        } catch (_: Exception) {
        }
        pushAll(c)
    }

    private fun pushAll(c: MqttClient) {
        send(c, JSONObject().put("pushing", JSONObject().put("sequence_id", "0").put("command", "pushall")))
    }

    private fun handle(bytes: ByteArray) {
        val root = try { JSONObject(String(bytes)) } catch (e: Exception) { return }
        val p = root.optJSONObject("print") ?: return
        synchronized(lock) {
            val keys = p.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                merged.put(k, p.get(k))
            }
            val m = merged
            var light = _state.value.lightOn
            m.optJSONArray("lights_report")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    if (o.optString("node") == "chamber_light") light = o.optString("mode") == "on"
                }
            }
            _state.update {
                it.copy(
                    conn = Conn.CONNECTED,
                    error = null,
                    gcodeState = m.optString("gcode_state", it.gcodeState),
                    taskName = m.optString("subtask_name", it.taskName),
                    percent = m.optInt("mc_percent", it.percent),
                    remainingMin = m.optInt("mc_remaining_time", it.remainingMin),
                    layer = m.optInt("layer_num", it.layer),
                    totalLayers = m.optInt("total_layer_num", it.totalLayers),
                    nozzle = m.optDouble("nozzle_temper", it.nozzle),
                    nozzleTarget = m.optDouble("nozzle_target_temper", it.nozzleTarget),
                    bed = m.optDouble("bed_temper", it.bed),
                    bedTarget = m.optDouble("bed_target_temper", it.bedTarget),
                    lightOn = light,
                )
            }
        }
    }

    private fun describe(e: Exception): String = when {
        e is MqttSecurityException -> "Неверный код доступа (Access Code)"
        e is MqttException && e.reasonCode == MqttException.REASON_CODE_SERVER_CONNECT_ERROR.toInt() ->
            "Принтер не отвечает по этому IP. Проверь IP и что включён LAN Only + Developer Mode"
        else -> e.message ?: e.javaClass.simpleName
    }
}
