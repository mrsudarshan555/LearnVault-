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
    private fun hour(t: String): Int = when (t) { "8 AM" -> 8; "1 PM" -> 13; "6 PM" -> 18; "9 PM" -> 21; else -> -1 }

    private fun alarmIntent(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 77, Intent(ctx, ReminderReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val h = hour(Store(ctx).rtime)
        am.cancel(alarmIntent(ctx))
        if (h < 0) return
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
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
        try { nm.notify(1001, b.build()) } catch (e: Exception) { }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) { Reminder.notifyDue(c) }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent?) { Reminder.schedule(c); StudyPlan.scheduleNext(c) }
}
