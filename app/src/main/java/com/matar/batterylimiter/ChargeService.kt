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

/**
 * Économie d'énergie : sur batterie, le service ne reçoit AUCUN événement de niveau
 * (seuls branchement/débranchement l'intéressent). Le niveau n'est surveillé que
 * pendant que le chargeur est branché, et la notification n'est mise à jour que
 * lorsque le pourcentage change réellement.
 */
class ChargeService : Service() {

    companion object {
        const val ACTION_MUTE = "com.matar.batterylimiter.MUTE"
        const val ACTION_TEST = "com.matar.batterylimiter.TEST"

        /** Vrai tant que le service tourne dans ce processus. */
        @Volatile var running = false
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

        fun test(c: Context) {
            c.startForegroundService(
                Intent(c, ChargeService::class.java).setAction(ACTION_TEST)
            )
        }
    }

    private var ringtone: Ringtone? = null
    private var alerting = false
    private var muted = false
    private var hibernated = false
    private var batteryRegistered = false
    private var lastPct = -1
    private var lastPlugged = false
    private var lastLimit = -1
    private val main = Handler(Looper.getMainLooper())

    private val nm by lazy { getSystemService(NotificationManager::class.java) }
    private val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = handle(i)
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_POWER_CONNECTED) watchBattery() else onUnplugged()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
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
        registerReceiver(
            powerReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
        )
        Watchdog.schedule(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TEST) {
            val p = registerReceiver(null, batteryFilter)?.let { percent(it) } ?: 0
            startAlert(p.coerceAtLeast(0), Prefs.limit(this))
            main.postDelayed({
                stopAlert()
                if (!Prefs.enabled(this)) stopSelf()
            }, 8000)
            return START_STICKY
        }
        if (intent?.action == ACTION_MUTE) {
            muted = true
            stopAlert()
            return START_STICKY
        }
        // (Re)démarrage : relire les réglages et réévaluer l'état actuel.
        muted = false
        lastPct = -1
        val sticky = registerReceiver(null, batteryFilter)
        if (sticky != null && sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
            watchBattery()
        } else {
            onUnplugged()
        }
        return START_STICKY
    }

    private fun percent(i: Intent): Int {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        return if (level < 0 || scale <= 0) -1 else level * 100 / scale
    }

    /** Branché : on écoute le niveau de batterie. */
    private fun watchBattery() {
        if (!batteryRegistered) {
            registerReceiver(batteryReceiver, batteryFilter) // livre aussitôt l'état courant
            batteryRegistered = true
        } else {
            registerReceiver(null, batteryFilter)?.let { handle(it) }
        }
    }

    /** Débranché : on arrête d'écouter le niveau. */
    private fun onUnplugged() {
        if (batteryRegistered) {
            unregisterReceiver(batteryReceiver)
            batteryRegistered = false
        }
        stopAlert()
        muted = false
        hibernated = false
        registerReceiver(null, batteryFilter)?.let {
            val pct = percent(it)
            if (pct >= 0) updateStatus(pct, false, Prefs.limit(this))
        }
    }

    private fun handle(i: Intent) {
        val pct = percent(i)
        if (pct < 0) return
        val plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val limit = Prefs.limit(this)
        updateStatus(pct, plugged, limit)

        if (!plugged) {
            hibernated = false
        } else if (Prefs.hibernate(this) && !hibernated) {
            hibernated = true // une seule fois par branchement
            val ctx = applicationContext
            Thread { Hibernator.run(ctx) }.start()
        }

        if (plugged && pct >= limit) {
            if (!muted) startAlert(pct, limit)
        } else {
            stopAlert()
            muted = false
        }
    }

    private fun updateStatus(pct: Int, plugged: Boolean, limit: Int) {
        if (pct == lastPct && plugged == lastPlugged && limit == lastLimit) return
        lastPct = pct
        lastPlugged = plugged
        lastLimit = limit
        val state = if (plugged) "branché" else "sur batterie"
        nm.notify(ID_STATUS, statusNotification("Batterie $pct % • $state • limite $limit %"))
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
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openAppIntent())
            .build()

    private fun startAlert(pct: Int, limit: Int) {
        if (alerting) return
        alerting = true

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
        if (!alerting) return
        alerting = false
        ringtone?.stop()
        ringtone = null
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)?.cancel()
        nm.cancel(ID_ALERT)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (Prefs.enabled(this)) {
            try {
                start(applicationContext)
            } catch (e: Exception) {
            }
        }
    }

    override fun onDestroy() {
        running = false
        main.removeCallbacksAndMessages(null)
        unregisterReceiver(powerReceiver)
        if (batteryRegistered) {
            unregisterReceiver(batteryReceiver)
            batteryRegistered = false
        }
        stopAlert()
        super.onDestroy()
    }
}
