package app.learnvault

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Keeps the phone lock alive on its own, even when the Accessibility service is off or the app is closed.
 * It listens for "screen on" and "unlocked" and, while a rule is on, asks the device admin to lock again within a few milliseconds.
 * It runs only while at least one lock rule is set (see [sync]) and comes back after a restart.
 */
class LockService : Service() {
    companion object {
        private const val CH = "lv_lock_svc"
        private const val NID = 4310
        @Volatile var running = false

        private fun revivePi(app: Context): PendingIntent = PendingIntent.getBroadcast(
            app, 4313, Intent(app, LockReviveReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        /** Watchdog: if the service is killed (swipe from Recents, battery manager), this alarm brings it back. Never throws. */
        fun scheduleRevive(ctx: Context, delayMs: Long) {
            val app = ctx.applicationContext
            try {
                val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val at = System.currentTimeMillis() + delayMs
                // an EXACT alarm may start a foreground service from the background (Android 12+); a normal one may not
                val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
                if (exact && Build.VERSION.SDK_INT >= 23) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, revivePi(app))
                else if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, revivePi(app))
                else am.set(AlarmManager.RTC_WAKEUP, at, revivePi(app))
            } catch (e: Throwable) { }
        }

        fun cancelRevive(ctx: Context) {
            val app = ctx.applicationContext
            try { (app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.cancel(revivePi(app)) } catch (e: Throwable) { }
        }

        /** Starts the service when a lock rule exists, stops it when none does. Safe to call from anywhere; never throws. */
        fun sync(ctx: Context) {
            val app = ctx.applicationContext
            try {
                if (StudyLock.hasAnyRule(app)) {
                    ContextCompat.startForegroundService(app, Intent(app, LockService::class.java))
                } else {
                    cancelRevive(app)
                    if (running) app.stopService(Intent(app, LockService::class.java))
                }
            } catch (e: Throwable) {
                RLog.add("lock service could not start: " + (e.message ?: e.javaClass.simpleName))
            }
        }
    }

    private val h = Handler(Looper.getMainLooper())
    private var rxOn = false

    private val rx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            when (i?.action) {
                Intent.ACTION_USER_PRESENT -> { burst(true); startTick() }
                Intent.ACTION_SCREEN_ON -> {
                    burst(false); startTick()
                    // the lock screen is showing: put the "ask the AI to call" screen over it (once per screen-on, so the learner can still go back to unlock)
                    h.postDelayed({ try { StudyLock.showHelper(this@LockService) } catch (e: Throwable) { } }, 450)
                }
                Intent.ACTION_SCREEN_OFF -> h.removeCallbacksAndMessages(null)
            }
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive != true) return
            try { StudyLock.fastLock(this@LockService, false) } catch (e: Throwable) { }
            h.postDelayed(this, if (StudyLock.activeNow(this@LockService)) 250L else 8000L)
        }
    }

    /** Right after an unlock: try again and again in the first moments, so the home screen is never usable. */
    private fun burst(unlocked: Boolean) {
        for (d in longArrayOf(0, 8, 16, 25, 35, 50, 65, 80, 100, 125, 150, 180, 220, 270, 330, 400, 500, 650, 800, 1000, 1300, 1700, 2300, 3500, 5000)) {
            h.postDelayed({ try { StudyLock.fastLock(this, unlocked) } catch (e: Throwable) { } }, d)
        }
    }

    private fun startTick() { h.removeCallbacks(tick); h.postDelayed(tick, 250) }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        startFg()
        if (!rxOn) {
            try {
                ContextCompat.registerReceiver(this, rx, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_USER_PRESENT)
                }, ContextCompat.RECEIVER_NOT_EXPORTED)
                rxOn = true
            } catch (e: Throwable) { RLog.add("lock service: receiver failed") }
        }
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm?.isInteractive == true) { burst(false); startTick() }
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        startFg()     // every startForegroundService() call must be answered by startForeground()
        if (!StudyLock.hasAnyRule(this)) { cancelRevive(this); stopSelf(); return START_NOT_STICKY }
        scheduleRevive(this, 60_000L)     // watchdog: if this service dies, the alarm starts it again within a minute
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // the app was swiped away from Recents: come back at once while a rule is on
        if (StudyLock.hasAnyRule(this)) { scheduleRevive(this, 1500L); try { sync(this) } catch (e: Throwable) { } }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        if (StudyLock.hasAnyRule(this)) scheduleRevive(this, 2000L)
        running = false
        h.removeCallbacksAndMessages(null)
        if (rxOn) { try { unregisterReceiver(rx) } catch (e: Throwable) { }; rxOn = false }
        super.onDestroy()
    }

    private fun startFg() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            try { nm?.createNotificationChannel(NotificationChannel(CH, "Phone lock service", NotificationManager.IMPORTANCE_MIN)) } catch (e: Throwable) { }
        }
        val open = PendingIntent.getActivity(
            this, 4312, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n: Notification = androidx.core.app.NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle("LearnVault phone lock")
            .setContentText("Watching: the phone locks again after each unlock while a rule is on.")
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setShowWhen(false)
            .setContentIntent(open)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(NID, n)
        } catch (e: Throwable) { RLog.add("lock service: startForeground failed") }
    }
}


/** Fired by the watchdog alarm: starts [LockService] again if a lock rule is still on. */
class LockReviveReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context?, i: Intent?) {
        c ?: return
        try { LockService.sync(c) } catch (e: Throwable) { }
    }
}
