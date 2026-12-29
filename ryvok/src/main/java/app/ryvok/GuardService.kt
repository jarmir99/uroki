package app.ryvok

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Слушает датчик, пока экран включён и разблокирован. При погашенном экране датчик выключен. */
class GuardService : Service(), SensorEventListener {

    private val thread = HandlerThread("guard").apply { start() }
    private val handler by lazy { Handler(thread.looper) }
    private lateinit var sensors: SensorManager
    private lateinit var detector: SnatchDetector
    private var linear: Sensor? = null
    private var accel: Sensor? = null
    private var listening = false
    private val gravity = FloatArray(3)
    private var gravityReady = false

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = update()
    }
    // событие «разблокирован» приходит раньше, чем система снимает блокировку,
    // поэтому, пока экран включён, перепроверяем каждую секунду
    private val recheck = Runnable { update() }
    private val resume = Runnable { Guard.pausedUntil.value = 0; refresh() }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        sensors = getSystemService(SensorManager::class.java)
        linear = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        accel = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        detector = SnatchDetector(Guard.level(this).speed)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("guard", "Защита включена", NotificationManager.IMPORTANCE_LOW))
        ContextCompat.registerReceiver(this, screen, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PAUSE -> {
                Guard.pausedUntil.value = System.currentTimeMillis() + PAUSE_MS
                handler.removeCallbacks(resume)
                handler.postDelayed(resume, PAUSE_MS)
            }
            RESUME -> { handler.removeCallbacks(resume); Guard.pausedUntil.value = 0 }
        }
        detector.threshold = Guard.level(this).speed
        ServiceCompat.startForeground(this, 1, note(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        update()
        return START_STICKY
    }

    private fun refresh() {
        getSystemService(NotificationManager::class.java).notify(1, note())
        update()
    }

    private fun note(): Notification {
        val paused = Guard.pausedUntil.value > System.currentTimeMillis()
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val act = PendingIntent.getService(this, 1, Intent(this, GuardService::class.java).setAction(if (paused) RESUME else PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, "guard")
            .setSmallIcon(R.drawable.ic_note)
            .setContentTitle(if (paused) "Защита на паузе" else "Защита от рывка включена")
            .setContentIntent(open).setOngoing(true).setShowWhen(false)
            .addAction(0, if (paused) "Включить" else "Пауза на 30 минут", act)
            .build()
    }

    /** Включает датчик, только когда есть что защищать */
    @Synchronized private fun update() {
        val awake = getSystemService(PowerManager::class.java).isInteractive
        handler.removeCallbacks(recheck)
        if (awake) handler.postDelayed(recheck, 1000)
        val on = awake &&
            !getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
            Guard.pausedUntil.value <= System.currentTimeMillis()
        if (on == listening) return
        listening = on
        sensors.unregisterListener(this)
        Guard.speed.value = 0f
        if (!on) return
        handler.post { detector.reset(); gravityReady = false }
        for (s in listOfNotNull(linear, accel)) sensors.registerListener(this, s, 20_000, 0, handler)
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit

    override fun onSensorChanged(e: SensorEvent) {
        val t = e.timestamp / 1_000_000
        val (x, y, z) = e.values
        if (e.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            detector.raw(t, x, y, z)
            if (linear != null) return
            // запасной путь для телефонов без гироскопа: сами вычитаем гравитацию
            val k = if (gravityReady) .96f else 0f
            gravityReady = true
            for (i in 0..2) gravity[i] = gravity[i] * k + e.values[i] * (1 - k)
            check(detector.add(t, x - gravity[0], y - gravity[1], z - gravity[2]))
        } else check(detector.add(t, x, y, z))
    }

    private fun check(hit: Boolean) {
        Guard.speed.value = detector.speed
        if (!hit) return
        if (Guard.testing.value) { Guard.testHits.value++; return }
        try {
            Guard.dpm(this).lockNow() // после этого Android просит PIN, отпечаток не подойдёт
            Guard.addHistory(this, System.currentTimeMillis())
        } catch (_: SecurityException) { // права администратора отозвали
        }
    }

    override fun onDestroy() {
        unregisterReceiver(screen)
        sensors.unregisterListener(this)
        handler.removeCallbacksAndMessages(null)
        thread.quitSafely()
        Guard.speed.value = 0f
        Guard.pausedUntil.value = 0
        super.onDestroy()
    }

    companion object {
        const val PAUSE = "pause"
        const val RESUME = "resume"
        const val PAUSE_MS = 30 * 60_000L
        fun start(c: Context, action: String? = null) =
            ContextCompat.startForegroundService(c, Intent(c, GuardService::class.java).setAction(action))
        fun stop(c: Context) = c.stopService(Intent(c, GuardService::class.java))
    }
}
