package app.island

import android.content.Context
import android.graphics.Bitmap
import android.media.session.MediaController

object Prefs {
    const val W = "w"; const val H = "h"; const val DX = "dx"; const val DY = "dy"
    const val CIRCLE = "circle"; const val STROKE = "stroke"; const val MUSIC = "music"; const val CHARGE = "charge"; const val NOTIF = "notif"

    private fun p(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)
    fun int(c: Context, k: String, d: Int) = p(c).getInt(k, d)
    fun setInt(c: Context, k: String, v: Int) = p(c).edit().putInt(k, v).apply()
    fun bool(c: Context, k: String, d: Boolean = true) = p(c).getBoolean(k, d)
    fun setBool(c: Context, k: String, v: Boolean) = p(c).edit().putBoolean(k, v).apply()
}

data class MediaInfo(
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val playing: Boolean,
    val duration: Long,
    val position: Long,
    val posTime: Long,
    val speed: Float,
    val controller: MediaController
)

/** Связь между частями приложения (всё в одном процессе) */
object Island {
    var service: IslandService? = null
    var media: MediaInfo? = null
}
