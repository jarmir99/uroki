package com.deck.app.printer

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.net.ssl.SSLSocket

sealed interface CamEvent {
    class Frame(val image: ImageBitmap) : CamEvent
    class Error(val message: String) : CamEvent
}

/**
 * Камера A1 / A1 mini / P1: поток JPEG-кадров по TLS на порту 6000.
 * Перед кадрами отправляется 80-байтный пакет авторизации (bblp + код доступа).
 */
object BambuCamera {

    fun frames(ip: String, accessCode: String): Flow<CamEvent> = flow {
        while (true) {
            currentCoroutineContext().ensureActive()
            var socket: Socket? = null
            try {
                val plain = Socket()
                plain.connect(InetSocketAddress(ip, 6000), 5000)
                val ssl = Tls.trustAll().socketFactory.createSocket(plain, ip, 6000, true) as SSLSocket
                socket = ssl
                ssl.soTimeout = 10_000
                ssl.startHandshake()

                val auth = ByteBuffer.allocate(80).order(ByteOrder.LITTLE_ENDIAN)
                auth.putInt(0x40)
                auth.putInt(0x3000)
                auth.putInt(0)
                auth.putInt(0)
                auth.put(pad("bblp", 32))
                auth.put(pad(accessCode, 32))
                ssl.outputStream.write(auth.array())
                ssl.outputStream.flush()

                val input = DataInputStream(BufferedInputStream(ssl.inputStream))
                val header = ByteArray(16)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    input.readFully(header)
                    val size = ByteBuffer.wrap(header, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
                    if (size <= 0 || size > 8_000_000) throw IOException("неверный кадр")
                    val buf = ByteArray(size)
                    input.readFully(buf)
                    val bmp = BitmapFactory.decodeByteArray(buf, 0, size) ?: continue
                    emit(CamEvent.Frame(bmp.asImageBitmap()))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emit(CamEvent.Error("Камера недоступна: ${e.message ?: e.javaClass.simpleName}"))
            } finally {
                try { socket?.close() } catch (_: Exception) {}
            }
            delay(3000)
        }
    }.flowOn(Dispatchers.IO)

    private fun pad(s: String, len: Int): ByteArray {
        val out = ByteArray(len)
        val b = s.toByteArray(Charsets.US_ASCII)
        System.arraycopy(b, 0, out, 0, minOf(b.size, len))
        return out
    }
}
