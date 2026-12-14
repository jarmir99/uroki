package app.uroki

import android.app.RemoteInput
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACT_NO = "app.uroki.NO_HW"
        const val ACT_TEXT = "app.uroki.HW_TEXT"
        const val KEY_TEXT = "hw_text"
    }

    override fun onReceive(c: Context, i: Intent) {
        val id = i.getLongExtra("id", 0L)
        val name = i.getStringExtra("name") ?: ""
        val date = i.getStringExtra("date") ?: ""
        when (i.action) {
            ACT_NO -> Actions.noHomework(c, id, name, date)
            ACT_TEXT -> {
                val t = RemoteInput.getResultsFromIntent(i)?.getCharSequence(KEY_TEXT)?.toString() ?: ""
                Actions.setHomework(c, id, name, date, t)
            }
            else -> Refresher.refresh(c)
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = Refresher.refresh(c)
}
