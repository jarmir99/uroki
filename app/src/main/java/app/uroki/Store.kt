package app.uroki

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** day: 1 = Пн … 7 = Вс; start/end — минуты от полуночи */
data class Lesson(val id: Long, val day: Int, val name: String, val room: String, val start: Int, val end: Int)

/** date — дата урока, на котором задали (yyyy-MM-dd) */
data class Homework(val id: Long, val lessonId: Long, val name: String, val date: String, val text: String, val done: Boolean)

object Store {
    private fun p(c: Context) = c.getSharedPreferences("uroki", Context.MODE_PRIVATE)

    fun lessons(c: Context): List<Lesson> {
        val arr = JSONArray(p(c).getString("lessons", "[]") ?: "[]")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Lesson(o.getLong("id"), o.getInt("day"), o.getString("name"), o.optString("room", ""), o.getInt("start"), o.getInt("end"))
        }
    }

    fun saveLessons(c: Context, list: List<Lesson>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("day", it.day).put("name", it.name)
                .put("room", it.room).put("start", it.start).put("end", it.end))
        }
        p(c).edit().putString("lessons", arr.toString()).apply()
    }

    fun homework(c: Context): List<Homework> {
        val arr = JSONArray(p(c).getString("homework", "[]") ?: "[]")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Homework(o.getLong("id"), o.getLong("lessonId"), o.getString("name"), o.getString("date"),
                o.getString("text"), o.optBoolean("done", false))
        }
    }

    fun saveHomework(c: Context, list: List<Homework>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("lessonId", it.lessonId).put("name", it.name)
                .put("date", it.date).put("text", it.text).put("done", it.done))
        }
        p(c).edit().putString("homework", arr.toString()).apply()
    }

    /** Ключи "дата|idУрока", по которым уже ответили (есть ДЗ или нет ДЗ) */
    fun answered(c: Context): Set<String> = HashSet(p(c).getStringSet("answered", emptySet()) ?: emptySet())

    fun markAnswered(c: Context, key: String) {
        val cutoff = LocalDate.now().minusDays(14).toString()
        val s = answered(c).filter { it.substringBefore("|") >= cutoff }.toMutableSet()
        s.add(key)
        p(c).edit().putStringSet("answered", s).apply()
    }

    fun seeded(c: Context) = p(c).getBoolean("seeded", false)
    fun setSeeded(c: Context) = p(c).edit().putBoolean("seeded", true).apply()

    fun statusEnabled(c: Context) = p(c).getBoolean("status", true)
    fun setStatusEnabled(c: Context, on: Boolean) = p(c).edit().putBoolean("status", on).apply()

    fun lastPrompted(c: Context) = p(c).getString("lastPrompted", "") ?: ""
    fun setLastPrompted(c: Context, key: String) = p(c).edit().putString("lastPrompted", key).apply()
}
