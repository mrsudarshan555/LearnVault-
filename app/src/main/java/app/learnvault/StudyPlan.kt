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
import org.json.JSONObject
import java.util.Calendar

/**
 * The learner's study routine ("30 days, every day 6 to 8 pm, day 1 lesson 1 ...").
 * Plan JSON: {title, start:"yyyy-MM-dd", days:N, sessions:[{subject, from:"HH:mm", to:"HH:mm", items:["day 1 topic", ...]}]}
 * Only ONE alarm is set at a time (the next session). When it rings it sets the next one. Boot sets it again.
 */
object StudyPlan {
    private const val KEY = "study_plan"
    private const val REQ = 4101

    private fun sp(ctx: Context) = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    fun get(ctx: Context): JSONObject? = try { sp(ctx).getString(KEY, null)?.let { JSONObject(it) } } catch (e: Exception) { null }

    /** Returns null when the plan is fine and has been saved, or a short error for the AI to read out. */
    fun save(ctx: Context, plan: JSONObject): String? {
        val start = plan.optString("start")
        val days = plan.optInt("days", 0)
        val ss = plan.optJSONArray("sessions")
        if (parseDay(start) == null) return "start_date must look like 2026-11-17"
        if (days !in 1..366) return "days must be between 1 and 366"
        if (ss == null || ss.length() == 0) return "at least one session is needed"
        for (i in 0 until ss.length()) {
            val s = ss.optJSONObject(i) ?: return "bad session"
            if (minutes(s.optString("from")) < 0 || minutes(s.optString("to")) < 0) return "times must look like 18:00"
            if (s.optString("subject").isBlank()) return "every session needs a subject"
        }
        sp(ctx).edit().putString(KEY, plan.toString()).apply()
        scheduleNext(ctx)
        return null
    }

    fun cancel(ctx: Context) {
        sp(ctx).edit().remove(KEY).apply()
        (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(ctx, 0, 0))
    }

    private fun pi(ctx: Context, day: Int, idx: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, REQ, Intent(ctx, StudyPlanReceiver::class.java).putExtra("day", day).putExtra("idx", idx),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun parseDay(s: String): Calendar? = try {
        val p = s.split("-"); Calendar.getInstance().apply {
            clear(); set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 0, 0, 0)
        }
    } catch (e: Exception) { null }

    private fun minutes(t: String): Int = try {
        val p = t.trim().split(":"); val h = p[0].toInt(); val m = p[1].toInt()
        if (h in 0..23 && m in 0..59) h * 60 + m else -1
    } catch (e: Exception) { -1 }

    private fun at(base: Calendar, dayOffset: Int, min: Int): Long = (base.clone() as Calendar).apply {
        add(Calendar.DAY_OF_YEAR, dayOffset); set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60)
    }.timeInMillis

    /** Sets the one alarm for the next session that has not started yet. */
    fun scheduleNext(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val plan = get(ctx) ?: return
        val base = parseDay(plan.optString("start")) ?: return
        val days = plan.optInt("days", 0); val ss = plan.optJSONArray("sessions") ?: return
        val now = System.currentTimeMillis()
        var bestT = Long.MAX_VALUE; var bd = -1; var bi = -1
        for (d in 0 until days) for (i in 0 until ss.length()) {
            val m = minutes(ss.getJSONObject(i).optString("from")); if (m < 0) continue
            val t = at(base, d, m)
            if (t > now + 2000 && t < bestT) { bestT = t; bd = d; bi = i }
        }
        am.cancel(pi(ctx, 0, 0))
        if (bd < 0) return
        val p = pi(ctx, bd, bi)
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bestT, p)
            else am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bestT, p)
        } catch (e: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, bestT, p) }
    }

    fun ring(ctx: Context, day: Int, idx: Int) {
        val plan = get(ctx)
        val s = plan?.optJSONArray("sessions")?.optJSONObject(idx)
        if (plan != null && s != null) {
            val items = s.optJSONArray("items")
            val topic = items?.optString(day).orEmpty()
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("lv_plan", "Study routine", NotificationManager.IMPORTANCE_HIGH))
            val open = PendingIntent.getActivity(
                ctx, 4102, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val title = s.optString("subject") + " · " + s.optString("from") + " to " + s.optString("to")
            val text = (if (topic.isBlank()) "" else topic + "  ·  ") + "Day " + (day + 1) + " of " + plan.optInt("days")
            val n = NotificationCompat.Builder(ctx, "lv_plan")
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open).setAutoCancel(true).build()
            try { nm.notify(4200 + idx, n) } catch (e: Exception) { }
        }
        scheduleNext(ctx)
    }

    /** What the AI and the Settings page read: today first, then the whole plan. */
    fun describe(ctx: Context): JSONObject {
        val plan = get(ctx) ?: return JSONObject().put("has_plan", false)
        return JSONObject().put("has_plan", true).put("plan", plan)
    }
}

class StudyPlanReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { StudyPlan.ring(c, i.getIntExtra("day", 0), i.getIntExtra("idx", 0)) }
}
