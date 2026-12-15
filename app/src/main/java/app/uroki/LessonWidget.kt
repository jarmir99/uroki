package app.uroki

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime

class LessonWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = Refresher.refresh(c)

    companion object {
        fun updateAll(c: Context) {
            val m = AppWidgetManager.getInstance(c) ?: return
            val ids = m.getAppWidgetIds(ComponentName(c, LessonWidget::class.java))
            if (ids.isEmpty()) return
            val views = if (Build.VERSION.SDK_INT >= 31) {
                // Система сама выберет вариант под размер: маленький — на экране блокировки
                RemoteViews(mapOf(
                    SizeF(100f, 40f) to buildSmall(c),
                    SizeF(220f, 105f) to build(c)
                ))
            } else build(c)
            m.updateAppWidget(ids, views)
        }

        private fun buildSmall(c: Context): RemoteViews {
            val rv = RemoteViews(c.packageName, R.layout.widget_small)
            rv.setOnClickPendingIntent(R.id.root, Intents.openApp(c))
            rv.setViewVisibility(R.id.pending, View.GONE)
            rv.setViewVisibility(R.id.badge, View.VISIBLE)
            rv.setViewVisibility(R.id.time, View.VISIBLE)

            if (Store.lessons(c).isEmpty()) {
                rv.setTextViewText(R.id.name, "Уроки")
                rv.setViewVisibility(R.id.badge, View.GONE)
                rv.setTextViewText(R.id.time, "Добавь расписание")
                return rv
            }
            val now = LocalDateTime.now()
            val pend = Schedule.pending(c, now)
            if (pend != null) {
                rv.setTextViewText(R.id.name, "${pend.lesson.name}: что задали?")
                rv.setViewVisibility(R.id.badge, View.GONE)
                rv.setViewVisibility(R.id.time, View.GONE)
                rv.setViewVisibility(R.id.pending, View.VISIBLE)
                rv.setOnClickPendingIntent(R.id.btnNo, Intents.noHw(c, pend))
                rv.setOnClickPendingIntent(R.id.btnWrite, Intents.write(c, pend))
                return rv
            }
            val nxt = Schedule.next(c, now)
            if (nxt == null) {
                rv.setTextViewText(R.id.name, "Уроков нет")
                rv.setViewVisibility(R.id.badge, View.GONE)
                rv.setViewVisibility(R.id.time, View.GONE)
                return rv
            }
            rv.setTextViewText(R.id.name, nxt.lesson.name)
            rv.setTextViewText(R.id.badge, Schedule.shortWhen(nxt, now))
            val hw = Schedule.homeworkFor(c, nxt.lesson.name, nxt.date)
            val sub = when {
                hw != null -> "ДЗ: ${hw.text}"
                nxt.lesson.room.isNotBlank() -> "каб. ${nxt.lesson.room} · до ${Schedule.hm(nxt.lesson.end)}"
                else -> "${Schedule.hm(nxt.lesson.start)}–${Schedule.hm(nxt.lesson.end)}"
            }
            rv.setTextViewText(R.id.time, sub)
            return rv
        }

        private fun build(c: Context): RemoteViews {
            val rv = RemoteViews(c.packageName, R.layout.widget)
            rv.setOnClickPendingIntent(R.id.root, Intents.openApp(c))
            rv.setViewVisibility(R.id.hw, View.GONE)
            rv.setViewVisibility(R.id.now, View.GONE)
            rv.setViewVisibility(R.id.pending, View.GONE)

            if (Store.lessons(c).isEmpty()) {
                rv.setTextViewText(R.id.label, "УРОКИ")
                rv.setTextViewText(R.id.name, "Добавь расписание")
                rv.setTextViewText(R.id.time, "Нажми, чтобы открыть")
                return rv
            }

            val now = LocalDateTime.now()
            val nxt = Schedule.next(c, now)
            val cur = Schedule.current(c, now)
            val pend = Schedule.pending(c, now)

            rv.setTextViewText(R.id.label, "СЛЕДУЮЩИЙ УРОК")
            if (nxt != null) {
                rv.setTextViewText(R.id.name, nxt.lesson.name)
                rv.setTextViewText(R.id.time, Schedule.whenText(nxt, now) + Schedule.roomPart(nxt.lesson))
            } else {
                rv.setTextViewText(R.id.name, "Уроков нет")
                rv.setTextViewText(R.id.time, "")
            }

            if (pend != null) {
                rv.setViewVisibility(R.id.pending, View.VISIBLE)
                rv.setTextViewText(R.id.pendingText, "«${pend.lesson.name}» закончился — что задали?")
                rv.setOnClickPendingIntent(R.id.btnNo, Intents.noHw(c, pend))
                rv.setOnClickPendingIntent(R.id.btnWrite, Intents.write(c, pend))
            } else {
                nxt?.let { Schedule.homeworkFor(c, it.lesson.name, it.date) }?.let {
                    rv.setViewVisibility(R.id.hw, View.VISIBLE)
                    rv.setTextViewText(R.id.hw, "ДЗ: ${it.text}")
                }
                cur?.let {
                    rv.setViewVisibility(R.id.now, View.VISIBLE)
                    rv.setTextViewText(R.id.now, "Сейчас: ${it.lesson.name} · до ${Schedule.hm(it.lesson.end)}")
                }
            }
            return rv
        }
    }
}
