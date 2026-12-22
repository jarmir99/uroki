package com.deck.app.call

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import android.os.Process
import androidx.camera.core.ImageProxy
import com.deck.app.data.PcConfig
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** Один звонок: камера и микрофон телефона уходят на ПК, звук ПК приходит в телефон. */
class CallSession(private val context: Context, private val pc: PcConfig, private val host: String) {
    val mic = MutableStateFlow(true)
    val camera = MutableStateFlow(true)
    val sound = MutableStateFlow(true)
    val audioStatus = MutableStateFlow("Подключаю звук…")
    val videoStatus = MutableStateFlow("Подключаю камеру…")

    @Volatile private var running = true
    private val sockets = java.util.Collections.synchronizedList(mutableListOf<Socket>())
    private val frame = AtomicReference<ByteArray?>(null)
    private val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    fun start() {
        am.mode = AudioManager.MODE_IN_COMMUNICATION
        speakerOn()
        loop("video", videoStatus) { video(it) }
        loop("audio", audioStatus) { audio(it) }
    }

    fun stop() {
        running = false
        synchronized(sockets) { sockets.forEach { close(it) } }
        if (Build.VERSION.SDK_INT >= 31) am.clearCommunicationDevice()
        else @Suppress("DEPRECATION") { am.isSpeakerphoneOn = false }
        am.mode = AudioManager.MODE_NORMAL
    }

    /** Громкая связь, если не подключены наушники */
    private fun speakerOn() {
        if (Build.VERSION.SDK_INT >= 31) {
            val d = am.availableCommunicationDevices
            val external = d.any { it.type != AudioDeviceInfo.TYPE_BUILTIN_EARPIECE && it.type != AudioDeviceInfo.TYPE_BUILTIN_SPEAKER && it.type != AudioDeviceInfo.TYPE_TELEPHONY }
            if (!external) d.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { am.setCommunicationDevice(it) }
        } else @Suppress("DEPRECATION") { am.isSpeakerphoneOn = !am.isWiredHeadsetOn && !am.isBluetoothScoOn }
    }

    private fun close(s: Socket) { try { s.close() } catch (_: Exception) {} }

    private fun loop(kind: String, status: MutableStateFlow<String>, body: (Socket) -> Unit) = thread(name = "call-$kind") {
        while (running) {
            val s = Socket()
            sockets.add(s)
            try {
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(host, pc.port), 4000)
                val hello = JSONObject().put("t", "hello").put("token", pc.token).put("media", kind)
                s.getOutputStream().write((hello.toString() + "\n").toByteArray())
                val m = JSONObject(readLine(s))
                if (m.optString("t") != "ready") throw IOException("denied")
                status.value = m.optString("problem")
                body(s)
            } catch (_: Exception) {
            } finally {
                close(s)
                sockets.remove(s)
            }
            if (running) {
                status.value = "Нет связи с компьютером"
                Thread.sleep(1500)
            }
        }
    }

    // по одному байту: сразу за строкой идут двоичные данные
    private fun readLine(s: Socket): String {
        s.soTimeout = 8000
        val o = ByteArrayOutputStream()
        while (true) {
            val b = s.getInputStream().read()
            if (b < 0) throw IOException("closed")
            if (b == '\n'.code) break
            o.write(b)
        }
        s.soTimeout = 0
        return o.toString("UTF-8")
    }

    private fun send(s: Socket, d: ByteArray, n: Int = d.size) {
        val p = ByteArray(n + 4)
        for (i in 0..3) p[i] = (n shr (8 * i)).toByte()
        System.arraycopy(d, 0, p, 4, n)
        s.getOutputStream().write(p)
    }

    // ---------------- видео ----------------

    /** Вызывается камерой для каждого кадра */
    fun onFrame(img: ImageProxy) {
        img.use { if (running && camera.value && frame.get() == null) frame.set(jpeg(it)) }
    }

    private fun video(s: Socket) {
        var last = 0L
        while (running) {
            val f = if (camera.value) frame.getAndSet(null) else { frame.set(null); null }
            val now = System.currentTimeMillis()
            if (f != null) { send(s, f); last = now }
            else {
                if (now - last > 2000) { send(s, ByteArray(0)); last = now }
                Thread.sleep(4)
            }
        }
    }

    private var nv21 = ByteArray(0)

    private fun jpeg(img: ImageProxy): ByteArray {
        val w = img.width
        val h = img.height
        if (nv21.size != w * h * 3 / 2) nv21 = ByteArray(w * h * 3 / 2)
        val y = img.planes[0]
        for (r in 0 until h) { y.buffer.position(r * y.rowStride); y.buffer.get(nv21, r * w, w) }
        val u = img.planes[1]
        val v = img.planes[2]
        val rowV = ByteArray(v.rowStride)
        val rowU = ByteArray(u.rowStride)
        var o = w * h
        for (r in 0 until h / 2) {
            v.buffer.position(r * v.rowStride); v.buffer.get(rowV, 0, minOf(v.buffer.remaining(), rowV.size))
            u.buffer.position(r * u.rowStride); u.buffer.get(rowU, 0, minOf(u.buffer.remaining(), rowU.size))
            for (c in 0 until w / 2) {
                nv21[o++] = rowV[c * v.pixelStride]
                nv21[o++] = rowU[c * u.pixelStride]
            }
        }
        val out = ByteArrayOutputStream(150_000)
        YuvImage(nv21, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), 80, out)
        return out.toByteArray()
    }

    // ---------------- звук ----------------

    @SuppressLint("MissingPermission") // разрешение запрашивает экран звонка
    private fun audio(s: Socket) {
        val fmt = AudioFormat.ENCODING_PCM_16BIT
        val rec = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 48000, AudioFormat.CHANNEL_IN_MONO, fmt,
            maxOf(AudioRecord.getMinBufferSize(48000, AudioFormat.CHANNEL_IN_MONO, fmt), 7680))
        val aec = if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true } else null
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(48000).setEncoding(fmt).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_MONO, fmt), 7680))
            .build()
        val player = thread(name = "call-play") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            try {
                track.play()
                val inp = DataInputStream(s.getInputStream())
                val head = ByteArray(4)
                while (running) {
                    inp.readFully(head)
                    var n = 0
                    for (i in 0..3) n = n or ((head[i].toInt() and 255) shl (8 * i))
                    if (n < 0 || n > 1_000_000) throw IOException("bad frame")
                    val d = ByteArray(n)
                    inp.readFully(d)
                    if (!sound.value || inp.available() > 24_000) continue // отстали больше чем на 250 мс: пропускаем
                    track.write(d, 0, n)
                }
            } catch (_: Exception) {
                close(s)
            }
        }
        try {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            rec.startRecording()
            val b = ByteArray(1920) // 20 мс
            while (running) {
                val n = rec.read(b, 0, b.size)
                if (n < 0) throw IOException("mic $n")
                if (!mic.value) b.fill(0)
                send(s, b, n)
            }
        } finally {
            close(s)
            player.join(1000)
            aec?.release()
            rec.release()
            track.release()
        }
    }
}
