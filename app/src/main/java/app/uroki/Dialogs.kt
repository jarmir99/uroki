package app.uroki

import android.app.Activity
import android.app.AlertDialog
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import java.time.LocalDate
import java.time.format.DateTimeFormatter

object Dialogs {
    /** Окно «Что задали?» — общее для приложения, виджета и уведомления */
    fun homework(a: Activity, lessonId: Long, name: String, date: String, onClose: () -> Unit) {
        val existing = Store.homework(a).firstOrNull { it.lessonId == lessonId && it.date == date }
        val pad = (22 * a.resources.displayMetrics.density).toInt()
        val edit = EditText(a).apply {
            hint = "Например: стр. 45, № 3–5"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 2
            setText(existing?.text ?: "")
            setSelection(text.length)
        }
        val box = FrameLayout(a).apply { setPadding(pad, pad / 3, pad, 0); addView(edit) }
        val dateText = try {
            LocalDate.parse(date).format(DateTimeFormatter.ofPattern("d MMMM", RU))
        } catch (e: Exception) { date }

        val d = AlertDialog.Builder(a)
            .setTitle(name)
            .setMessage("Что задали $dateText?")
            .setView(box)
            .setPositiveButton("Сохранить") { _, _ -> Actions.setHomework(a, lessonId, name, date, edit.text.toString()) }
            .setNeutralButton("Нет ДЗ") { _, _ -> Actions.noHomework(a, lessonId, name, date) }
            .setNegativeButton("Отмена", null)
            .setOnDismissListener { onClose() }
            .create()
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        d.show()
        edit.requestFocus()
    }
}
