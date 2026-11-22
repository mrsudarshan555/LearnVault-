package app.learnvault

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Single alarms that do not belong to a study routine ("tomorrow 6 am, Bharat is on").
 * One alarm: {id, time:"HH:mm", date:"yyyy-MM-dd" (one time) | days:[1..7] (1 = Monday ... 7 = Sunday, repeats) | at:epochMillis (snooze),
 *             label, speak (optional sentence to say), snooze:true}
 * Only the NEXT alarm is given to the phone (setAlarmClock). When it rings, the next one is set. Boot sets it again.
 */
object Alarms {
    private const val KEY = "alarms"
    private const val NEXT = "alarm_next_id"
    private const val REQ = 4103

    private fun sp(ctx: Context) = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    @Synchronized fun all(ctx: Context): JSONArray = try { JSONArray(sp(ctx).getString(KEY, "[]")) } catch (e: Exception) { JSONArray() }
    @Synchronized private fun put(ctx: Context, a: JSONArray) { sp(ctx).edit().putString(KEY, a.toString()).apply() }

    private fun minutes(t: String): Int = try {
        val p = t.trim().split(":"); val h = p[0].toInt(); val m = p[1].toInt()
        if (h in 0..23 && m in 0..59) h * 60 + m else -1
    } catch (e: Exception) { -1 }

    private fun dayStart(s: String): Calendar? = try {
        val p = s.split("-"); Calendar.getInstance().apply { clear(); set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 0, 0, 0) }
    } catch (e: Exception) { null }

    private fun fmtDate(c: Calendar) = String.format("%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

    /** The next moment this alarm rings after [now], or null when it will never ring again. */
    fun nextTime(a: JSONObject, now: Long): Long? {
        if (a.has("at")) { val t = a.optLong("at"); return if (t > now + 1000) t else null }
        val m = minutes(a.optString("time")); if (m < 0) return null
        val date = a.optString("date")
        if (date.isNotBlank()) {
            val c = dayStart(date) ?: return null
            c.set(Calendar.HOUR_OF_DAY, m / 60); c.set(Calendar.MINUTE, m % 60)
            return if (c.timeInMillis > now + 1000) c.timeInMillis else null
        }
        val days = a.optJSONArray("days") ?: return null
        val set = HashSet<Int>(); for (i in 0 until days.length()) set.add(days.optInt(i))
        for (off in 0..7) {
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, off); set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            val mon1 = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1      // Calendar: Sunday = 1 ... -> Monday = 1 ... Sunday = 7
            if (mon1 in set && c.timeInMillis > now + 1000) return c.timeInMillis
        }
        return null
    }

    /** Adds one alarm. Returns {ok:true,id,rings_at} or {ok:false,error}. */
    fun set(ctx: Context, j: JSONObject): JSONObject {
        val time = j.optString("time").trim()
        val m = minutes(time)
        val label = j.optString("label").trim().take(60)
        val speak = j.optString("speak").trim().take(240)
        val now = System.currentTimeMillis()
        val a = JSONObject()
        if (j.has("at")) { a.put("at", j.optLong("at")) }
        else {
            if (m < 0) return JSONObject().put("ok", false).put("error", "time must look like 06:00 (24 hour)")
            a.put("time", String.format("%02d:%02d", m / 60, m % 60))
            val days = j.optJSONArray("days")
            val date = j.optString("date").trim()
            if (days != null && days.length() > 0) {
                val d = JSONArray(); for (i in 0 until days.length()) { val x = days.optInt(i); if (x in 1..7 && !contains(d, x)) d.put(x) }
                if (d.length() == 0) return JSONObject().put("ok", false).put("error", "days must be numbers 1 (Monday) to 7 (Sunday)")
                a.put("days", d)
            } else {
                // a date was given: use it; no date: the next time this clock time comes
                val c = if (date.isNotBlank()) (dayStart(date) ?: return JSONObject().put("ok", false).put("error", "date must look like 2026-11-18")) else Calendar.getInstance()
                if (date.isBlank()) {
                    c.set(Calendar.HOUR_OF_DAY, m / 60); c.set(Calendar.MINUTE, m % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
                    if (c.timeInMillis <= now + 1000) c.add(Calendar.DAY_OF_YEAR, 1)
                }
                a.put("date", fmtDate(c))
            }
        }
        if (nextTime(a, now) == null) return JSONObject().put("ok", false).put("error", "that time has already passed")
        val id = sp(ctx).getInt(NEXT, 1); sp(ctx).edit().putInt(NEXT, id + 1).apply()
        a.put("id", id).put("label", label).put("speak", speak)
        if (j.optBoolean("snooze")) a.put("snooze", true)
        val list = all(ctx).put(a); put(ctx, list)
        scheduleNext(ctx)
        AlarmVoice.prepareAsync(ctx)
        return JSONObject().put("ok", true).put("id", id).put("rings_at", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(nextTime(a, now)!!)))
            .put("exact", canExact(ctx))
    }

    private fun contains(a: JSONArray, v: Int): Boolean { for (i in 0 until a.length()) if (a.optInt(i) == v) return true; return false }

    /** id = "all" removes every alarm. Returns how many were removed. */
    fun cancel(ctx: Context, id: String): Int {
        val a = all(ctx); val keep = JSONArray(); var n = 0
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            if (id == "all" || x.optInt("id").toString() == id) n++ else keep.put(x)
        }
        put(ctx, keep); scheduleNext(ctx); return n
    }

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    /** The list the AI and the page read (snooze copies are hidden). */
    fun describe(ctx: Context): JSONArray {
        val out = JSONArray(); val now = System.currentTimeMillis()
        val a = all(ctx)
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i); if (x.optBoolean("snooze")) continue
            val t = nextTime(x, now) ?: continue
            out.put(JSONObject().put("id", x.optInt("id")).put("time", x.optString("time")).put("label", x.optString("label"))
                .put("repeats_days", x.optJSONArray("days") ?: JSONArray()).put("next", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(t))))
        }
        return out
    }

    /** Gives the phone the earliest next alarm (and forgets one-time alarms that are over). */
    fun scheduleNext(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val a = all(ctx); val keep = JSONArray()
        var bestT = Long.MAX_VALUE; var bestId = -1
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            val t = nextTime(x, now) ?: continue            // finished one-time alarm: dropped
            keep.put(x)
            if (t < bestT) { bestT = t; bestId = x.optInt("id") }
        }
        if (keep.length() != a.length()) put(ctx, keep)
        am.cancel(pi(ctx, 0))
        if (bestId < 0) { sp(ctx).edit().putLong("due_t", 0L).apply(); return }
        // remember what the phone was told, so a later look can tell "it rang" from "it never rang"
        val oldDue = sp(ctx).getLong("due_t", 0L)
        if (oldDue != bestT) sp(ctx).edit().putLong("due_t", bestT).putLong("due_prev", if (oldDue in 1 until now) oldDue else sp(ctx).getLong("due_prev", 0L)).apply()
        setClock(ctx, bestT, pi(ctx, bestId))
    }

    private fun pi(ctx: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        ctx, REQ, Intent(ctx, AlarmReceiver::class.java).putExtra("id", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /**
     * setAlarmClock: rings on time even in Doze and shows the clock icon in the status bar.
     * Android 12+ without the "exact alarms" permission: falls back to a normal (maybe late) alarm; returns false then.
     */
    fun setClock(ctx: Context, t: Long, p: PendingIntent): Boolean {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getActivity(ctx, 4105, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return try {
            if (!canExact(ctx)) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p); false }
            else { am.setAlarmClock(AlarmManager.AlarmClockInfo(t, show), p); true }
        } catch (e: SecurityException) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, p) } catch (e2: Exception) { }
            false
        }
    }

    /** If an alarm time passed and the phone never rang it (the app was stopped by the phone), returns that time once; else null. */
    fun missedTime(ctx: Context): Long? {
        val p = sp(ctx); val now = System.currentTimeMillis()
        val due = p.getLong("due_t", 0L); val rang = p.getLong("rang_t", 0L)
        if (due <= 0L || now < due + 90_000L) return null
        if (rang >= due - 2000L) return null
        if (p.getLong("missed_shown", 0L) == due) return null
        p.edit().putLong("missed_shown", due).apply()
        return due
    }

    /** Called by the phone when an alarm of this file rings. */
    fun ring(ctx: Context, id: Int) {
        sp(ctx).edit().putLong("rang_t", System.currentTimeMillis()).apply()
        val a = all(ctx); var found: JSONObject? = null
        for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (x.optInt("id") == id) found = x }
        val x = found
        scheduleNext(ctx)                                      // the next one (this one-time alarm is dropped by scheduleNext once it is over)
        if (x == null) return
        val label = x.optString("label")
        val speak = x.optString("speak").ifBlank { AlarmVoice.sentence(ctx, label, "") }
        AlarmService.start(ctx, label.ifBlank { AlarmVoice.words(ctx).alarm }, x.optString("time"), speak)
        // a one-time alarm that just rang is finished
        if (x.has("at") || x.optString("date").isNotBlank()) { val l = all(ctx); val k = JSONArray(); for (i in 0 until l.length()) if (l.getJSONObject(i).optInt("id") != id) k.put(l.getJSONObject(i)); put(ctx, k) }
    }

    /** "5 minutes later": a hidden one-time copy. */
    fun snooze(ctx: Context, label: String, speak: String, minutes: Int = 5) {
        set(ctx, JSONObject().put("at", System.currentTimeMillis() + minutes * 60_000L).put("label", label).put("speak", speak).put("snooze", true))
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Alarms.ring(c, i.getIntExtra("id", -1)) }
}
