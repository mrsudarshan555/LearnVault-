package app.learnvault

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.learnvault.data.FocusSession
import app.learnvault.data.FocusStore

/**
 * The Focus session engine (what Mindful's FocusSessionService and Curbox's FocusModeBlocker do): a foreground service, so the
 * session keeps running when the Focus screen is closed or the app is swiped away.
 * Every second it (1) moves the session on (focus -> break -> focus -> done, break pauses the rules), (2) keeps one ongoing
 * notification with a live countdown (or count-up for the stopwatch), (3) plays the start / break / end sounds, vibrates,
 * and plays the brown noise only in focus blocks, (4) if Accessibility is OFF, still watches the front app through Usage access
 * (the way Mindful does) and sends a blocked app back to LearnVault.
 */
class FocusService : Service() {
    private val h = Handler(Looper.getMainLooper())
    private var lastKey = ""
    private var lastPaused = false
    private var lastNotifAt = 0L
    private var lastBackAt = 0L
    private var cur = ""
    private val loop = object : Runnable {
        override fun run() {
            try { step() } catch (e: Throwable) { RLog.add("focus service: " + e.javaClass.simpleName) }
            h.postDelayed(this, 1000L)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val run = FocusStore.readRun(this)
        if (run == null || run.optBoolean("done", false)) {
            startFg(note("Focus", "Session finished", 0L, false, false))     // startForegroundService must be answered
            stopSelf()
            return START_NOT_STICKY
        }
        startFg(note("Focus", "Focus session is running", 0L, false, false))
        lastKey = ""
        h.removeCallbacks(loop)
        h.post(loop)
        return START_STICKY
    }

    override fun onDestroy() {
        h.removeCallbacks(loop)
        FocusNoise.stop()
        try { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(NID) } catch (e: Throwable) { }
        super.onDestroy()
    }

    private fun startFg(n: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NID, n)
        } catch (e: Throwable) { RLog.add("focus service: startForeground failed") }
    }

    private fun note(title: String, text: String, whenMs: Long, countDown: Boolean, chrono: Boolean): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            try { nm.createNotificationChannel(NotificationChannel(CH, "Focus session timer", NotificationManager.IMPORTANCE_LOW)) } catch (e: Throwable) { }
        }
        val open = PendingIntent.getActivity(
            this, 4419, packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP) ?: Intent(),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(text)
            .setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
        if (chrono && whenMs > 0L) {
            b.setWhen(whenMs).setShowWhen(true).setUsesChronometer(true)
            if (Build.VERSION.SDK_INT >= 24) b.setChronometerCountDown(countDown)
        } else b.setShowWhen(false).setUsesChronometer(false)
        return b.build()
    }

    private fun step() {
        val run = FocusStore.readRun(this)
        if (run == null) { stopSelf(); return }
        if (!run.optBoolean("done", false)) FocusSession.tick(this)
        val v = FocusSession.state(this)
        if (!v.optBoolean("on", false)) { stopSelf(); return }
        val done = v.optBoolean("done", false)
        val paused = v.optBoolean("paused", false)
        val label = v.optString("label", "Focus")
        val i = FocusStore.readRun(this)?.optInt("i", 0) ?: 0
        val key = (if (done) "done" else label) + "#" + i
        val vib = run.optBoolean("vib", true)
        val noise = run.optBoolean("noise", false)

        if (key != lastKey) {
            val first = lastKey.isEmpty()
            lastKey = key
            if (done) {
                FocusNoise.stop()
                FocusSfx.play(this, "done"); if (vib) buzz()
                FocusGuard.post(this, "Focus session finished", "Well done. Your focus rules are off now.")
                (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(NID)
                stopForeground(true)
                stopSelf()
                return
            }
            if (!first) {
                if (label == "Break") FocusSfx.play(this, "break") else FocusSfx.play(this, "start")
                if (vib) buzz()
            }
            lastNotifAt = 0L
        }

        val inFocus = !paused && (label == "Focus" || label == "Stopwatch")
        if (noise && inFocus) FocusNoise.start(FocusSession.cfg(this).optString("beat", "BROWN_NOISE")) else FocusNoise.stop()

        val now = System.currentTimeMillis()
        if (paused != lastPaused) { lastPaused = paused; lastNotifAt = 0L }
        if (now - lastNotifAt > 30_000L) {
            lastNotifAt = now
            val left = v.optLong("left_ms", 0L)
            val sw = v.optString("mode") == "sw" && label == "Stopwatch"
            val n = when {
                paused -> note("Focus: paused", v.optString("next"), 0L, false, false)
                sw -> note("Focus: counting up", v.optString("next"), now - FocusSession.focusMs(run, now), false, true)
                else -> note(if (label == "Break") "Break" else "Focus", v.optString("next"), now + left, true, true)
            }
            try { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NID, n) } catch (e: Throwable) { }
        }

        if (!paused && label != "Break") watchFront()
    }

    /** Fallback when Accessibility is off: read the front app from Usage access and send a blocked one back to LearnVault. */
    private fun watchFront() {
        if (ReelWatcher.connected || !FocusGuard.active(this) || !usageGranted(this)) return
        try {
            val um = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val now = System.currentTimeMillis()
            val ev = um.queryEvents(now - 6000L, now)
            val e = UsageEvents.Event()
            while (ev.hasNextEvent()) {
                ev.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND) cur = e.packageName ?: cur
            }
        } catch (e: Throwable) { return }
        val pk = cur
        if (pk.isEmpty() || pk == packageName) return
        val why = FocusGuard.check(this, pk) ?: return
        if (nowMs() - lastBackAt < 1500L) return
        lastBackAt = nowMs()
        RLog.add("focus service: $pk closed ($why)")
        try {
            val i = packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (i != null) startActivity(i)
            cur = packageName
        } catch (e: Throwable) { }
    }

    private fun nowMs() = System.currentTimeMillis()

    @Suppress("DEPRECATION")
    private fun buzz() {
        try {
            val vb = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) vb.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
            else vb.vibrate(longArrayOf(0, 300, 150, 300), -1)
        } catch (e: Throwable) { }
    }

    companion object {
        const val NID = 4418
        const val CH = "lv_focus_run"

        fun usageGranted(ctx: Context): Boolean = try {
            val ao = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val m = if (Build.VERSION.SDK_INT >= 29) ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            else @Suppress("DEPRECATION") ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
            m == AppOpsManager.MODE_ALLOWED
        } catch (e: Throwable) { false }

        fun start(ctx: Context) {
            try { ContextCompat.startForegroundService(ctx.applicationContext, Intent(ctx.applicationContext, FocusService::class.java)) } catch (e: Throwable) { RLog.add("focus service: start refused") }
        }

        fun stop(ctx: Context) {
            FocusNoise.stop()
            try { ctx.applicationContext.stopService(Intent(ctx.applicationContext, FocusService::class.java)) } catch (e: Throwable) { }
        }

        /** After a reboot or when the app wakes: a session that is still running gets its service back. */
        fun resumeIfRunning(ctx: Context) {
            val r = FocusStore.readRun(ctx) ?: return
            if (!r.optBoolean("done", false)) start(ctx)
        }
    }
}
