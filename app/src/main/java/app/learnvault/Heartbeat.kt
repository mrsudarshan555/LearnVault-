package app.learnvault

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Service की heartbeat (Regain: BLOCK_SERVICE_HEARTBEAT_CHECK_IN_MS = 15 s).
 * Accessibility service Focus के दौरान हर ~15 s में अपना समय लिखता है. पेज जाँचता है कि वह रुक तो नहीं गया;
 * और service बंद होते ही (onUnbind) एक सूचना भी आती है, ताकि Focus बिना रोक के न चलता रहे.
 */
object Heartbeat {
    private const val K = "svc_beat"
    private const val EVERY = 15000L
    private const val STALE = 45000L
    @Volatile private var last = 0L

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    fun beat(ctx: Context) {
        val n = System.currentTimeMillis()
        if (n - last < EVERY) return
        last = n
        try { sp(ctx).edit().putLong(K, n).apply() } catch (e: Throwable) { }
    }

    /** "ok" = सब ठीक, "stale" = Focus चालू है पर service ने बहुत देर से कुछ नहीं लिखा, "off" = Focus बंद. */
    fun health(ctx: Context): String {
        if (!FocusGuard.active(ctx)) return "off"
        val b = try { sp(ctx).getLong(K, 0L) } catch (e: Throwable) { 0L }
        if (!StudyLock.isAccessibilityOn(ctx)) return "stale"
        return if (b == 0L || System.currentTimeMillis() - b < STALE) "ok" else "stale"
    }

    /** Focus के दौरान service बंद हुआ: सूचना भेजो. */
    fun warn(ctx: Context) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26)
                nm.createNotificationChannel(NotificationChannel("lv_focus_warn", "Focus warnings", NotificationManager.IMPORTANCE_HIGH))
            val pi = android.app.PendingIntent.getActivity(ctx, 77,
                android.content.Intent(ctx, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) android.app.PendingIntent.FLAG_IMMUTABLE else 0))
            val b = if (Build.VERSION.SDK_INT >= 26) android.app.Notification.Builder(ctx, "lv_focus_warn") else @Suppress("DEPRECATION") android.app.Notification.Builder(ctx)
            b.setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("Focus is not being protected")
                .setContentText("The accessibility service stopped. Turn it on again so blocks keep working.")
                .setContentIntent(pi).setAutoCancel(true)
            nm.notify(7701, b.build())
        } catch (e: Throwable) { }
    }
}
