package app.ryvok

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

/** Модельные движения: ускорение в м/с², шаг 20 мс */
class SnatchDetectorTest {
    private fun hits(level: Level, seconds: Double, raw: (Double) -> Float = { 9.8f }, a: (Double) -> Float): Int {
        val d = SnatchDetector(level.speed)
        var n = 0
        for (i in 0..(seconds * 50).toInt()) {
            val t = i / 50.0
            d.raw(1000L + i * 20, 0f, 0f, raw(t))
            if (d.add(1000L + i * 20, a(t), a(t) * .1f, 0f)) n++
        }
        return n
    }
    // толчок: разгон за len секунд, потом торможение
    private fun pull(peak: Double, len: Double) = { t: Double ->
        val u = t - .5
        (if (u in 0.0..len) peak * sin(PI * u / len) else if (u > len && u < 3 * len) -peak / 2 * sin(PI * (u - len) / (2 * len)) else 0.0).toFloat()
    }

    @Test fun strongSnatch() { for (l in Level.entries) assertEquals(l.name, 1, hits(l, 2.0, a = pull(35.0, .22))) }
    @Test fun normalSnatch() {
        assertEquals(1, hits(Level.MID, 2.0, a = pull(26.0, .22)))
        assertEquals(0, hits(Level.LOW, 2.0, a = pull(26.0, .22)))
    }
    @Test fun raiseToEar() { for (l in Level.entries) assertEquals(l.name, 0, hits(l, 2.0, a = pull(6.0, .35))) }
    @Test fun knock() { for (l in Level.entries) assertEquals(l.name, 0, hits(l, 2.0) { if (it in .5..0.54) 60f else if (it in .54..0.58) -50f else 0f }) }
    @Test fun shake() { for (l in Level.entries) assertEquals(l.name, 0, hits(l, 3.0) { (25 * sin(2 * PI * 5 * it)).toFloat() }) }
    @Test fun running() { for (l in Level.entries) assertEquals(l.name, 0, hits(l, 5.0) { (12 * sin(2 * PI * 2.7 * it)).toFloat() }) }
    @Test fun drop() { // свободное падение 0,5 с, потом удар об пол
        for (l in Level.entries) assertEquals(l.name, 0, hits(l, 2.0, raw = { if (it in .5..1.0) .3f else 9.8f }) { if (it in .5..1.0) -9.8f else if (it in 1.0..1.06) 90f else 0f })
    }
}
