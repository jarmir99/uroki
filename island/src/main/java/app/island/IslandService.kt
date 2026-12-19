package app.island

import android.accessibilityservice.AccessibilityService
import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.roundToInt

class IslandService : AccessibilityService() {

    enum class Mode { IDLE, MUSIC, MUSIC_BIG, CHARGING, NOTIF }

    private lateinit var wm: WindowManager
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var root: FrameLayout
    private val bg = GradientDrawable().apply { setColor(Color.BLACK) }
    private val h = Handler(Looper.getMainLooper())
    private var added = false
    private var hidden = false
    private var mode = Mode.IDLE
    private var curW = 0f
    private var curH = 0f
    private var anim: ValueAnimator? = null
    private var pausedSince = 0L
    private var notifIntent: PendingIntent? = null

    private val GRAY = 0xFF9A9AA0.toInt()
    private val GREEN = 0xFF34C759.toInt()

    // Содержимое разных состояний
    private lateinit var vMusic: LinearLayout
    private lateinit var mArt: ImageView
    private lateinit var mEq: EqView
    private lateinit var vMusicBig: LinearLayout
    private lateinit var bArt: ImageView
    private lateinit var bTitle: TextView
    private lateinit var bArtist: TextView
    private lateinit var bEq: EqView
    private lateinit var bProg: ProgressLine
    private lateinit var bTimeL: TextView
    private lateinit var bTimeR: TextView
    private lateinit var bPlay: ImageView
    private lateinit var vCharge: LinearLayout
    private lateinit var cPct: TextView
    private lateinit var cBolt: ImageView
    private var chargeAnim: ValueAnimator? = null
    private var flashAnim: ValueAnimator? = null
    private lateinit var cBat: BatteryView
    private lateinit var vNotif: LinearLayout
    private lateinit var nIcon: ImageView
    private lateinit var nApp: TextView
    private lateinit var nTitle: TextView
    private var swiped = false
    private lateinit var nText: TextView

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private fun dpi(v: Int) = dp(v.toFloat()).toInt()

    // ---------- жизненный цикл ----------
    override fun onServiceConnected() {
        super.onServiceConnected()
        wm = getSystemService(WindowManager::class.java)
        buildViews()
        lp = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        curW = idleW(); curH = idleH()
        applyBounds()
        try { wm.addView(root, lp); added = true } catch (e: Exception) { }
        Island.service = this

        val f = IntentFilter(Intent.ACTION_POWER_CONNECTED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(power, f, Context.RECEIVER_EXPORTED)
        else registerReceiver(power, f)

        hidden = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        root.visibility = if (hidden) View.GONE else View.VISIBLE
        NotifService.instance?.pick()
        setMode(baseMode(), animate = false)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onDestroy() {
        Island.service = null
        h.removeCallbacksAndMessages(null)
        try { unregisterReceiver(power) } catch (e: Exception) { }
        if (added) try { wm.removeView(root) } catch (e: Exception) { }
        added = false
        super.onDestroy()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        hidden = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        root.visibility = if (hidden) View.GONE else View.VISIBLE
        if (!hidden) h.postDelayed({ relayout() }, 300)
    }

    // ---------- размеры и положение ----------
    private fun circle() = Prefs.bool(this, Prefs.CIRCLE, false)
    /** В режиме «Круг» ширина = высоте, получается кружок вокруг камеры */
    private fun idleW() = if (circle()) idleH() else dp(Prefs.int(this, Prefs.W, 96).toFloat())
    private fun idleH() = dp(Prefs.int(this, Prefs.H, 31).toFloat())
    private fun screenW(): Int = wm.currentWindowMetrics.bounds.width()

    private fun target(m: Mode): Pair<Float, Float> = when (m) {
        Mode.IDLE -> idleW() to idleH()
        Mode.MUSIC, Mode.CHARGING -> compactW() to idleH()
        Mode.MUSIC_BIG -> (screenW() - dp(20f)) to dp(178f)
        Mode.NOTIF -> (screenW() - dp(20f)) to dp(84f)
    }

    /** Ширина «вытянутого» острова: слева и справа от камеры хватает места */
    private fun compactW() = maxOf(idleW() + dp(112f), camGap() + dp(170f))

    /** Пустое место посередине, где стоит камера (чтобы она ничего не закрывала) */
    private fun camGap(): Float = (cutout()?.width()?.toFloat() ?: dp(12f)) + dp(18f)

    /** Где фронтальная камера (вырез в экране) */
    private fun cutout(): Rect? = try {
        wm.currentWindowMetrics.windowInsets.displayCutout?.boundingRects
            ?.firstOrNull { it.top < dpi(100) && it.width() < screenW() / 2 }
    } catch (e: Exception) { null }

    private fun applyBounds() {
        val sw = screenW()
        val cut = cutout()
        val cx = (cut?.exactCenterX() ?: (sw / 2f)) + dp(Prefs.int(this, Prefs.DX, 0).toFloat())
        val ih = idleH()
        val top = (if (cut != null) cut.exactCenterY() - ih / 2f else dp(6f)) + dp(Prefs.int(this, Prefs.DY, 0).toFloat())
        lp.width = curW.toInt().coerceAtLeast(1)
        lp.height = curH.toInt().coerceAtLeast(1)
        lp.x = (cx - curW / 2f).toInt().coerceIn(0, (sw - lp.width).coerceAtLeast(0))
        lp.y = top.toInt().coerceAtLeast(0)
        bg.cornerRadius = minOf(curH / 2f, dp(40f))
        applyStroke()
        root.invalidateOutline()
        if (added) try { wm.updateViewLayout(root, lp) } catch (e: Exception) { }
    }

    /** Тонкая светлая обводка вокруг острова (0 — без обводки) */
    private var strokeNow = -1
    private fun applyStroke() {
        val w = Prefs.int(this, Prefs.STROKE, 2)
        if (w == strokeNow) return
        strokeNow = w
        if (w <= 0) bg.setStroke(0, Color.TRANSPARENT)
        else bg.setStroke((w * resources.displayMetrics.density / 2f).toInt().coerceAtLeast(1), 0x66FFFFFF)
    }

    /** Вызывается из настроек, когда двигают ползунки */
    fun relayout() {
        if (!::root.isInitialized) return
        anim?.cancel()
        val (tw, th) = target(mode)
        curW = tw; curH = th
        applyBounds()
    }

    // ---------- состояния ----------
    private val backToBase = Runnable { setMode(baseMode()) }

    private val tick = object : Runnable {
        override fun run() {
            if (mode == Mode.MUSIC_BIG) { updateProgress(); h.postDelayed(this, 1000) }
        }
    }

    private fun baseMode(): Mode {
        val m = Island.media
        if (m != null && Prefs.bool(this, Prefs.MUSIC)) {
            if (m.playing) return Mode.MUSIC
            if (pausedSince > 0 && System.currentTimeMillis() - pausedSince < 30_000) return Mode.MUSIC
        }
        return Mode.IDLE
    }

    private fun viewFor(m: Mode): View? = when (m) {
        Mode.MUSIC -> vMusic
        Mode.MUSIC_BIG -> vMusicBig
        Mode.CHARGING -> vCharge
        Mode.NOTIF -> vNotif
        Mode.IDLE -> null
    }

    private fun setMode(m: Mode, animate: Boolean = true) {
        mode = m
        h.removeCallbacks(backToBase)
        h.removeCallbacks(tick)
        when (m) {
            Mode.CHARGING -> h.postDelayed(backToBase, 3500)
            Mode.NOTIF -> h.postDelayed(backToBase, 5000)
            Mode.MUSIC_BIG -> { h.postDelayed(backToBase, 8000); h.post(tick) }
            else -> {}
        }
        fill(m)
        val show = viewFor(m)
        for (v in listOf<View>(vMusic, vMusicBig, vCharge, vNotif)) {
            v.animate().cancel()
            v.translationX = 0f; v.translationY = 0f
            if (v !== show) { v.alpha = 0f; v.visibility = View.GONE }
        }
        val (tw, th) = target(m)
        anim?.cancel()
        if (!animate) {
            curW = tw; curH = th
            applyBounds()
            show?.let { it.visibility = View.VISIBLE; it.alpha = 1f }
            return
        }
        val sw = curW
        val sh = curH
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 450
            interpolator = OvershootInterpolator(0.8f)
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                curW = sw + (tw - sw) * f
                curH = sh + (th - sh) * f
                applyBounds()
            }
            start()
        }
        show?.let {
            it.visibility = View.VISIBLE
            it.alpha = 0f
            it.animate().alpha(1f).setStartDelay(170).setDuration(220).start()
        }
    }

    /** Лёгкое «пружинистое» нажатие на пустой остров */
    private fun bounce() {
        val w0 = idleW()
        val h0 = idleH()
        anim?.cancel()
        anim = ValueAnimator.ofFloat(0f, 1f, 0f).apply {
            duration = 320
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                curW = w0 + dp(16f) * f
                curH = h0 + dp(4f) * f
                applyBounds()
            }
            start()
        }
    }

    /** Скрыть по смахиванию: содержимое улетает, остров сжимается */
    private fun dismiss(dir: Int) {
        val v = viewFor(mode)
        if (v != null) {
            v.animate().cancel()
            v.animate().alpha(0f).translationX(dp(60f) * dir).translationY(if (dir == 0) -dp(14f) else 0f)
                .setStartDelay(0).setDuration(160).start()
        }
        h.postDelayed({ setMode(baseMode()) }, 90)
    }

    private fun keepOpen() {
        h.removeCallbacks(backToBase)
        if (mode == Mode.MUSIC_BIG) h.postDelayed(backToBase, 8000)
    }

    // ---------- события ----------
    fun onMedia() {
        if (!::root.isInitialized) return
        val m = Island.media
        if (m != null && !m.playing) {
            if (pausedSince == 0L) {
                pausedSince = System.currentTimeMillis()
                h.postDelayed({ if (mode == Mode.MUSIC) setMode(baseMode()) }, 30_500)
            }
        } else pausedSince = 0L

        when (mode) {
            Mode.IDLE, Mode.MUSIC -> {
                val b = baseMode()
                if (b != mode) setMode(b) else fill(mode)
            }
            Mode.MUSIC_BIG -> if (m == null) setMode(baseMode()) else fill(mode)
            else -> {}
        }
    }

    fun onNotification(app: String, title: String, text: String, icon: Drawable?, pi: PendingIntent?) {
        if (!::root.isInitialized || hidden || !Prefs.bool(this, Prefs.NOTIF)) return
        nApp.text = app
        nApp.visibility = if (app.isBlank()) View.GONE else View.VISIBLE
        nTitle.text = title
        nText.text = text
        nText.visibility = if (text.isBlank()) View.GONE else View.VISIBLE
        nIcon.setImageDrawable(icon)
        notifIntent = pi
        setMode(Mode.NOTIF)
    }

    private val power = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (Prefs.bool(c, Prefs.CHARGE)) showCharging()
        }
    }

    fun showCharging() {
        if (!::root.isInitialized || hidden) return
        val bi = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val lvl = bi?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val sc = bi?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (lvl >= 0 && sc > 0) lvl * 100 / sc else 0
        cPct.text = "0%"
        cBat.level = 0f
        setMode(Mode.CHARGING)

        // Проценты считаются с нуля, батарейка заполняется
        chargeAnim?.cancel()
        chargeAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1300
            startDelay = 250
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                cBat.level = pct / 100f * f
                cPct.text = "${(pct * f).roundToInt()}%"
            }
            start()
        }
        // Молния «выпрыгивает»
        cBolt.scaleX = 0f; cBolt.scaleY = 0f
        cBolt.animate().scaleX(1f).scaleY(1f).setStartDelay(220).setDuration(500)
            .setInterpolator(OvershootInterpolator(3f)).start()
        flashStroke(GREEN)
    }

    /** Обводка вспыхивает цветом и плавно возвращается к обычной */
    private fun flashStroke(color: Int) {
        flashAnim?.cancel()
        val base = Prefs.int(this, Prefs.STROKE, 2)
        val wPx = (maxOf(base, 3) * resources.displayMetrics.density / 2f).toInt().coerceAtLeast(2)
        val end = if (base > 0) 0x66FFFFFF else 0x00FFFFFF
        flashAnim = ValueAnimator.ofObject(ArgbEvaluator(), color, color, end).apply {
            duration = 1800
            addUpdateListener { a ->
                bg.setStroke(wPx, a.animatedValue as Int)
                root.invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    strokeNow = -1
                    applyStroke()
                }
            })
            start()
        }
    }

    // ---------- наполнение ----------
    private var accBmp: Bitmap? = null
    private var accCol = Color.WHITE

    /** Цвет столбиков — из обложки альбома, как на iPhone */
    private fun accent(b: Bitmap?): Int {
        if (b == null) return Color.WHITE
        if (b === accBmp) return accCol
        val px = try { Bitmap.createScaledBitmap(b, 1, 1, true).getPixel(0, 0) } catch (e: Exception) { Color.WHITE }
        val hsv = FloatArray(3)
        Color.colorToHSV(px, hsv)
        hsv[1] = (hsv[1] * 1.4f).coerceAtMost(1f)
        hsv[2] = hsv[2].coerceAtLeast(0.85f)
        accBmp = b
        accCol = Color.HSVToColor(hsv)
        return accCol
    }

    private fun setArt(iv: ImageView, b: Bitmap?) {
        if (b != null) {
            iv.clearColorFilter(); iv.setPadding(0, 0, 0, 0)
            iv.setBackgroundColor(Color.TRANSPARENT)
            iv.setImageBitmap(b)
        } else {
            iv.setImageResource(R.drawable.ic_note)
            iv.setColorFilter(Color.WHITE)
            iv.setBackgroundColor(0xFF2C2C2E.toInt())
            val p = iv.layoutParams.width / 5
            iv.setPadding(p, p, p, p)
        }
    }

    private fun fill(m: Mode) {
        if (m != Mode.MUSIC && m != Mode.MUSIC_BIG) return
        val md = Island.media ?: return
        setArt(mArt, md.art)
        setArt(bArt, md.art)
        val col = accent(md.art)
        mEq.color = col; bEq.color = col
        mEq.playing = md.playing; bEq.playing = md.playing
        bTitle.text = md.title
        bArtist.text = md.artist
        bPlay.setImageResource(if (md.playing) R.drawable.ic_pause else R.drawable.ic_play)
        updateProgress()
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }

    private fun updateProgress() {
        val md = Island.media ?: return
        var pos = md.position
        if (md.playing && md.posTime > 0) pos += ((SystemClock.elapsedRealtime() - md.posTime) * md.speed).toLong()
        if (md.duration > 0) {
            pos = pos.coerceIn(0, md.duration)
            bProg.fraction = pos.toFloat() / md.duration
            bTimeL.text = fmt(pos)
            bTimeR.text = "−" + fmt(md.duration - pos)
        } else {
            bProg.fraction = 0f
            bTimeL.text = ""
            bTimeR.text = ""
        }
    }

    private fun send(pi: PendingIntent?) {
        if (pi == null) return
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val o = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                pi.send(this, 0, null, null, null, null, o.toBundle())
            } else pi.send()
        } catch (e: Exception) { }
    }

    // ---------- вёрстка ----------
    private fun tv(size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        textSize = size
        setTextColor(color)
        typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }

    private fun roundImg(sizeDp: Int, radiusDp: Float) = ImageView(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(radiusDp)) }
        }
        clipToOutline = true
        layoutParams = LinearLayout.LayoutParams(dpi(sizeDp), dpi(sizeDp))
    }

    private fun btn(res: Int, sizeDp: Int, onClick: () -> Unit) = ImageView(this).apply {
        setImageResource(res)
        setColorFilter(Color.WHITE)
        background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, null)
        setOnClickListener { onClick(); keepOpen() }
        layoutParams = LinearLayout.LayoutParams(dpi(sizeDp), dpi(sizeDp))
    }

    private fun full() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private fun buildViews() {
        root = FrameLayout(this).apply {
            background = bg
            clipToOutline = true
            // Смахивание вверх или в сторону — скрыть уведомление / свернуть остров
            val gd = GestureDetector(this@IslandService, object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(e: MotionEvent) = true
                override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                    val dy = e2.rawY - (e1?.rawY ?: e2.rawY)
                    val dx = e2.rawX - (e1?.rawX ?: e2.rawX)
                    val up = vy < -400 && dy < -dp(12f)
                    val side = kotlin.math.abs(vx) > 600 && kotlin.math.abs(dx) > dp(30f)
                    if ((up || side) && mode != Mode.IDLE && mode != Mode.MUSIC) {
                        swiped = true
                        dismiss(if (side) (if (dx > 0) 1 else -1) else 0)
                        return true
                    }
                    return false
                }
            })
            setOnTouchListener { _, ev -> gd.onTouchEvent(ev); false }
            setOnClickListener {
                if (swiped) { swiped = false; return@setOnClickListener }
                when (mode) {
                    Mode.IDLE -> bounce()
                    Mode.MUSIC -> setMode(Mode.MUSIC_BIG)
                    Mode.MUSIC_BIG, Mode.CHARGING -> setMode(baseMode())
                    Mode.NOTIF -> { send(notifIntent); setMode(baseMode()) }
                }
            }
            setOnLongClickListener {
                if (swiped) { swiped = false; return@setOnLongClickListener true }
                // Долгое нажатие — открыть настройки острова
                startActivity(Intent(this@IslandService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }
        }

        // Маленькая музыка: обложка слева, столбики справа
        mArt = roundImg(24, 12f)
        mEq = EqView(this)
        vMusic = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(7), 0, dpi(13), 0)
            addView(mArt)
            addView(View(this@IslandService), LinearLayout.LayoutParams(0, 1, 1f))
            addView(mEq, LinearLayout.LayoutParams(dpi(20), dpi(16)))
        }

        // Большая музыка
        bArt = roundImg(56, 14f).apply {
            setOnClickListener { send(Island.media?.controller?.sessionActivity) }
        }
        bTitle = tv(16f, Color.WHITE, true)
        bArtist = tv(14f, GRAY)
        bEq = EqView(this)
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(bTitle); addView(bArtist)
        }
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(bArt)
            addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dpi(12); marginEnd = dpi(10) })
            addView(bEq, LinearLayout.LayoutParams(dpi(24), dpi(20)))
        }
        bTimeL = tv(11f, GRAY)
        bTimeR = tv(11f, GRAY).apply { gravity = Gravity.END }
        bProg = ProgressLine(this)
        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(bTimeL, LinearLayout.LayoutParams(dpi(40), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(bProg, LinearLayout.LayoutParams(0, dpi(5), 1f).apply { marginStart = dpi(6); marginEnd = dpi(6) })
            addView(bTimeR, LinearLayout.LayoutParams(dpi(44), ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        val ctl = { Island.media?.controller?.transportControls }
        bPlay = btn(R.drawable.ic_pause, 40) {
            val md = Island.media
            if (md?.playing == true) ctl()?.pause() else ctl()?.play()
        }
        val row3 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(btn(R.drawable.ic_prev, 32) { ctl()?.skipToPrevious() })
            addView(View(this@IslandService), LinearLayout.LayoutParams(dpi(40), 1))
            addView(bPlay)
            addView(View(this@IslandService), LinearLayout.LayoutParams(dpi(40), 1))
            addView(btn(R.drawable.ic_next, 32) { ctl()?.skipToNext() })
        }
        vMusicBig = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(18), dpi(16), dpi(18), dpi(12))
            addView(row1)
            addView(row2, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dpi(14) })
            addView(row3, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dpi(8) })
        }

        // Зарядка, как на iPhone: слева молния и проценты, справа батарейка, посередине — камера
        cBolt = ImageView(this).apply { setImageResource(R.drawable.ic_bolt); setColorFilter(GREEN) }
        cPct = tv(15f, GREEN, true)
        cBat = BatteryView(this)
        val cLeft = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            addView(cBolt, LinearLayout.LayoutParams(dpi(17), dpi(17)))
            addView(cPct, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dpi(3) })
        }
        val cRight = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL or Gravity.END
            addView(cBat, LinearLayout.LayoutParams(dpi(28), dpi(14)))
        }
        vCharge = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(12), 0, dpi(13), 0)
            addView(cLeft, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(View(this@IslandService), LinearLayout.LayoutParams(camGap().toInt(), 1))
            addView(cRight, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }

        // Уведомление
        nIcon = roundImg(46, 23f)
        nApp = tv(11.5f, GRAY)
        nTitle = tv(15f, Color.WHITE, true)
        nText = tv(14f, GRAY)
        val nTexts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(nApp); addView(nTitle); addView(nText)
        }
        vNotif = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(14), 0, dpi(18), 0)
            addView(nIcon)
            addView(nTexts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dpi(12) })
        }

        for (v in listOf<View>(vMusic, vMusicBig, vCharge, vNotif)) {
            v.visibility = View.GONE
            root.addView(v, full())
        }
    }
}
