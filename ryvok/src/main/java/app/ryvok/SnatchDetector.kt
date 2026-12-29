package app.ryvok

import kotlin.math.sqrt

/**
 * Отличает «вырвали из рук» от обычных движений.
 *
 * Считает, какую скорость телефон набрал за последние 0,3 с. При рывке его долго
 * тянут в одну сторону, и скорость большая. Стук и тряска дают сильное ускорение,
 * но в разные стороны, поэтому в сумме почти ноль. Свободное падение отсеиваем
 * отдельно: в нём датчик показывает почти ноль.
 */
class SnatchDetector(var threshold: Float) {
    private class Sample(val t: Long, val x: Float, val y: Float, val z: Float, val dt: Float)

    private val window = ArrayDeque<Sample>()
    private var last = 0L
    private var fallSince = 0L
    private var quietUntil = 0L

    /** Скорость последнего движения, м/с */
    var speed = 0f
        private set

    /** Показания обычного акселерометра (с гравитацией): нужны, чтобы узнать падение */
    fun raw(tMs: Long, x: Float, y: Float, z: Float) {
        if (len(x, y, z) < 3.5f) {
            if (fallSince == 0L) fallSince = tMs
            if (tMs - fallSince >= 80) { quietUntil = tMs + 700; window.clear() }
        } else fallSince = 0L
    }

    /** Ускорение без гравитации. true — телефон вырвали. */
    fun add(tMs: Long, x: Float, y: Float, z: Float): Boolean {
        val dt = if (last == 0L) 0f else ((tMs - last) / 1000f).coerceIn(0f, .06f)
        last = tMs
        if (tMs < quietUntil) { speed = 0f; return false }
        window.addLast(Sample(tMs, x, y, z, dt))
        while (tMs - window.first().t > WINDOW) window.removeFirst()

        var vx = 0f; var vy = 0f; var vz = 0f; var path = 0f; var pull = 0f
        for (s in window) {
            vx += s.x * s.dt; vy += s.y * s.dt; vz += s.z * s.dt
            val a = len(s.x, s.y, s.z)
            path += a * s.dt
            if (a > 5) pull += s.dt
        }
        speed = len(vx, vy, vz)
        // доля движения в одну сторону: у рывка близка к 1, у тряски маленькая
        // и тянуть должны хотя бы 0,1 с: удар о стол намного короче
        if (speed < threshold || speed / path < .7f || pull < .095f) return false
        window.clear()
        quietUntil = tMs + 1500
        return true
    }

    fun reset() { window.clear(); last = 0; fallSince = 0; speed = 0f }

    private fun len(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)

    companion object { const val WINDOW = 300L }
}
