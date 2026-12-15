package app.uroki

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

class MainActivity : Activity() {
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val H = LinearLayout.HORIZONTAL
    private val V = LinearLayout.VERTICAL

    private lateinit var scroll: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var subView: TextView
    private val tabs = mutableListOf<TextView>()
    private var tab = 0
    private var selDay = LocalDate.now().dayOfWeek.value

    // ---------- маленький «One UI» набор ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun col(id: Int) = getColor(id)
    private fun font(bold: Boolean): Typeface =
        Typeface.create(if (bold) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)

    private fun shape(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(r).toFloat() }
    private fun ripple(color: Int, r: Int): Drawable =
        RippleDrawable(ColorStateList.valueOf(col(R.color.ripple)), shape(color, r), shape(Color.WHITE, r))

    private fun tv(s: CharSequence, size: Float, color: Int = col(R.color.text), bold: Boolean = false) =
        TextView(this).apply { text = s; textSize = size; setTextColor(color); typeface = font(bold) }

    private fun lp(w: Int = MATCH, h: Int = WRAP, top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(w, h).apply { topMargin = dp(top); bottomMargin = dp(bottom) }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = V
        background = shape(col(R.color.card), 26)
        setPadding(dp(22), dp(20), dp(22), dp(20))
    }.also { content.addView(it, lp(bottom = 12)) }

    private fun listCard(): LinearLayout = LinearLayout(this).apply {
        orientation = V
        background = shape(col(R.color.card), 26)
        clipToOutline = true
        setPadding(0, dp(4), 0, dp(4))
    }.also { content.addView(it, lp(bottom = 12)) }

    private fun subheader(s: String) {
        content.addView(tv(s, 14f, col(R.color.text2), true).apply { setPadding(dp(18), dp(10), dp(18), dp(8)) })
    }

    private fun label(s: String) = tv(s, 12f, col(R.color.accent), true).apply { letterSpacing = 0.06f }

    private fun pill(s: String, primary: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = s; textSize = 15f; gravity = Gravity.CENTER; typeface = font(true)
        setTextColor(if (primary) Color.WHITE else col(R.color.text))
        background = ripple(if (primary) col(R.color.accent) else col(R.color.pill), 24)
        setPadding(dp(18), dp(12), dp(18), dp(12))
        setOnClickListener { onClick() }
    }

    private fun row(
        list: LinearLayout, title: String, sub: String?, right: String? = null,
        rightColor: Int = col(R.color.text2), leading: String? = null,
        titleColor: Int = col(R.color.text), strike: Boolean = false, onClick: (() -> Unit)? = null
    ) {
        if (list.childCount > 0) {
            list.addView(View(this).apply { setBackgroundColor(col(R.color.divider)) },
                LinearLayout.LayoutParams(MATCH, 1).apply { marginStart = dp(22); marginEnd = dp(22) })
        }
        val r = LinearLayout(this).apply {
            orientation = H
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(14), dp(22), dp(14))
            if (onClick != null) {
                background = ripple(Color.TRANSPARENT, 0)
                setOnClickListener { onClick() }
            }
        }
        leading?.let { r.addView(tv(it, 15f, col(R.color.text2)).apply { minWidth = dp(56) }) }
        val mid = LinearLayout(this).apply { orientation = V }
        mid.addView(tv(title, 17f, titleColor).apply {
            if (strike) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        })
        sub?.let { mid.addView(tv(it, 14f, col(R.color.text2)).apply { setPadding(0, dp(2), 0, 0) }) }
        r.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))
        right?.let { r.addView(tv(it, 14f, rightColor, true).apply { setPadding(dp(12), 0, 0, 0) }) }
        list.addView(r)
    }

    // ---------- жизненный цикл ----------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Notifs.createChannels(this)
        if (!Store.seeded(this)) {
            if (Store.lessons(this).isEmpty()) Store.saveLessons(this, Seed.lessons())
            Store.setSeeded(this)
        }

        val root = LinearLayout(this).apply { orientation = V; setBackgroundColor(col(R.color.bg)) }
        scroll = ScrollView(this).apply { isVerticalScrollBarEnabled = false; isFillViewport = true }
        val inner = LinearLayout(this).apply { orientation = V; setPadding(dp(12), 0, dp(12), dp(24)) }

        // Большой заголовок как в One UI: верхняя треть экрана
        val header = LinearLayout(this).apply {
            orientation = V
            gravity = Gravity.BOTTOM or Gravity.START
            setPadding(dp(18), 0, dp(18), dp(30))
        }
        titleView = tv("", 38f)
        subView = tv("", 15f, col(R.color.text2)).apply { setPadding(0, dp(6), 0, 0) }
        header.addView(titleView)
        header.addView(subView)
        inner.addView(header, LinearLayout.LayoutParams(MATCH, (resources.displayMetrics.heightPixels * 0.28).toInt()))

        content = LinearLayout(this).apply { orientation = V }
        inner.addView(content)
        scroll.addView(inner)
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        // Нижние вкладки
        val nav = LinearLayout(this).apply { orientation = H; setPadding(dp(10), dp(6), dp(10), dp(8)) }
        listOf("Сегодня", "Расписание", "Домашка").forEachIndexed { i, t ->
            val v = TextView(this).apply {
                text = t; textSize = 15f; gravity = Gravity.CENTER
                setPadding(0, dp(11), 0, dp(11))
                setOnClickListener { tab = i; render(); scroll.scrollTo(0, 0) }
            }
            nav.addView(v, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(4); marginEnd = dp(4) })
            tabs.add(v)
        }
        root.addView(nav)

        root.setOnApplyWindowInsetsListener { v, ins ->
            val b = ins.getInsets(WindowInsets.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsets.CONSUMED
        }
        setContentView(root)
        askNotifications(false)
    }

    override fun onResume() {
        super.onResume()
        Refresher.refresh(this)
        render()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        Refresher.refresh(this)
        render()
    }

    private fun askNotifications(openSettings: Boolean) {
        if (Notifs.canPost(this)) return
        if (openSettings && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        } else if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    private fun render() {
        tabs.forEachIndexed { i, t ->
            val sel = i == tab
            t.setTextColor(if (sel) col(R.color.text) else col(R.color.text2))
            t.typeface = font(sel)
            t.background = if (sel) shape(col(R.color.pill), 22) else null
        }
        content.removeAllViews()
        when (tab) {
            0 -> renderToday()
            1 -> renderSchedule()
            else -> renderHomework()
        }
    }

    // ---------- Сегодня ----------
    private fun renderToday() {
        val now = LocalDateTime.now()
        titleView.text = "Сегодня"
        subView.text = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)).replaceFirstChar { it.uppercase() }

        if (Store.lessons(this).isEmpty()) {
            card().apply {
                addView(tv("Расписания пока нет", 20f, bold = true))
                addView(tv("Добавь уроки — и виджет начнёт показывать следующий урок, а после урока спросит про ДЗ.",
                    15f, col(R.color.text2)), lp(top = 6))
                addView(pill("Добавить уроки", true) { tab = 1; render() }, lp(WRAP, WRAP, top = 16))
            }
            renderSettings()
            return
        }

        Schedule.pending(this, now)?.let { s ->
            card().apply {
                addView(label("УРОК ЗАКОНЧИЛСЯ"))
                addView(tv(s.lesson.name, 24f, bold = true), lp(top = 4))
                addView(tv("Что задали на дом?", 15f, col(R.color.text2)), lp(top = 2))
                val btns = LinearLayout(this@MainActivity).apply { orientation = H }
                btns.addView(pill("Нет ДЗ", false) {
                    Actions.noHomework(this@MainActivity, s.lesson.id, s.lesson.name, s.date.toString()); render()
                }, LinearLayout.LayoutParams(0, WRAP, 1f))
                btns.addView(pill("Вписать ДЗ", true) {
                    askHomework(s.lesson.id, s.lesson.name, s.date.toString())
                }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(10) })
                addView(btns, lp(top = 16))
            }
        }

        val cur = Schedule.current(this, now)
        val nxt = Schedule.next(this, now)
        cur?.let { s ->
            val left = ChronoUnit.MINUTES.between(now, s.end) + 1
            lessonCard("СЕЙЧАС ИДЁТ", s, now, "До конца $left мин")
        }
        nxt?.let { s ->
            val m = ChronoUnit.MINUTES.between(now, s.start) + 1
            val rel = when {
                m < 60 -> "Через $m мин"
                s.date == now.toLocalDate() -> "Через ${m / 60} ч ${m % 60} мин"
                else -> null
            }
            lessonCard("СЛЕДУЮЩИЙ УРОК", s, now, rel)
        }

        val today = now.toLocalDate()
        val lessons = Schedule.on(this, today)
        if (lessons.isNotEmpty()) {
            subheader("Уроки сегодня")
            val list = listCard()
            val answered = Store.answered(this)
            val hws = Store.homework(this)
            lessons.forEach { l ->
                val s = Schedule.Slot(l, today)
                val hw = hws.firstOrNull { it.lessonId == l.id && it.date == today.toString() }
                val ended = !s.end.isAfter(now)
                val right: String? = when {
                    hw != null -> "ДЗ"
                    s.key in answered -> "нет ДЗ"
                    ended -> "?"
                    else -> null
                }
                val rc = if (hw != null || (ended && s.key !in answered)) col(R.color.accent) else col(R.color.text2)
                val sub = hw?.text ?: (if (l.room.isNotBlank()) "каб. ${l.room}" else null)
                row(list, l.name, sub, right, rc, leading = Schedule.hm(l.start),
                    onClick = if (ended) ({ askHomework(l.id, l.name, today.toString()) }) else null)
            }
        }
        renderSettings()
    }

    private fun lessonCard(lbl: String, s: Schedule.Slot, now: LocalDateTime, extra: String?) {
        card().apply {
            addView(label(lbl))
            addView(tv(s.lesson.name, 26f, bold = true), lp(top = 4))
            addView(tv(Schedule.whenText(s, now) + Schedule.roomPart(s.lesson), 15f, col(R.color.text2)), lp(top = 2))
            extra?.let { addView(tv(it, 15f, col(R.color.accent), true), lp(top = 8)) }
            if (lbl != "СЕЙЧАС ИДЁТ") {
                Schedule.homeworkFor(this@MainActivity, s.lesson.name, s.date)?.let { h ->
                    addView(tv("ДЗ: ${h.text}", 15f).apply {
                        background = shape(col(R.color.pill), 16)
                        setPadding(dp(14), dp(10), dp(14), dp(10))
                    }, lp(top = 14))
                }
            }
        }
    }

    private fun renderSettings() {
        subheader("Настройки")
        val list = listCard()
        val r = LinearLayout(this).apply {
            orientation = H; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(22), dp(14), dp(16), dp(14))
        }
        val texts = LinearLayout(this).apply { orientation = V }
        texts.addView(tv("Урок на экране блокировки", 17f))
        texts.addView(tv("Уведомление со следующим уроком и обратным отсчётом", 14f, col(R.color.text2)))
        r.addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f))
        r.addView(Switch(this).apply {
            isChecked = Store.statusEnabled(this@MainActivity)
            setOnCheckedChangeListener { _, on ->
                Store.setStatusEnabled(this@MainActivity, on)
                Refresher.refresh(this@MainActivity)
            }
        })
        list.addView(r)
        if (!Notifs.canPost(this)) {
            row(list, "Разрешить уведомления", "Без них не будет урока на экране блокировки и вопроса про ДЗ",
                titleColor = col(R.color.accent), onClick = { askNotifications(true) })
        }
        row(list, "Как добавить виджет", "Зажми пустое место на главном экране → Виджеты → «Уроки»")
    }

    private fun askHomework(lessonId: Long, name: String, date: String) {
        Dialogs.homework(this, lessonId, name, date) { render() }
    }

    // ---------- Расписание ----------
    private fun renderSchedule() {
        titleView.text = "Расписание"
        subView.text = "Уроки по дням недели"

        val days = LinearLayout(this).apply { orientation = H }
        Schedule.DAYS.forEachIndexed { i, n ->
            val d = i + 1
            val sel = d == selDay
            val chip = TextView(this).apply {
                text = n; textSize = 15f; gravity = Gravity.CENTER; typeface = font(sel)
                setTextColor(if (sel) Color.WHITE else col(R.color.text))
                background = ripple(if (sel) col(R.color.accent) else col(R.color.card), 20)
                setPadding(0, dp(11), 0, dp(11))
                setOnClickListener { selDay = d; render() }
            }
            days.addView(chip, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i > 0) marginStart = dp(6) })
        }
        content.addView(days, lp(bottom = 12))

        subheader(Schedule.DAYS_FULL[selDay - 1])
        val lessons = Store.lessons(this).filter { it.day == selDay }.sortedBy { it.start }
        val list = listCard()
        lessons.forEachIndexed { i, l ->
            row(list, l.name, "${Schedule.hm(l.start)}–${Schedule.hm(l.end)}" + Schedule.roomPart(l),
                leading = "${i + 1}", onClick = { editLesson(l) })
        }
        row(list, "+ Добавить урок", null, titleColor = col(R.color.accent), onClick = { editLesson(null) })

        val l2 = listCard()
        if (lessons.isNotEmpty()) {
            row(l2, "Скопировать на другой день", "Удобно, если звонки одинаковые", onClick = { copyDay() })
        }
        row(l2, "Загрузить расписание класса", "Заменит всю неделю на школьное расписание", onClick = {
            AlertDialog.Builder(this)
                .setTitle("Загрузить расписание класса?")
                .setMessage("Все уроки на неделе заменятся школьным расписанием. Домашка останется.")
                .setPositiveButton("Загрузить") { _, _ ->
                    Store.saveLessons(this, Seed.lessons())
                    Refresher.refresh(this); render()
                }
                .setNegativeButton("Отмена", null)
                .show()
        })
    }

    private fun editLesson(existing: Lesson?) {
        val dayLessons = Store.lessons(this).filter { it.day == selDay }.sortedBy { it.start }
        val nextNo = dayLessons.size
        var start = existing?.start ?: (if (nextNo < Schedule.BELLS.size) Schedule.BELLS[nextNo].first
            else dayLessons.lastOrNull()?.end?.plus(10) ?: (8 * 60 + 30))
        var end = existing?.end ?: (if (nextNo < Schedule.BELLS.size) Schedule.BELLS[nextNo].second else start + 45)
        if (start >= 24 * 60) start = 23 * 60
        if (end >= 24 * 60) end = 24 * 60 - 1

        val names = Store.lessons(this).map { it.name }.distinct().sorted()
        val box = LinearLayout(this).apply { orientation = V; setPadding(dp(22), dp(8), dp(22), 0) }
        val name = AutoCompleteTextView(this).apply {
            hint = "Предмет"; setText(existing?.name ?: ""); threshold = 1; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setAdapter(ArrayAdapter(this@MainActivity, android.R.layout.simple_dropdown_item_1line, names))
        }
        val room = EditText(this).apply { hint = "Кабинет (необязательно)"; setText(existing?.room ?: ""); isSingleLine = true }
        box.addView(name)
        box.addView(room)

        val times = LinearLayout(this).apply { orientation = H }
        lateinit var startBtn: TextView
        lateinit var endBtn: TextView
        fun upd() {
            startBtn.text = "Начало  ${Schedule.hm(start)}"
            endBtn.text = "Конец  ${Schedule.hm(end)}"
        }
        startBtn = pill("", false) {
            TimePickerDialog(this, { _, h, m ->
                start = h * 60 + m
                if (end <= start) end = minOf(start + 45, 24 * 60 - 1)
                upd()
            }, start / 60, start % 60, true).show()
        }
        endBtn = pill("", false) {
            TimePickerDialog(this, { _, h, m -> end = h * 60 + m; upd() }, end / 60, end % 60, true).show()
        }
        upd()
        // Номер урока → время по звонкам
        box.addView(tv("Урок по звонкам", 14f, col(R.color.text2)), lp(top = 14))
        val bells = LinearLayout(this).apply { orientation = H }
        Schedule.BELLS.forEachIndexed { i, (bs, be) ->
            bells.addView(TextView(this).apply {
                text = "${i + 1}"; textSize = 15f; gravity = Gravity.CENTER; typeface = font(true)
                setTextColor(col(R.color.accent))
                background = ripple(col(R.color.pill), 18)
                setPadding(0, dp(9), 0, dp(9))
                setOnClickListener { start = bs; end = be; upd() }
            }, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (i > 0) marginStart = dp(5) })
        }
        box.addView(bells, lp(top = 6))
        times.addView(startBtn, LinearLayout.LayoutParams(0, WRAP, 1f))
        times.addView(endBtn, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(8) })
        box.addView(times, lp(top = 14))

        val b = AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Новый урок · ${Schedule.DAYS[selDay - 1]}" else "Урок")
            .setView(box)
            .setPositiveButton("Сохранить") { _, _ ->
                val n = name.text.toString().trim()
                when {
                    n.isEmpty() -> toast("Напиши название предмета")
                    end <= start -> toast("Конец урока должен быть позже начала")
                    else -> {
                        val l = Lesson(existing?.id ?: System.currentTimeMillis(), selDay, n,
                            room.text.toString().trim(), start, end)
                        Store.saveLessons(this, Store.lessons(this).filter { it.id != l.id } + l)
                        Refresher.refresh(this); render()
                    }
                }
            }
            .setNegativeButton("Отмена", null)
        if (existing != null) {
            b.setNeutralButton("Удалить") { _, _ ->
                Store.saveLessons(this, Store.lessons(this).filter { it.id != existing.id })
                Refresher.refresh(this); render()
            }
        }
        b.show()
    }

    private fun copyDay() {
        AlertDialog.Builder(this)
            .setTitle("Скопировать «${Schedule.DAYS_FULL[selDay - 1]}» на…")
            .setItems(Schedule.DAYS_FULL) { _, which ->
                val target = which + 1
                if (target == selDay) return@setItems
                val all = Store.lessons(this)
                var id = System.currentTimeMillis()
                val copies = all.filter { it.day == selDay }.map { it.copy(id = id++, day = target) }
                Store.saveLessons(this, all.filter { it.day != target } + copies)
                selDay = target
                Refresher.refresh(this); render()
                toast("Готово. Поменяй предметы, если нужно")
            }
            .show()
    }

    // ---------- Домашка ----------
    private fun renderHomework() {
        titleView.text = "Домашка"
        val all = Store.homework(this)
        val open = all.filter { !it.done }
            .map { it to Schedule.dueDate(this, it.name, LocalDate.parse(it.date)) }
            .sortedBy { it.second?.toEpochDay() ?: Long.MAX_VALUE }
        subView.text = if (open.isEmpty()) "Всё сделано" else "Задано: ${open.size}"

        content.addView(pill("+ Добавить ДЗ", true) { addHomeworkManual() }, lp(WRAP, WRAP, bottom = 12))

        if (open.isEmpty()) {
            card().addView(tv("Ничего не задано 🎉", 17f))
        } else {
            subheader("Задано")
            val list = listCard()
            open.forEach { (h, due) ->
                row(list, h.name, h.text, due?.let { Schedule.dueText(it) }, col(R.color.accent), onClick = { hwMenu(h) })
            }
        }

        val done = all.filter { it.done }.sortedByDescending { it.date }.take(15)
        if (done.isNotEmpty()) {
            subheader("Выполнено")
            val list = listCard()
            done.forEach { h ->
                row(list, h.name, h.text, titleColor = col(R.color.text2), strike = true, onClick = { hwMenu(h) })
            }
        }
    }

    private fun setDone(h: Homework, done: Boolean) {
        Store.saveHomework(this, Store.homework(this).map { if (it.id == h.id) it.copy(done = done) else it })
        Refresher.refresh(this); render()
    }

    private fun hwMenu(h: Homework) {
        val items = if (!h.done) arrayOf("Выполнено ✓", "Изменить", "Удалить") else arrayOf("Вернуть в «Задано»", "Удалить")
        AlertDialog.Builder(this).setTitle(h.name).setItems(items) { _, w ->
            when (items[w]) {
                "Выполнено ✓" -> setDone(h, true)
                "Вернуть в «Задано»" -> setDone(h, false)
                "Изменить" -> askHomework(h.lessonId, h.name, h.date)
                "Удалить" -> {
                    Store.saveHomework(this, Store.homework(this).filter { it.id != h.id })
                    Refresher.refresh(this); render()
                }
            }
        }.show()
    }

    private fun addHomeworkManual() {
        val names = Store.lessons(this).map { it.name }.distinct().sorted()
        val box = LinearLayout(this).apply { orientation = V; setPadding(dp(22), dp(8), dp(22), 0) }
        val name = AutoCompleteTextView(this).apply {
            hint = "Предмет"; threshold = 1; isSingleLine = true
            setAdapter(ArrayAdapter(this@MainActivity, android.R.layout.simple_dropdown_item_1line, names))
        }
        val text = EditText(this).apply {
            hint = "Что задали"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        box.addView(name); box.addView(text)
        AlertDialog.Builder(this).setTitle("Новое ДЗ").setView(box)
            .setPositiveButton("Сохранить") { _, _ ->
                val n = name.text.toString().trim()
                val t = text.text.toString().trim()
                if (n.isEmpty() || t.isEmpty()) { toast("Заполни предмет и задание"); return@setPositiveButton }
                val now = System.currentTimeMillis()
                Store.saveHomework(this, Store.homework(this) + Homework(now, -now, n, LocalDate.now().toString(), t, false))
                Refresher.refresh(this); render()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
