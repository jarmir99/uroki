package app.uroki

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Intents {
    private const val IMM = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun Intent.slot(s: Schedule.Slot): Intent =
        putExtra("id", s.lesson.id).putExtra("name", s.lesson.name).putExtra("date", s.date.toString())

    fun openApp(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 1, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), IMM)

    fun noHw(c: Context, s: Schedule.Slot): PendingIntent = PendingIntent.getBroadcast(
        c, ("no" + s.key).hashCode(),
        Intent(c, ActionReceiver::class.java).setAction(ActionReceiver.ACT_NO).slot(s), IMM)

    fun write(c: Context, s: Schedule.Slot): PendingIntent = PendingIntent.getActivity(
        c, ("wr" + s.key).hashCode(),
        Intent(c, HomeworkInputActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).slot(s), IMM)

    /** Для ответа прямо из уведомления — должен быть MUTABLE */
    fun reply(c: Context, s: Schedule.Slot): PendingIntent = PendingIntent.getBroadcast(
        c, ("re" + s.key).hashCode(),
        Intent(c, ActionReceiver::class.java).setAction(ActionReceiver.ACT_TEXT).slot(s),
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
