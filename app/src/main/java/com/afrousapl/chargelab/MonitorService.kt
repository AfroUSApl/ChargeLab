package com.afrousapl.chargelab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager

/**
 * Foreground service: samples the battery, keeps the current session, saves it to history
 * on unplug, posts the live notification and fires alerts. While unplugged it idles with a
 * slow refresh so it can auto-start a session the moment a charger is connected.
 */
class MonitorService : Service() {

    companion object {
        const val ACTION_STOP = "com.afrousapl.chargelab.STOP"
        private const val CH_LIVE = "live"
        private const val CH_IDLE = "idle"
        private const val CH_ALERT = "alerts"
        private const val ID_FG = 1

        fun start(ctx: Context) {
            try {
                ctx.startForegroundService(Intent(ctx, MonitorService::class.java))
            } catch (_: Exception) {
            }
        }

        fun stop(ctx: Context) {
            try {
                ctx.startService(Intent(ctx, MonitorService::class.java).setAction(ACTION_STOP))
            } catch (_: Exception) {
            }
        }
    }

    private lateinit var prefs: Prefs
    private lateinit var reader: BatteryReader
    private lateinit var nm: NotificationManager
    private val main = Handler(Looper.getMainLooper())
    private var thread: HandlerThread? = null
    private var bg: Handler? = null
    private var lastNotify = 0L
    private var lastPlugged = -1
    private var overlay: Overlay? = null
    private var pm: PowerManager? = null

    private val tick = object : Runnable {
        override fun run() {
            val s = try {
                reader.read()
            } catch (e: Exception) {
                null
            }
            if (s != null) main.post { handle(s) }
            val delay = if (s != null && s.plugged > 0) prefs.intervalMs.toLong() else 10_000L
            bg?.postDelayed(this, delay)
        }
    }

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            bg?.removeCallbacks(tick)
            bg?.postDelayed(tick, 300)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        reader = BatteryReader(this, prefs)
        nm = getSystemService(NotificationManager::class.java)
        createChannels()
        pm = getSystemService(PowerManager::class.java)
        overlay = Overlay(this, prefs)
        // 0x40000000 = ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE (Android 14+)
        if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(ID_FG, buildIdle(null), 0x40000000)
        else startForeground(ID_FG, buildIdle(null))
        Monitor.running = true
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(powerReceiver, f, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(powerReceiver, f)
        val t = HandlerThread("ChargeLabSampler")
        t.start()
        thread = t
        bg = Handler(t.looper)
        bg?.post(tick)
        Monitor.changed()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(powerReceiver)
        } catch (_: Exception) {
        }
        bg?.removeCallbacksAndMessages(null)
        thread?.quitSafely()
        finishSession()
        overlay?.hide()
        Overlay.status = "Monitor service not running"
        Drain.save(this)
        Monitor.running = false
        Monitor.smoothW = Double.NaN
        Monitor.changed()
        ChargeWidget.push(this, Monitor.last, Double.NaN, true)
        ChargeTile.request(this, true)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** Rotation / fold / resolution change: keep the overlay bubble on screen. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        main.postDelayed({ overlay?.reposition() }, 150)
        main.postDelayed({ overlay?.reposition() }, 800)
    }

    // ---- main-thread logic ----

    private fun handle(s: Sample) {
        if (!Monitor.running) return
        Monitor.last = s
        Monitor.smoothW = if (!prefs.smoothing || Monitor.smoothW.isNaN() || s.watt.isNaN()) s.watt
        else Monitor.smoothW * 0.6 + s.watt * 0.4

        if (s.plugged > 0) {
            var ses = Monitor.session
            if (ses == null) {
                ses = Session(s.t, s.pct)
                if (prefs.rememberCharger) ses.name = prefs.lastCharger
                Monitor.session = ses
                if (Drain.active) {
                    Drain.save(this)
                    Monitor.lastDrain = Drain.summary()
                }
                Drain.clearSaved(this)
            }
            ses.add(s)
            checkAlerts(s, ses)
        } else {
            finishSession()
            Drain.add(this, s, pm?.isInteractive ?: true)
        }
        overlay?.update(s, Monitor.smoothW)
        ChargeWidget.push(this, s, Monitor.smoothW, s.plugged != lastPlugged)
        ChargeTile.request(this, s.plugged != lastPlugged)

        val now = System.currentTimeMillis()
        if (now - lastNotify >= 2000 || s.plugged != lastPlugged) {
            lastNotify = now
            lastPlugged = s.plugged
            nm.notify(ID_FG, if (s.plugged > 0) buildLive(s) else buildIdle(s))
        }
        Monitor.changed()
        Updater.backgroundCheck(this, prefs)
    }

    private fun finishSession() {
        val ses = Monitor.session ?: return
        Monitor.session = null
        if (ses.durationMs >= 60_000 && ses.pts.size >= 5) History.save(this, ses)
    }

    private fun checkAlerts(s: Sample, ses: Session) {
        if (prefs.tempAlert && !s.battTemp.isNaN()) {
            if (!ses.tempAlerted && s.battTemp >= prefs.tempLimit) {
                ses.tempAlerted = true
                alert(2, "Battery is hot: ${fmt(s.battTemp, 1)} °C", "Consider unplugging or removing the case.")
            } else if (ses.tempAlerted && s.battTemp < prefs.tempLimit - 2) {
                ses.tempAlerted = false
            }
        }
        if (prefs.targetAlert && !ses.targetAlerted && ses.startPct < prefs.targetPct && s.pct >= prefs.targetPct) {
            ses.targetAlerted = true
            alert(3, "Reached ${s.pct}%", "Your ${prefs.targetPct}% target is reached – you can unplug.")
        }
        if (prefs.fullAlert && !ses.fullAlerted && (s.full || s.pct >= 100)) {
            ses.fullAlerted = true
            alert(4, "Battery full", "Charged ${ses.startPct}% → 100% in ${fmtDur(ses.durationMs)}.")
        }
    }

    // ---- notifications ----

    private fun createChannels() {
        nm.createNotificationChannel(
            NotificationChannel(CH_LIVE, "Live charging", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_IDLE, "Waiting for charger", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERT, "Charging alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
            }
        )
    }

    private fun openIntent(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun stopAction(): Notification.Action {
        val pi = PendingIntent.getService(
            this, 1, Intent(this, MonitorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return Notification.Action.Builder(Icon.createWithResource(this, R.drawable.ic_bolt), "Stop", pi).build()
    }

    private fun buildLive(s: Sample): Notification {
        val ses = Monitor.session
        val w = if (Monitor.smoothW.isNaN()) s.watt else Monitor.smoothW
        val title = "${fmt(w)} W · ${fmt(s.amp)} A · ${s.pct}%"
        val parts = ArrayList<String>()
        if (s.full) parts.add("Full") else if (s.ttfSec > 0) parts.add("Full in ${fmtMin(s.ttfSec)}")
        parts.add("${fmt(s.battTemp, 1)} °C")
        if (ses != null) parts.add(fmtDur(ses.durationMs))
        return Notification.Builder(this, CH_LIVE)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(title)
            .setContentText(parts.joinToString(" · "))
            .setSubText(s.charger.ifEmpty { null })
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openIntent())
            .addAction(stopAction())
            .build()
    }

    private fun buildIdle(s: Sample?): Notification {
        val text = if (s == null) "Starting…" else "${s.pct}% · ${fmt(s.battTemp, 1)} °C · auto-starts on plug-in"
        return Notification.Builder(this, CH_IDLE)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle("ChargeLab · waiting for charger")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(openIntent())
            .addAction(stopAction())
            .build()
    }

    private fun alert(id: Int, title: String, text: String) {
        val n = Notification.Builder(this, CH_ALERT)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openIntent())
            .build()
        nm.notify(id, n)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (Prefs(context).autoStart) MonitorService.start(context)
    }
}
