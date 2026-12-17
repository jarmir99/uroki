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

/** Значок батарейки */
class BatteryView(c: Context) : View(c) {
    private val s = resources.displayMetrics.density
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.4f * s; color = 0x99FFFFFF.toInt()
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF34C759.toInt() }
    private val nub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt() }
    var level = 0.5f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }

    override fun onDraw(cv: Canvas) {
        val nw = 2f * s
        val bodyR = width - nw - s
        val h = height.toFloat()
        cv.drawRoundRect(s / 2, s / 2, bodyR, h - s / 2, 3.5f * s, 3.5f * s, stroke)
        val pad = 2.3f * s
        val fw = (bodyR - pad - pad) * level
        if (fw > 0) cv.drawRoundRect(pad, pad, pad + fw, h - pad, 2f * s, 2f * s, fill)
        cv.drawRoundRect(bodyR + s * 0.6f, h * 0.32f, width.toFloat(), h * 0.68f, s, s, nub)
    }
}
