package app.uroki

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.RemoteInput
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import java.time.LocalDateTime

object Notifs {
    private const val CH_STATUS = "status"
    private const val CH_HW = "homework"
    private const val ID_STATUS = 1
    private const val ID_PROMPT = 2
    private const val DAY_MS = 24L * 60 * 60 * 1000

    private fun nm(c: Context): NotificationManager = c.getSystemService(NotificationManager::class.java)

    fun createChannels(c: Context) {
        nm(c).createNotificationChannel(
            NotificationChannel(CH_STATUS, "Следующий урок", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Постоянно показывает следующий урок (в том числе на экране блокировки)"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
        nm(c).createNotificationChannel(
            NotificationChannel(CH_HW, "Вопрос про ДЗ", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Спрашивает после урока, что задали"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            })
    }

    fun canPost(c: Context) = Build.VERSION.SDK_INT < 33 ||
        c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun showStatus(c: Context, now: LocalDateTime) {
        createChannels(c)
        if (!canPost(c) || !Store.statusEnabled(c)) { nm(c).cancel(ID_STATUS); return }
        val nxt = Schedule.next(c, now)
        val cur = Schedule.current(c, now)
        val nowMs = Schedule.millis(now)
        val soon = if (nxt != null && Schedule.millis(nxt.start) - nowMs <= DAY_MS) nxt else null
        if (soon == null && cur == null) { nm(c).cancel(ID_STATUS); return }

        val b = Notification.Builder(c, CH_STATUS)
            .setSmallIcon(R.drawable.ic_stat)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(Intents.openApp(c))
            .setColor(c.getColor(R.color.accent))
            .setCategory(Notification.CATEGORY_EVENT)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)

        val lines = mutableListOf<String>()
        val shortText: String
        if (soon != null) {
            val main = Schedule.whenText(soon, now) + Schedule.roomPart(soon.lesson)
            b.setContentTitle("Далее: ${soon.lesson.name}").setContentText(main).setWhen(Schedule.millis(soon.start))
            lines += main
            cur?.let { lines += "Сейчас: ${it.lesson.name} · до ${Schedule.hm(it.lesson.end)}" }
            Schedule.homeworkFor(c, soon.lesson.name, soon.date)?.let { lines += "ДЗ: ${it.text}" }
            shortText = Schedule.hm(soon.lesson.start)
        } else {
            val s = cur!!
            val main = "до ${Schedule.hm(s.lesson.end)}" + Schedule.roomPart(s.lesson)
            b.setContentTitle("Сейчас: ${s.lesson.name}").setContentText(main).setWhen(Schedule.millis(s.end))
            lines += main
            shortText = Schedule.hm(s.lesson.end)
        }
        b.setStyle(Notification.BigTextStyle().bigText(lines.joinToString("\n")))
        if (Build.VERSION.SDK_INT >= 36) promote(b, shortText)
        nm(c).notify(ID_STATUS, b.build())
    }

    /** Android 16 «Live Updates»: на новых One UI может показываться в Now Bar на экране блокировки */
    private fun promote(b: Notification.Builder, short: String) {
        try {
            Notification.Builder::class.java.getMethod("setRequestPromotedOngoing", java.lang.Boolean.TYPE).invoke(b, true)
        } catch (e: Throwable) { }
        try {
            Notification.Builder::class.java.getMethod("setShortCriticalText", String::class.java).invoke(b, short)
        } catch (e: Throwable) { }
    }

    fun showPrompt(c: Context, s: Schedule.Slot): Boolean {
        createChannels(c)
        if (!canPost(c)) return false
        val icon = Icon.createWithResource(c, R.drawable.ic_stat)
        val input = RemoteInput.Builder(ActionReceiver.KEY_TEXT).setLabel("Что задали?").build()
        val write = Notification.Action.Builder(icon, "Вписать ДЗ", Intents.reply(c, s))
            .addRemoteInput(input).setAllowGeneratedReplies(false).build()
        val no = Notification.Action.Builder(icon, "Нет ДЗ", Intents.noHw(c, s)).build()
        val n = Notification.Builder(c, CH_HW)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Урок «${s.lesson.name}» закончился")
            .setContentText("Что задали на дом?")
            .setColor(c.getColor(R.color.accent))
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(Intents.write(c, s))
            .setAutoCancel(true)
            .addAction(no)
            .addAction(write)
            .build()
        nm(c).notify(ID_PROMPT, n)
        return true
    }

    fun cancelPrompt(c: Context) = nm(c).cancel(ID_PROMPT)
}
