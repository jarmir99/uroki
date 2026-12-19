package app.island

import android.app.Notification
import android.content.ComponentName
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService() {
    companion object { var instance: NotifService? = null }

    private var msm: MediaSessionManager? = null
    private var ctrl: MediaController? = null
    private var lastSig = ""
    private val main = Handler(Looper.getMainLooper())

    private val cb = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = push()
        override fun onMetadataChanged(metadata: MediaMetadata?) = push()
        override fun onSessionDestroyed() = pick()
    }
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick() }

    private fun me() = ComponentName(this, NotifService::class.java)

    override fun onListenerConnected() {
        instance = this
        msm = getSystemService(MediaSessionManager::class.java)
        try { msm?.addOnActiveSessionsChangedListener(sessions, me(), main) } catch (e: Exception) { }
        pick()
    }

    override fun onListenerDisconnected() {
        instance = null
        try { msm?.removeOnActiveSessionsChangedListener(sessions) } catch (e: Exception) { }
        ctrl?.unregisterCallback(cb)
        ctrl = null
        Island.media = null
        Island.service?.onMedia()
    }

    /** Выбираем плеер: тот, что играет, иначе первый */
    fun pick() {
        val list = try { msm?.getActiveSessions(me()) } catch (e: Exception) { null } ?: emptyList()
        val best = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: list.firstOrNull()
        if (best?.sessionToken != ctrl?.sessionToken) {
            ctrl?.unregisterCallback(cb)
            ctrl = best
            best?.registerCallback(cb, main)
        }
        push()
    }

    private fun push() {
        val c = ctrl
        val st = c?.playbackState
        val md = c?.metadata
        val alive = c != null && md != null && st != null &&
            st.state != PlaybackState.STATE_NONE && st.state != PlaybackState.STATE_STOPPED &&
            st.state != PlaybackState.STATE_ERROR
        Island.media = if (!alive) null else {
            val appName = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(c!!.packageName, 0)).toString()
            } catch (e: Exception) { "" }
            MediaInfo(
                title = md!!.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: appName,
                artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: appName,
                art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON),
                playing = st!!.state == PlaybackState.STATE_PLAYING || st.state == PlaybackState.STATE_BUFFERING,
                duration = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
                position = st.position,
                posTime = st.lastPositionUpdateTime,
                speed = if (st.playbackSpeed > 0f) st.playbackSpeed else 1f,
                controller = c!!
            )
        }
        Island.service?.onMedia()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        pick()
        val n = sbn.notification ?: return
        if (sbn.packageName == packageName || sbn.isOngoing) return
        if (sbn.packageName == "android" || sbn.packageName == "com.android.systemui") return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        if (n.category == Notification.CATEGORY_TRANSPORT || n.category == Notification.CATEGORY_PROGRESS ||
            n.category == Notification.CATEGORY_SERVICE) return

        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (n.extras.getCharSequence(Notification.EXTRA_TEXT)
            ?: n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT))?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return
        // Сводки вида «Ещё 2 уведомления» — не настоящие сообщения, пропускаем
        val summary = Regex("^(ещё|еще|\\+)\\s*\\d+", RegexOption.IGNORE_CASE)
        if (summary.containsMatchIn(title.trim()) || summary.containsMatchIn(text.trim()) && title.isBlank()) return
        val sig = "${sbn.key}|$title|$text"
        if (sig == lastSig) return
        lastSig = sig

        val icon: Drawable? = (try { n.getLargeIcon()?.loadDrawable(this) } catch (e: Exception) { null })
            ?: (try { packageManager.getApplicationIcon(sbn.packageName) } catch (e: Exception) { null })
        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (e: Exception) { "" }
        Island.service?.onNotification(app, title, text, icon, n.contentIntent)
    }
}
