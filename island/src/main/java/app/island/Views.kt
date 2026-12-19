package app.island

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import kotlin.math.abs
import kotlin.math.sin

/** Пляшущие столбики, как на iPhone, пока играет музыка */
class EqView(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val phases = floatArrayOf(0f, 1.7f, 3.1f, 4.4f)
    var color: Int = Color.WHITE
        set(v) { field = v; p.color = v; invalidate() }
    var playing = false
        set(v) { field = v; invalidate() }

    override fun onDraw(cv: Canvas) {
        val n = 4
        val gap = width / (n * 3f)
        val bw = (width - gap * (n - 1)) / n
        val t = SystemClock.uptimeMillis() / 1000f
        for (i in 0 until n) {
            val k = if (playing) 0.3f + 0.7f * abs(sin(t * (4.5f + i * 1.3f) + phases[i])) else 0.22f
            val bh = height * k
            val x = i * (bw + gap)
            val top = (height - bh) / 2f
            cv.drawRoundRect(x, top, x + bw, top + bh, bw / 2f, bw / 2f, p)
        }
        if (playing && isShown) postInvalidateOnAnimation()
    }
}

/** Полоска прогресса трека */
class ProgressLine(c: Context) : View(c) {
    private val bgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF }
    private val fgP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    var fraction = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    override fun onDraw(cv: Canvas) {
        val r = height / 2f
        cv.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), r, r, bgP)
        if (fraction > 0f) cv.drawRoundRect(0f, 0f, width * fraction, height.toFloat(), r, r, fgP)
    }
}

/** Батарейка как на iPhone: тусклый корпус и яркая заливка того же цвета */
class BatteryView(c: Context) : View(c) {
    private val s = resources.displayMetrics.density
    private val body = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    var level = 0.5f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    var color: Int = 0xFF30D158.toInt()
        set(v) { field = v; invalidate() }

    override fun onDraw(cv: Canvas) {
        val dim = (color and 0x00FFFFFF) or 0x59000000
        body.color = dim
        fill.color = color
        val nw = 2.2f * s
        val bodyR = width - nw - 0.8f * s
        val h = height.toFloat()
        val r = h * 0.32f
        cv.drawRoundRect(0f, 0f, bodyR, h, r, r, body)
        val fw = bodyR * level
        if (fw > 0) {
            cv.save()
            cv.clipRect(0f, 0f, fw, h)
            cv.drawRoundRect(0f, 0f, bodyR, h, r, r, fill)
            cv.restore()
        }
        cv.drawRoundRect(bodyR + 0.8f * s, h * 0.33f, width.toFloat(), h * 0.67f, s, s, body)
    }
}
