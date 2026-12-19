package app.island

import android.app.Activity
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private lateinit var content: LinearLayout
    private lateinit var status: TextView

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun col(id: Int) = getColor(id)
    private fun font(bold: Boolean): Typeface = Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
    private fun shape(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun ripple(color: Int, r: Int): Drawable =
        RippleDrawable(ColorStateList.valueOf(col(R.color.ripple)), shape(color, r), shape(Color.WHITE, r))

    private fun tv(s: CharSequence, size: Float, color: Int = col(R.color.text), bold: Boolean = false) =
        TextView(this).apply { text = s; textSize = size; setTextColor(color); typeface = font(bold) }

    private fun lp(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top); bottomMargin = dp(bottom) }

    private fun subheader(s: String) =
        content.addView(tv(s, 14f, col(R.color.text2), true).apply { setPadding(dp(18), dp(10), dp(18), dp(8)) })

    private fun listCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = shape(col(R.color.card), 26)
        clipToOutline = true
        setPadding(0, dp(4), 0, dp(4))
    }.also { content.addView(it, lp(bottom = 12)) }

    private fun divider(list: LinearLayout) {
        if (list.childCount > 0) list.addView(View(this).apply { setBackgroundColor(col(R.color.divider)) },
            LinearLayout.LayoutParams(MATCH, 1).apply { marginStart = dp(22); marginEnd = dp(22) })
    }

    private fun row(list: LinearLayout, title: String, sub: String?, right: String? = null,
                    rightColor: Int = col(R.color.text2), onClick: (() -> Unit)? = null) {
        divider(list)
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(14))
            if (onClick != null) { background = ripple(Color.TRANSPARENT, 0); setOnClickListener { onClick() } }
        }
        val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mid.addView(tv(title, 17f))
        sub?.let { mid.addView(tv(it, 14f, col(R.color.text2)).apply { setPadding(0, dp(2), 0, 0) }) }
        r.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))
        right?.let { r.addView(tv(it, 14f, rightColor, true).apply { setPadding(dp(12), 0, 0, 0) }) }
        list.addView(r)
    }

    private fun switchRow(list: LinearLayout, title: String, sub: String, key: String, def: Boolean = true) {
        divider(list)
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(12), dp(16), dp(12))
        }
        val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mid.addView(tv(title, 17f))
        mid.addView(tv(sub, 14f, col(R.color.text2)))
        r.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))
        r.addView(Switch(this).apply {
            isChecked = Prefs.bool(this@MainActivity, key, def)
            setOnCheckedChangeListener { _, on ->
                Prefs.setBool(this@MainActivity, key, on)
                Island.service?.relayout()
                Island.service?.onMedia()
                if (key == Prefs.CIRCLE) render()
            }
        })
        list.addView(r)
    }

    private fun sliderRow(list: LinearLayout, title: String, key: String, def: Int, min: Int, max: Int) {
        divider(list)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(12), dp(16), dp(10))
        }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val value = tv("", 14f, col(R.color.accent), true)
        head.addView(tv(title, 17f), LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(value)
        box.addView(head)
        val sb = SeekBar(this).apply {
            this.max = max - min
            progress = Prefs.int(this@MainActivity, key, def) - min
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                    value.text = "${p + min}"
                    if (fromUser) {
                        Prefs.setInt(this@MainActivity, key, p + min)
                        Island.service?.relayout()
                    }
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) {}
            })
        }
        value.text = "${sb.progress + min}"
        box.addView(sb, lp(top = 6))
        list.addView(box)
    }

    private fun accessibilityOn(): Boolean =
        Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.contains("$packageName/") == true

    private fun notifOn(): Boolean =
        Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = ScrollView(this).apply { setBackgroundColor(col(R.color.bg)); isVerticalScrollBarEnabled = false }
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(12), dp(28)) }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.BOTTOM
            setPadding(dp(18), 0, dp(18), dp(30))
        }
        header.addView(tv("Остров", 38f))
        status = tv("", 15f, col(R.color.text2)).apply { setPadding(0, dp(6), 0, 0) }
        header.addView(status)
        inner.addView(header, LinearLayout.LayoutParams(MATCH, (resources.displayMetrics.heightPixels * 0.26).toInt()))
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        inner.addView(content)
        root.addView(inner)
        root.setOnApplyWindowInsetsListener { v, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsets.CONSUMED
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        content.removeAllViews()
        val acc = accessibilityOn()
        val nt = notifOn()
        status.text = when {
            acc && nt -> "Работает"
            acc -> "Работает без музыки и уведомлений"
            else -> "Выключен — включи ниже"
        }

        subheader("Доступ")
        val a = listCard()
        row(a, "1. Включить остров", "Спецвозможности → Установленные приложения → Остров",
            if (acc) "Вкл ✓" else "Выкл", if (acc) col(R.color.accent) else col(R.color.text2)) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        row(a, "2. Доступ к уведомлениям", "Нужен для музыки и уведомлений",
            if (nt) "Вкл ✓" else "Выкл", if (nt) col(R.color.accent) else col(R.color.text2)) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        row(a, "Переключатель серый?", "Открой «О приложении» → ⋮ сверху справа → «Разрешить ограниченные настройки»") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }

        subheader("Что показывать")
        val w = listCard()
        switchRow(w, "Музыка", "Обложка и столбики, нажми — плеер", Prefs.MUSIC)
        switchRow(w, "Зарядка", "Когда подключаешь зарядку", Prefs.CHARGE)
        switchRow(w, "Уведомления", "Всплывают на 5 секунд", Prefs.NOTIF)

        subheader("Форма")
        val f = listCard()
        switchRow(f, "Круг", "Кружок вокруг камеры вместо капсулы", Prefs.CIRCLE, false)
        sliderRow(f, "Обводка (0 — нет)", Prefs.STROKE, 2, 0, 6)

        subheader("Размер и положение")
        val s = listCard()
        val round = Prefs.bool(this, Prefs.CIRCLE, false)
        if (!round) sliderRow(s, "Ширина", Prefs.W, 96, 60, 220)
        sliderRow(s, if (round) "Размер круга" else "Высота", Prefs.H, 31, 20, 60)
        sliderRow(s, "Сдвиг вниз", Prefs.DY, 0, -30, 40)
        sliderRow(s, "Сдвиг вбок", Prefs.DX, 0, -80, 80)

        subheader("Проверка")
        val t = listCard()
        row(t, "Показать уведомление", "Так остров покажет сообщение") {
            val svc = Island.service
            if (svc == null) toast("Сначала включи остров в спецвозможностях")
            else svc.onNotification("Остров", "Проверка", "Так выглядит уведомление ✨ Смахни вверх, чтобы скрыть", applicationInfo.loadIcon(packageManager), null)
        }
        row(t, "Показать зарядку", "Анимация подключения зарядки") {
            val svc = Island.service
            if (svc == null) toast("Сначала включи остров в спецвозможностях") else svc.showCharging()
        }
        subheader("Системные всплывающие уведомления")
        val n = listCard()
        row(n, "Открыть настройки уведомлений", "Как убрать обычные всплывашки сверху — см. подсказку ниже") {
            try { startActivity(Intent("android.settings.NOTIFICATION_SETTINGS")) }
            catch (e: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        content.addView(tv("Чтобы сверху не выскакивало обычное окошко, а было только в острове: " +
            "Настройки → Уведомления → Уведомления приложений → выбери приложение → выключи «Всплывающие» " +
            "(или «Показывать как всплывающее окно»). Звук и вибрация останутся, а остров всё равно покажет сообщение.",
            13f, col(R.color.text2)).apply { setPadding(dp(18), dp(4), dp(18), dp(14)) })

        content.addView(tv("Долгое нажатие на остров открывает эти настройки. В горизонтальном режиме (видео, игры) остров прячется.",
            13f, col(R.color.text2)).apply { setPadding(dp(18), dp(4), dp(18), 0) })
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
