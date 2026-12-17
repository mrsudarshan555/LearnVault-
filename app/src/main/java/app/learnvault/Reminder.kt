package app.learnvault

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import java.util.Calendar

/** Once a day at the time the learner picked, tells them how many quiz questions are ready. */
object Reminder {
    /** Minutes after midnight for "8 AM", "9:30 PM" and so on (any time the learner typed), or -1 for "Off". */
    private fun minutesOf(t: String): Int {
        val m = Regex("^\\s*(\\d{1,2})(?::(\\d{2}))?\\s*(AM|PM)\\s*$", RegexOption.IGNORE_CASE).find(t) ?: return -1
        var h = m.groupValues[1].toInt(); val mi = m.groupValues[2].ifEmpty { "0" }.toInt()
        if (h !in 1..12 || mi !in 0..59) return -1
        if (h == 12) h = 0
        if (m.groupValues[3].equals("PM", true)) h += 12
        return h * 60 + mi
    }

    private fun alarmIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 77, Intent(ctx, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val h = minutesOf(Store(ctx).rtime)
        am.cancel(alarmIntent(ctx))
        if (h < 0) return
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h / 60); set(Calendar.MINUTE, h % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }
        am.setInexactRepeating(AlarmManager.RTC_WAKEUP, c.timeInMillis, AlarmManager.INTERVAL_DAY, alarmIntent(ctx))
    }

    fun notifyDue(ctx: Context) {
        val st = Store(ctx)
        if (st.rtime == "Off") return
        val n = try {
            val a = JSONArray(st.dues); val now = System.currentTimeMillis()
            (0 until a.length()).count { a.optLong(it) <= now }
        } catch (e: Exception) { 0 }
        if (n <= 0) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("rev", "Revision reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            ctx, 78, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = NotificationCompat.Builder(ctx, "rev")
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("LearnVault")
            .setContentText(if (n == 1) "1 question is ready to revise" else "$n questions are ready to revise")
            .setContentIntent(open).setAutoCancel(true)
        LvNotif.style(ctx, b, "Don't let it fade! 🧠", if (n == 1) "1 question is ready to revise" else "$n questions are ready to revise", R.drawable.n_bg_red)
        try { nm.notify(1001, b.build()) } catch (e: Exception) { }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) { Reminder.notifyDue(c) }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) {
        val a = i?.action ?: return
        // These are protected system broadcasts. A normal app cannot send them, but only these actions may wake this receiver.
        if (a != Intent.ACTION_BOOT_COMPLETED && a != Intent.ACTION_MY_PACKAGE_REPLACED &&
            a != Intent.ACTION_TIME_CHANGED && a != Intent.ACTION_TIMEZONE_CHANGED &&
            a != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED") return
        Reminder.schedule(c); StudyPlan.scheduleNext(c); Alarms.scheduleNext(c); LockService.sync(c)
        try { FocusGuard.onBoot(c) } catch (e: Throwable) { }
        try { FocusSched.scheduleNext(c) } catch (e: Throwable) { }
        try { Bedtime.fire(c) } catch (e: Throwable) { }
        try { DailySummary.fire(c) } catch (e: Throwable) { }
    }
}
