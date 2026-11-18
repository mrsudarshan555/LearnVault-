package app.learnvault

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

        /** Starts the service when a lock rule exists, stops it when none does. Safe to call from anywhere; never throws. */
        fun sync(ctx: Context) {
            val app = ctx.applicationContext
            try {
                if (StudyLock.hasAnyRule(app)) {
                    ContextCompat.startForegroundService(app, Intent(app, LockService::class.java))
                } else if (running) {
                    app.stopService(Intent(app, LockService::class.java))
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
            h.postDelayed(this, if (StudyLock.activeNow(this@LockService)) 700L else 8000L)
        }
    }

    /** Right after an unlock: try again and again in the first moments, so the home screen is never usable. */
    private fun burst(unlocked: Boolean) {
        for (d in longArrayOf(0, 12, 25, 40, 60, 85, 115, 150, 200, 270, 360, 500, 700, 1000, 1500, 2300, 3500)) {
            h.postDelayed({ try { StudyLock.fastLock(this, unlocked) } catch (e: Throwable) { } }, d)
        }
    }

    private fun startTick() { h.removeCallbacks(tick); h.postDelayed(tick, 700) }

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
        if (!StudyLock.hasAnyRule(this)) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onDestroy() {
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
