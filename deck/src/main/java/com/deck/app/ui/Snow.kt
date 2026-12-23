package com.deck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

private class Flake(val x: Float, val y: Float, val r: Float, val speed: Float, val sway: Float, val phase: Float, val alpha: Float)
private class Crumb(var x: Float, var y: Float, var vx: Float, var vy: Float, val r: Float, var life: Float)

private enum class Mode { HELD, FLY, ROLL, HOP }
private class Ball(var x: Float, var y: Float, var r: Float, var mode: Mode, val goal: Float) {
    var vx = 0f
    var vy = 0f
    var turn = 0f
    var hop = 0f
    var fromX = 0f
    var fromY = 0f
}

private class Man(var x: Float) {
    val parts = mutableListOf<Float>()
    var age = 0f
    var jump = 0f // 1 → 0, пока снеговик подпрыгивает
    var hits = 0
    var melt = 0f
    val done get() = parts.size == 3
}

private const val SNOWBALL = 9f // меньше — снежок (рассыпается), больше — заготовка для снеговика
private const val BIGGEST = 19f

/** Весь снег: сугроб, снежки и снеговики. Все размеры в dp. */
class SnowWorld {
    var t = 0f
    private var w = 0f
    private var h = 0f
    /** Свободное место между кнопками, где снеговика видно целиком */
    var gapLeft = 0f
    var gapRight = 0f

    private val rnd = Random(System.nanoTime())
    private val balls = mutableListOf<Ball>()
    private val men = mutableListOf<Man>()
    private val crumbs = mutableListOf<Crumb>()
    private val dug = FloatArray(512) // борозда от скатывания, шаг 4 dp; затягивается сама
    private var held: Ball? = null
    private var idle = 14f
    val busy get() = balls.isNotEmpty() || crumbs.isNotEmpty() || men.any { it.jump > 0 || it.melt > 0 }

    fun resize(width: Float, height: Float) { w = width; h = height }

    fun frontHeight(x: Float) = (3f + 12f * hills(x + t * .16f) - dug[(x / 4).toInt().coerceIn(0, dug.size - 1)]).coerceAtLeast(1f)
    fun backHeight(x: Float) = 7f + 13f * hills(x + 300f - t * .10f)
    // модуль синуса даёт округлые холмики, а не волну
    private fun hills(u: Float) = .55f * abs(sin(u / 61f)) + .3f * abs(sin(u / 26f + 1.3f)) + .15f * sin(u / 140f)
    private fun rest(x: Float, r: Float) = h - frontHeight(x) * .6f - r * .8f

    private fun partY(m: Man, k: Int): Float {
        var y = rest(m.x, m.parts[0])
        for (i in 1..k) y -= (m.parts[i - 1] + m.parts[i]) * .78f
        return y
    }

    // ---------------- касания ----------------

    /** true — касание попало в снег, дальше ведём его сами */
    fun down(x: Float, y: Float): Boolean {
        men.lastOrNull { m -> m.done && abs(x - m.x) < 26 && y > partY(m, 2) - 22 }?.let { it.jump = 1f; return false }
        val near = balls.lastOrNull { it.mode != Mode.HOP && hypot(it.x - x, it.y - y) < it.r + 16 }
        if (near == null && y < h - 95) return false
        idle = 0f
        held = (near ?: Ball(x, rest(x, 4f), 4f, Mode.HELD, BIGGEST).also { balls += it }).also { it.mode = Mode.HELD; it.vx = 0f; it.vy = 0f }
        return true
    }

    fun move(x: Float, y: Float, dt: Float) {
        val b = held ?: return
        val oldX = b.x
        val oldY = b.y
        val nx = x.coerceIn(0f, w)
        if (y > h - 75) { // катим по снегу: снежок растёт, за ним остаётся борозда
            val d = nx - b.x
            b.r = min(b.goal, b.r + abs(d) * .035f)
            b.turn += d / b.r
            b.x = nx
            b.y = rest(nx, b.r)
            var u = min(oldX, nx)
            while (u <= maxOf(oldX, nx)) { dig(u); u += 4 }
        } else { b.x = nx; b.y = y }
        if (dt > 0) {
            b.vx = b.vx * .5f + (b.x - oldX) / dt * .5f
            b.vy = b.vy * .5f + (b.y - oldY) / dt * .5f
        }
    }

    fun up() {
        val b = held ?: return
        held = null
        idle = 0f
        if (b.r < 4.5f) { balls -= b; return } // просто нажали, не катали
        b.vx = b.vx.coerceIn(-900f, 900f)
        b.vy = b.vy.coerceIn(-900f, 900f)
        b.mode = if (b.r < SNOWBALL || b.y < rest(b.x, b.r) - 6) Mode.FLY else Mode.ROLL
        if (b.r < SNOWBALL && b.y > rest(b.x, b.r) - 6) b.vy = -260f // маленький сам выскакивает из-под пальца
    }

    private fun dig(x: Float) {
        val i = (x / 4).toInt()
        for (k in -1..1) if (i + k in dug.indices) dug[i + k] = min(7f, dug[i + k] + if (k == 0) 2f else 1f)
    }

    private fun splat(x: Float, y: Float, r: Float) = repeat((8 + r).toInt()) {
        val a = rnd.nextFloat() * 2 * PI.toFloat()
        val v = 40 + rnd.nextFloat() * 120
        crumbs += Crumb(x + cos(a) * r * .5f, y + sin(a) * r * .5f, cos(a) * v, sin(a) * v - 90, 1f + rnd.nextFloat() * r * .16f, .9f)
    }

    private fun crumble(m: Man) {
        for (k in m.parts.indices) splat(m.x, partY(m, k), m.parts[k])
        men -= m
    }

    // ---------------- движение ----------------

    private fun spot(): Float {
        val l = if (gapRight - gapLeft > 60) gapLeft else w * .4f
        val r = if (gapRight - gapLeft > 60) gapRight else w * .7f
        val wide = r - l > 130
        val a = l + (r - l) * (if (wide) .3f else .5f)
        val b = l + (r - l) * .72f
        val x = if (wide && men.any { abs(it.x - a) < 30 }) b else a
        return x + (rnd.nextFloat() - .5f) * 14
    }

    private fun room() = if (gapRight - gapLeft > 130) 2 else 1

    fun step(dt: Float) {
        if (w == 0f) return
        for (i in dug.indices) if (dug[i] > 0) dug[i] = maxOf(0f, dug[i] - dt * .5f)

        val it = crumbs.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.vy += 500 * dt; c.x += c.vx * dt; c.y += c.vy * dt; c.life -= dt
            if (c.life <= 0 || c.y > h) it.remove()
        }

        for (m in men.toList()) {
            m.age += dt
            m.jump = maxOf(0f, m.jump - dt * 1.8f)
            // белый снеговик не стоит на одном месте вечно, чтобы не выжечь экран
            if (m.age > (if (m.done) 600 else 300)) m.melt += dt / 5
            if (m.melt >= 1) men -= m
        }

        for (b in balls.toList()) when (b.mode) {
            Mode.HELD -> Unit
            Mode.FLY -> {
                b.vy += 900 * dt; b.x += b.vx * dt; b.y += b.vy * dt
                b.turn += b.vx * dt / 20
                if (b.x < b.r) { b.x = b.r; b.vx = abs(b.vx) * .5f }
                if (b.x > w - b.r) { b.x = w - b.r; b.vx = -abs(b.vx) * .5f }
                val hit = men.firstOrNull { m -> m.done && m.parts.indices.any { k -> hypot(b.x - m.x, b.y - partY(m, k)) < m.parts[k] + b.r * .7f } }
                if (hit != null) {
                    splat(b.x, b.y, b.r); balls -= b
                    hit.jump = maxOf(hit.jump, .5f)
                    if (++hit.hits >= 3) crumble(hit)
                } else if (b.y >= rest(b.x, b.r)) {
                    if (b.r < SNOWBALL) { splat(b.x, b.y, b.r); balls -= b }
                    else { b.y = rest(b.x, b.r); b.vx = 0f; b.vy = 0f; b.mode = Mode.ROLL }
                }
            }
            Mode.ROLL -> { // большой ком сам докатывается до места
                val base = men.firstOrNull { !it.done && it.melt == 0f }
                if (base == null && men.size >= room()) men.minByOrNull { m -> -m.age }?.let { m -> m.age = maxOf(m.age, 600f) }
                if (b.vx == 0f) b.vx = spot() // при качении vx хранит точку назначения
                val aim = base?.x ?: b.vx
                val d = aim - b.x
                val stop = if (base != null) base.parts[0] + b.r else 1.5f
                if (abs(d) > stop) {
                    val s = sign(d) * min(abs(d), 75 * dt)
                    b.x += s
                    b.turn += s / b.r
                    b.r = min(b.goal, b.r + abs(s) * .03f)
                    b.y = rest(b.x, b.r)
                    dig(b.x)
                } else if (base == null) {
                    if (men.size < room()) { men += Man(b.x).also { m -> m.parts += b.r }; balls -= b }
                } else { b.mode = Mode.HOP; b.hop = 0f; b.fromX = b.x; b.fromY = b.y }
            }
            Mode.HOP -> {
                val base = men.firstOrNull { !it.done && it.melt == 0f }
                if (base == null) b.mode = Mode.FLY.also { b.vx = 0f; b.vy = 0f }
                else {
                    b.hop = min(1f, b.hop + dt * 2)
                    val last = base.parts.last()
                    val r = min(b.r, last * .8f)
                    val topY = partY(base, base.parts.size - 1) - (last + r) * .78f
                    val k = b.hop
                    b.x = b.fromX + (base.x - b.fromX) * k
                    b.y = b.fromY + (topY - b.fromY) * k - sin(k * PI.toFloat()) * 26
                    if (k >= 1) {
                        base.parts += r; base.age = 0f
                        if (base.done) base.jump = 1f
                        balls -= b
                    }
                }
            }
        }

        // никто не трогает — снег скатывается сам
        idle += dt
        if (idle > 20 && balls.isEmpty() && men.count { m -> m.done } < room()) {
            idle = 0f
            val goal = floatArrayOf(17f, 13f, 10f)[men.firstOrNull { m -> !m.done }?.parts?.size ?: 0]
            balls += Ball(-8f, h, 5f, Mode.ROLL, goal)
        }
    }

    // ---------------- рисование (внутри масштаба, где 1 единица = 1 dp) ----------------

    fun draw(s: DrawScope, snow: Color, accent: Color) = with(s) {
        for (m in men) man(m, snow, accent)
        for (b in balls) ball(b.x, b.y, b.r, b.turn, snow)
        for (c in crumbs) drawCircle(snow, c.r, Offset(c.x, c.y), alpha = min(1f, c.life * 2))
    }

    private fun DrawScope.ball(x: Float, y: Float, r: Float, turn: Float, snow: Color) {
        val shade = lerp(snow, Color(0xFF4A5A70), .42f)
        drawCircle(Brush.radialGradient(0f to lerp(snow, Color.White, .7f), .55f to snow, 1f to shade,
            center = Offset(x - r * .35f, y - r * .4f), radius = r * 1.6f), r, Offset(x, y))
        for (i in 0 until 4) { // комочки на поверхности, чтобы было видно вращение
            val a = turn + i * 1.7f
            val k = r * (.35f + .13f * i)
            drawCircle(shade, r * .09f, Offset(x + cos(a) * k, y + sin(a) * k), alpha = .55f)
        }
    }

    private fun DrawScope.man(m: Man, snow: Color, accent: Color) {
        val foot = rest(m.x, m.parts[0]) + m.parts[0]
        val up = abs(sin(m.jump * 2 * PI.toFloat())) * 9 * m.jump
        scale(1 + m.melt * .5f, 1 - m.melt, Offset(m.x, foot)) {
            for (k in m.parts.indices) ball(m.x, partY(m, k) - up, m.parts[k], k * 1.3f, snow)
            if (!m.done) return@scale
            val coal = Color(0xFF20242B)
            val wood = Color(0xFF8A5A36)
            val r1 = m.parts[1]
            val r = m.parts[2]
            val y1 = partY(m, 1) - up
            val y = partY(m, 2) - up
            val wave = sin(m.jump * 14) * 5 * m.jump
            // руки-веточки
            for (d in listOf(-1f, 1f)) {
                val a = Offset(m.x + d * r1 * .85f, y1 - r1 * .15f)
                val b = Offset(m.x + d * (r1 + 11), y1 - 9 - wave)
                drawLine(wood, a, b, 1.6f, StrokeCap.Round)
                drawLine(wood, a + (b - a) * .65f, b + Offset(-d * 1.5f, -5f), 1.2f, StrokeCap.Round)
            }
            for (i in 0..1) drawCircle(coal, 1.3f, Offset(m.x, y1 - r1 * .25f + i * r1 * .5f))
            // шарф
            val neck = y + r * .82f
            drawRoundRect(accent, Offset(m.x - r * .8f, neck - 2), Size(r * 1.6f, 4f), CornerRadius(2f))
            drawRoundRect(accent, Offset(m.x + r * .25f, neck), Size(3.6f, r * .95f), CornerRadius(1.5f))
            // лицо
            for (d in listOf(-1f, 1f)) drawCircle(coal, r * .13f, Offset(m.x + d * r * .36f, y - r * .22f))
            drawPath(Path().apply {
                moveTo(m.x, y - r * .08f); lineTo(m.x + r * 1.15f, y + r * .14f); lineTo(m.x, y + r * .26f); close()
            }, Color(0xFFF08A34))
            // шляпа; со светлой каймой, чтобы была видна на чёрном
            val hat = lerp(accent, coal, .45f)
            drawRoundRect(hat, Offset(m.x - r * .62f, y - r * 1.95f), Size(r * 1.24f, r * 1.2f), CornerRadius(1.5f))
            drawRect(accent, Offset(m.x - r * .62f, y - r * 1.12f), Size(r * 1.24f, r * .24f))
            drawRoundRect(hat, Offset(m.x - r * 1.05f, y - r * .9f), Size(r * 2.1f, r * .24f), CornerRadius(1.5f))
        }
    }
}

/** Касания снега. Вешается на корень экрана: кнопки забирают свои нажатия раньше. */
fun Modifier.snowTouch(world: SnowWorld) = pointerInput(world) {
    awaitEachGesture {
        val d = awaitFirstDown()
        if (!world.down(d.position.x / density, d.position.y / density)) return@awaitEachGesture
        d.consume()
        var last = d.uptimeMillis
        try {
            while (true) {
                val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break
                if (!c.pressed) break
                if (c.position != c.previousPosition) {
                    world.move(c.position.x / density, c.position.y / density, (c.uptimeMillis - last) / 1000f)
                    last = c.uptimeMillis
                }
                c.consume()
            }
        } finally {
            world.up()
        }
    }
}

/** Сугроб у нижнего края и мелкие падающие точки. [play] — показывать снежки и снеговиков. */
@Composable
fun Snow(world: SnowWorld, play: Boolean) {
    val color = LocalPalette.current.snow
    val accent = LocalPalette.current.accent
    val flakes = remember {
        val rnd = Random(7)
        List(70) {
            val near = rnd.nextFloat() // 0 — далёкая мелкая снежинка, 1 — близкая
            Flake(rnd.nextFloat(), rnd.nextFloat(), .7f + near * 1.1f, 9f + near * 17f, 4f + rnd.nextFloat() * 9f, rnd.nextFloat() * 6.28f, .3f + near * .55f)
        }
    }
    var t by remember { mutableFloatStateOf(world.t) }
    LaunchedEffect(play) {
        var last = System.nanoTime()
        while (true) {
            // 30 кадров в секунду хватает снегу, 60 — пока что-то катится или летит
            delay(if (play && world.busy) 16 else 33)
            val now = System.nanoTime()
            val dt = min(.05f, (now - last) / 1e9f)
            last = now
            world.t += dt
            if (play) world.step(dt)
            t = world.t
        }
    }
    val path = remember { Path() }

    Canvas(Modifier.fillMaxSize()) {
        val now = t
        val k = 1.dp.toPx()
        val w = size.width / k
        val h = size.height / k
        world.resize(w, h)
        fun drift(height: (Float) -> Float): Path {
            path.rewind()
            path.moveTo(0f, h)
            var x = 0f
            while (x <= w + 3) { path.lineTo(x, h - height(x)); x += 3 }
            path.lineTo(w + 3, h)
            path.close()
            return path
        }
        scale(k, k, Offset.Zero) {
            for (f in flakes) {
                val y = (f.y * h + now * f.speed) % (h + 8) - 4
                drawCircle(color, f.r, Offset(f.x * w + sin(now * .6f + f.phase) * f.sway, y), alpha = f.alpha)
            }
            drawPath(drift(world::backHeight), color, alpha = .5f)
            if (play) world.draw(this, color, accent)
            drawPath(drift(world::frontHeight), color)
        }
    }
}
