package app.uroki

import android.app.Activity
import android.os.Bundle

/** Прозрачное окно поверх всего (и поверх экрана блокировки) для ввода ДЗ */
class HomeworkInputActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra("id", 0L)
        val name = intent.getStringExtra("name")
        val date = intent.getStringExtra("date")
        if (name == null || date == null) { finish(); return }
        Dialogs.homework(this, id, name, date) { finish() }
    }
}
