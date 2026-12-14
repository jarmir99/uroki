package app.uroki

import android.content.Context

object Actions {
    fun noHomework(c: Context, lessonId: Long, name: String, date: String) {
        Store.saveHomework(c, Store.homework(c).filterNot { it.lessonId == lessonId && it.date == date })
        Store.markAnswered(c, "$date|$lessonId")
        Notifs.cancelPrompt(c)
        Refresher.refresh(c)
    }

    fun setHomework(c: Context, lessonId: Long, name: String, date: String, text: String) {
        val t = text.trim()
        if (t.isEmpty()) { noHomework(c, lessonId, name, date); return }
        val list = Store.homework(c).toMutableList()
        val i = list.indexOfFirst { it.lessonId == lessonId && it.date == date }
        if (i >= 0) list[i] = list[i].copy(text = t, done = false)
        else list.add(Homework(System.currentTimeMillis(), lessonId, name, date, t, false))
        Store.saveHomework(c, list)
        Store.markAnswered(c, "$date|$lessonId")
        Notifs.cancelPrompt(c)
        Refresher.refresh(c)
    }
}
