package app.uroki

/** Расписание класса (с исправлениями от руки) и звонки */
object Seed {
    private val WEEK: List<List<Pair<String, String>>> = listOf(
        // Пн
        listOf("Разговоры о важном" to "428", "Английский" to "109", "Русский" to "204",
            "История" to "425", "Литература" to "204", "Немецкий" to "428"),
        // Вт
        listOf("Математика" to "323", "Английский" to "109", "Физкультура" to "",
            "Математика" to "323", "География" to "202", "Физика" to "301"),
        // Ср
        listOf("Музыка" to "422", "Физкультура" to "", "Труд" to "213",
            "Труд" to "213", "Английский" to "109", "Немецкий" to "428"),
        // Чт
        listOf("Россия — мои горизонты" to "428", "Английский" to "109", "ИЗО" to "322",
            "Математика" to "323", "География" to "202", "Математика" to "323"),
        // Пт
        listOf("Английский" to "109", "Информатика" to "312", "Русский" to "204",
            "Физика" to "301", "Литература" to "204", "История" to "425"),
        // Сб
        listOf("Математика" to "323", "Русский" to "204", "Русский" to "204",
            "Математика" to "323", "История" to "425", "Биология" to "202")
    )

    fun lessons(): List<Lesson> {
        var id = System.currentTimeMillis()
        val out = mutableListOf<Lesson>()
        WEEK.forEachIndexed { d, day ->
            day.forEachIndexed { i, (name, room) ->
                val (s, e) = Schedule.BELLS[i]
                out += Lesson(id++, d + 1, name, room, s, e)
            }
        }
        return out
    }
}
