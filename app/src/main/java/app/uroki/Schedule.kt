package app.uroki

import android.content.Context
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale

val RU: Locale = Locale.forLanguageTag("ru")

object Schedule {
    val DAYS = arrayOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")
    val DAYS_FULL = arrayOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")

    data class Slot(val lesson: Lesson, val date: LocalDate) {
        val start: LocalDateTime get() = date.atTime(lesson.start / 60, lesson.start % 60)
        val end: LocalDateTime get() = date.atTime(lesson.end / 60, lesson.end % 60)
        val key: String get() = "$date|${lesson.id}"
    }

    fun millis(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun hm(m: Int) = String.format(Locale.US, "%02d:%02d", m / 60, m % 60)
    fun roomPart(l: Lesson) = if (l.room.isBlank()) "" else " · каб. ${l.room}"

    fun on(c: Context, date: LocalDate): List<Lesson> =
        Store.lessons(c).filter { it.day == date.dayOfWeek.value }.sortedBy { it.start }

    fun current(c: Context, now: LocalDateTime): Slot? {
        val d = now.toLocalDate()
        return on(c, d).map { Slot(it, d) }.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
    }

    fun next(c: Context, now: LocalDateTime): Slot? {
        for (i in 0..7) {
            val d = now.toLocalDate().plusDays(i.toLong())
            val s = on(c, d).map { Slot(it, d) }.firstOrNull { it.start.isAfter(now) }
            if (s != null) return s
        }
        return null
    }

    /** Последний закончившийся сегодня урок, про который ещё не ответили */
    fun pending(c: Context, now: LocalDateTime): Slot? {
        val d = now.toLocalDate()
        val ans = Store.answered(c)
        return on(c, d).map { Slot(it, d) }
            .lastOrNull { !it.end.isAfter(now) && it.key !in ans && it.lesson.id < millis(it.end) }
    }

    /** Когда в следующий раз надо обновить виджет/уведомление */
    fun nextBoundary(c: Context, now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate()
        val cands = mutableListOf(today.plusDays(1).atStartOfDay())
        on(c, today).forEach { l ->
            val s = Slot(l, today)
            if (s.start.isAfter(now)) cands += s.start
            if (s.end.isAfter(now)) cands += s.end
        }
        next(c, now)?.let { val t = it.start.minusDays(1); if (t.isAfter(now)) cands += t }
        return cands.minBy { millis(it) }
    }

    /** Следующий день после [from], когда снова есть этот предмет */
    fun dueDate(c: Context, name: String, from: LocalDate): LocalDate? {
        for (i in 1..14) {
            val d = from.plusDays(i.toLong())
            if (on(c, d).any { it.name.equals(name, ignoreCase = true) }) return d
        }
        return null
    }

    /** Невыполненное ДЗ к уроку [name], который будет [lessonDate] */
    fun homeworkFor(c: Context, name: String, lessonDate: LocalDate): Homework? =
        Store.homework(c).filter {
            !it.done && it.name.equals(name, ignoreCase = true) && it.date < lessonDate.toString()
        }.maxByOrNull { it.date }

    fun whenText(s: Slot, now: LocalDateTime): String {
        val d = ChronoUnit.DAYS.between(now.toLocalDate(), s.date)
        val day = when (d) {
            0L -> "Сегодня"
            1L -> "Завтра"
            else -> DAYS_FULL[s.date.dayOfWeek.value - 1]
        }
        return "$day, ${hm(s.lesson.start)}–${hm(s.lesson.end)}"
    }

    /** «08:30», «завтра 08:30», «пн 08:30» — для маленького виджета */
    fun shortWhen(s: Slot, now: LocalDateTime): String {
        val d = ChronoUnit.DAYS.between(now.toLocalDate(), s.date)
        val day = when (d) {
            0L -> ""
            1L -> "завтра "
            else -> DAYS[s.date.dayOfWeek.value - 1].lowercase(RU) + " "
        }
        return day + hm(s.lesson.start)
    }

    /** Звонки: начало и конец 1–7 урока (минуты от полуночи) */
    val BELLS = arrayOf(
        510 to 555,   // 1  08:30–09:15
        565 to 610,   // 2  09:25–10:10
        630 to 675,   // 3  10:30–11:15
        695 to 740,   // 4  11:35–12:20
        760 to 805,   // 5  12:40–13:25
        815 to 860,   // 6  13:35–14:20
        870 to 915    // 7  14:30–15:15
    )

    fun dueText(d: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(LocalDate.now(), d)
        return when {
            diff < 0L -> "было ${d.dayOfMonth}.${String.format(Locale.US, "%02d", d.monthValue)}"
            diff == 0L -> "сегодня"
            diff == 1L -> "завтра"
            else -> "к " + DAYS[d.dayOfWeek.value - 1].lowercase(RU)
        }
    }
}
