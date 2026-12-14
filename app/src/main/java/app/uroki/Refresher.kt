package app.uroki

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDateTime

object Refresher {
    const val ACTION_REFRESH = "app.uroki.REFRESH"

    fun refresh(c: Context) {
        val now = LocalDateTime.now()
        LessonWidget.updateAll(c)
        Notifs.showStatus(c, now)
        Schedule.pending(c, now)?.let { s ->
            if (Store.lastPrompted(c) != s.key && Notifs.showPrompt(c, s)) Store.setLastPrompted(c, s.key)
        }
        scheduleNext(c, now)
    }

    private fun scheduleNext(c: Context, now: LocalDateTime) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            c, 100,
            Intent(c, ActionReceiver::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.cancel(pi)
        if (Store.lessons(c).isEmpty()) return
        val at = Schedule.millis(Schedule.nextBoundary(c, now)) + 1000
        try {
            if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }
}
