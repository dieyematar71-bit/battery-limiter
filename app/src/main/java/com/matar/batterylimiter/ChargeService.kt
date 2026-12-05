package com.matar.batterylimiter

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
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import java.util.concurrent.Executors

class ChargeService : Service() {

    companion object {
        const val ACTION_MUTE = "com.matar.batterylimiter.MUTE"
        private const val CH_STATUS = "status"
        private const val CH_ALERT = "alert"
        private const val ID_STATUS = 1
        private const val ID_ALERT = 2

        fun start(c: Context) {
            c.startForegroundService(Intent(c, ChargeService::class.java))
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, ChargeService::class.java))
        }
    }

    private var ringtone: Ringtone? = null
    private var muted = false

    @Volatile private var blocked = false
    @Volatile private var attempting = false
    @Volatile private var rootFailed = false

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val nm by lazy { getSystemService(NotificationManager::class.java) }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = handle(i)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        nm.createNotificationChannel(
            NotificationChannel(CH_STATUS, "Surveillance", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "Alerte de charge", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
        val n = statusNotification("Surveillance active")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID_STATUS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(ID_STATUS, n)
        }
        registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_MUTE) {
            muted = true
            stopAlert()
            return START_STICKY
        }
        // (Re)démarrage : on relit les réglages et on réévalue l'état actuel.
        rootFailed = false
        muted = false
        registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.let { handle(it) }
        return START_STICKY
    }

    private fun handle(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val pct = level * 100 / scale
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val limit = Prefs.limit(this)

        val state = if (plugged) "en charge" else "sur batterie"
        nm.notify(ID_STATUS, statusNotification("Batterie $pct % • $state • limite $limit %"))

        if (plugged && pct >= limit) {
            if (Prefs.root(this) && !rootFailed) {
                if (!blocked && !attempting) {
                    attempting = true
                    io.execute {
                        val ok = RootCharger.setCharging(false)
                        blocked = ok
                        rootFailed = !ok
                        attempting = false
                        if (!ok) main.post { if (!muted) startAlert(pct, limit) }
                    }
                }
            } else if (!muted) {
                startAlert(pct, limit)
            }
        } else {
            stopAlert()
            muted = false
            // Hystérésis : on rétablit la charge 3 % sous la limite (ou au débranchement).
            if (blocked && (!plugged || pct <= limit - 3)) {
                blocked = false
                io.execute { RootCharger.setCharging(true) }
            }
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
    )

    private fun statusNotification(text: String): Notification =
        Notification.Builder(this, CH_STATUS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Limiteur de charge")
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun startAlert(pct: Int, limit: Int) {
        if (ringtone?.isPlaying == true) return

        val mutePi = PendingIntent.getService(
            this, 1,
            Intent(this, ChargeService::class.java).setAction(ACTION_MUTE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("Débranchez le chargeur")
            .setContentText("Batterie à $pct % (limite $limit %)")
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(openAppIntent())
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(this, android.R.drawable.ic_media_pause),
                    "Couper l'alarme",
                    mutePi
                ).build()
            )
            .build()
        nm.notify(ID_ALERT, n)

        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
            audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            if (Build.VERSION.SDK_INT >= 28) isLooping = true
            play()
        }
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0))
    }

    private fun stopAlert() {
        ringtone?.stop()
        ringtone = null
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)?.cancel()
        nm.cancel(ID_ALERT)
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        stopAlert()
        if (blocked) {
            blocked = false
            io.execute { RootCharger.setCharging(true) }
        }
        io.shutdown()
        super.onDestroy()
    }
}
