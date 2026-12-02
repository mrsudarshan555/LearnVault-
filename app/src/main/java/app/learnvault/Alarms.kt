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

    private fun fmtDate(c: Calendar) = String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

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
        val skipUntil = a.optLong("skip_until", 0L)                  // "skip the next one": nothing rings up to this moment
        for (off in 0..14) {
            val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, off); set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            val mon1 = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1      // Calendar: Sunday = 1 ... -> Monday = 1 ... Sunday = 7
            if (mon1 in set && c.timeInMillis > now + 1000 && c.timeInMillis > skipUntil) return c.timeInMillis
        }
        return null
    }

    /** The most alarms that can exist at once. Stops a runaway loop (one alarm after another) from filling the phone. */
    private const val MAX_ALARMS = 200
    /** The most alarms one set_alarm_series call may make. */
    private const val MAX_SERIES = 120

    private fun err(m: String): JSONObject = JSONObject().put("ok", false).put("error", m)

    private fun todayStart(): Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    /**
     * Many alarms in ONE call, at any time and on any day:
     *  - "every 2 minutes from 12:00 to 12:44"            -> from, to, every_minutes (date left out = today)
     *  - "every 10 minutes from 6 pm, 5 alarms"           -> from, count, every_minutes
     *  - "every 30 minutes from 22:00 to 01:00"           -> to earlier than from means it runs past midnight
     *  - "the same range for the next 5 days"             -> days_count (1 to 31) or to_date
     *  - "every Monday and Friday 6:00 to 6:20 each 5 min" -> days [1..7] (repeating alarms, no date)
     * Times that have already passed are skipped. When no date is given and the whole range is over for today, it moves to tomorrow.
     * Nothing is set after the last time. At most 120 alarms per call, 200 on the phone.
     */
    fun series(ctx: Context, j: JSONObject): JSONObject {
        val from = minutes(j.optString("from").trim())
        if (from < 0) return err("from must look like 12:00 (24 hour)")
        val step = j.optInt("every_minutes", 0)
        if (step < 1 || step > 720) return err("every_minutes must be between 1 and 720")
        val count = j.optInt("count", 0)
        val span: Int = if (j.optString("to").isNotBlank()) {
            val to = minutes(j.optString("to").trim())
            if (to < 0) return err("to must look like 12:44 (24 hour)")
            if (to >= from) to - from else to + 1440 - from
        } else if (count in 1..MAX_SERIES) {
            (count - 1) * step
        } else return err("give 'to' (the last alarm time) or 'count' (how many alarms, 1 to $MAX_SERIES)")
        val perDay = span / step + 1
        val rise = AlarmRamp.jsonRise(j)
        if (rise == AlarmRamp.INVALID) return err("rise_seconds must be 15, 30 or 60")

        val daysIn = j.optJSONArray("days")
        val dset = ArrayList<Int>()
        if (daysIn != null) for (i in 0 until daysIn.length()) { val x = daysIn.optInt(i); if (x in 1..7 && !dset.contains(x)) dset.add(x) }
        if (daysIn != null && daysIn.length() > 0 && dset.isEmpty()) return err("days must be numbers 1 (Monday) to 7 (Sunday)")
        val repeating = dset.isNotEmpty()
        if (repeating && from + span >= 1440) return err("a repeating series cannot run past midnight. Make two calls.")

        val dateStr = j.optString("date").trim()
        val day0: Calendar = if (dateStr.isNotBlank()) (dayStart(dateStr) ?: return err("date must look like 2026-11-18")) else todayStart()
        var nDays = 1
        if (!repeating) {
            val toDate = j.optString("to_date").trim()
            if (toDate.isNotBlank()) {
                val e = dayStart(toDate) ?: return err("to_date must look like 2026-11-20")
                val diff = Math.round((e.timeInMillis - day0.timeInMillis) / 86400000.0).toInt()
                if (diff < 0) return err("to_date is before date")
                nDays = diff + 1
            } else nDays = j.optInt("days_count", 1)
            if (nDays < 1 || nDays > 31) return err("days_count must be 1 to 31")
        }
        val total = perDay * nDays
        if (total > MAX_SERIES) return err("That would be $total alarms. The most is $MAX_SERIES in one call. Ask for a bigger gap or fewer days.")
        if (all(ctx).length() + total > MAX_ALARMS) return err("Too many alarms already (${all(ctx).length()} of $MAX_ALARMS). Remove some first.")

        val now = System.currentTimeMillis()
        var moved = false
        if (!repeating && dateStr.isBlank()) {
            val lastToday = (day0.clone() as Calendar).apply { add(Calendar.MINUTE, from + span) }
            if (lastToday.timeInMillis <= now + 1000) { day0.add(Calendar.DAY_OF_YEAR, 1); moved = true }
        }
        val label = j.optString("label").trim().take(60)
        val speak = j.optString("speak").trim().take(240)
        val list = all(ctx)
        var id = sp(ctx).getInt(NEXT, 1)
        var made = 0; var skipped = 0
        var firstDate = ""; var lastDate = ""
        for (d in 0 until nDays) {
            for (k in 0 until perDay) {
                val c = day0.clone() as Calendar
                c.add(Calendar.DAY_OF_YEAR, d)
                c.add(Calendar.MINUTE, from + k * step)
                val o = JSONObject()
                o.put("time", String.format(java.util.Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)))
                if (repeating) {
                    val da = JSONArray(); for (x in dset) da.put(x); o.put("days", da)
                } else {
                    if (c.timeInMillis <= now + 1000) { skipped++; continue }
                    o.put("date", fmtDate(c))
                    if (firstDate.isEmpty()) firstDate = fmtDate(c)
                    lastDate = fmtDate(c)
                }
                o.put("id", id); id++
                o.put("label", label).put("speak", speak)
                if (rise > 0) o.put("rise", rise)
                list.put(o); made++
            }
        }
        if (made == 0) return err("Every time in that range has already passed. Give a later time or a date.")
        sp(ctx).edit().putInt(NEXT, id).apply()
        put(ctx, list)
        scheduleNext(ctx)
        AlarmVoice.prepareAsync(ctx)
        val out = JSONObject().put("ok", true).put("made", made).put("skipped_past", skipped)
            .put("first", String.format(java.util.Locale.US, "%02d:%02d", (from % 1440) / 60, from % 60))
            .put("last", String.format(java.util.Locale.US, "%02d:%02d", ((from + span) % 1440) / 60, (from + span) % 60))
            .put("repeating", repeating).put("moved_to_tomorrow", moved).put("exact", canExact(ctx))
        if (!repeating) out.put("date", firstDate).put("last_date", lastDate)
        return out
    }

    /** Adds one alarm. Returns {ok:true,id,rings_at} or {ok:false,error}. */
    fun set(ctx: Context, j: JSONObject): JSONObject {
        if (all(ctx).length() >= MAX_ALARMS) return err("Too many alarms already ($MAX_ALARMS). Remove some first.")
        val time = j.optString("time").trim()
        val m = minutes(time)
        val label = j.optString("label").trim().take(60)
        val speak = j.optString("speak").trim().take(240)
        val rise = AlarmRamp.jsonRise(j)
        if (rise == AlarmRamp.INVALID) return err("rise_seconds must be 15, 30 or 60")
        val now = System.currentTimeMillis()
        val a = JSONObject()
        if (j.has("at")) { a.put("at", j.optLong("at")) }
        else {
            if (m < 0) return JSONObject().put("ok", false).put("error", "time must look like 06:00 (24 hour)")
            a.put("time", String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60))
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
        if (rise > 0) a.put("rise", rise)                         // soft start; no field = full volume at once (also every alarm saved before)
        val list = all(ctx).put(a); put(ctx, list)
        scheduleNext(ctx)
        AlarmVoice.prepareAsync(ctx)
        return JSONObject().put("ok", true).put("id", id).put("rings_at", java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(nextTime(a, now)!!)))
            .put("exact", canExact(ctx))
    }

    private fun contains(a: JSONArray, v: Int): Boolean { for (i in 0 until a.length()) if (a.optInt(i) == v) return true; return false }

    /**
     * Changes one alarm without deleting it: j = {id, time?, date?, days?, label?, speak?, paused?, skip_next?}.
     * paused true/false = switch off / on (it stays in the list). skip_next = a repeating alarm does not ring the next time only.
     */
    fun update(ctx: Context, j: JSONObject): JSONObject {
        val id = j.optInt("id", -1)
        val list = all(ctx)
        var idx = -1
        for (i in 0 until list.length()) { val x = list.getJSONObject(i); if (x.optInt("id") == id && !x.optBoolean("snooze")) idx = i }
        if (idx < 0) return err("no such alarm")
        val a = list.getJSONObject(idx)
        val now = System.currentTimeMillis()
        val isTimer = a.has("at")
        if (isTimer && (j.has("time") || j.has("date") || j.has("days") || j.optBoolean("skip_next"))) return err("a timer can only be renamed, paused or removed. Make a new timer instead.")
        if (j.has("time")) {
            val m = minutes(j.optString("time").trim())
            if (m < 0) return err("time must look like 06:00 (24 hour)")
            a.put("time", String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60))
            a.remove("skip_until")
        }
        if (j.has("days")) {
            val din = j.optJSONArray("days")
            val d = JSONArray()
            if (din != null) for (i in 0 until din.length()) { val x = din.optInt(i); if (x in 1..7 && !contains(d, x)) d.put(x) }
            if (d.length() == 0) return err("days must be numbers 1 (Monday) to 7 (Sunday)")
            a.put("days", d); a.remove("date"); a.remove("skip_until")
        }
        if (j.has("date")) {
            val ds = j.optString("date").trim()
            if (dayStart(ds) == null) return err("date must look like 2026-11-18")
            a.put("date", ds); a.remove("days"); a.remove("skip_until")
        }
        if (j.has("label")) a.put("label", j.optString("label").trim().take(60))
        if (j.has("speak")) a.put("speak", j.optString("speak").trim().take(240))
        if (j.has("paused")) a.put("paused", j.optBoolean("paused"))
        if (j.has("gentle") || j.has("rise_seconds")) {
            val r = AlarmRamp.jsonRise(j)
            if (r == AlarmRamp.INVALID) return err("rise_seconds must be 15, 30 or 60")
            if (r > 0) a.put("rise", r) else a.remove("rise")
        }
        if (j.optBoolean("skip_next")) {
            if ((a.optJSONArray("days")?.length() ?: 0) == 0) return err("skip_next works only for a repeating alarm")
            val nt = nextTime(a, now) ?: return err("this alarm has no next ring")
            a.put("skip_until", nt)
        }
        if (nextTime(a, now) == null) return err("that time has already passed")
        put(ctx, list)
        scheduleNext(ctx)
        AlarmVoice.prepareAsync(ctx)
        val nt2 = nextTime(a, now)
        val nextS = if (nt2 != null) java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(nt2)) else ""
        return JSONObject().put("ok", true).put("id", id).put("paused", a.optBoolean("paused")).put("next_ring", nextS).put("exact", canExact(ctx))
    }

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
            val nextS = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).format(java.util.Date(t))
            out.put(JSONObject().put("id", x.optInt("id")).put("time", x.optString("time").ifBlank { nextS.substring(11) }).put("label", x.optString("label"))
                .put("kind", if (x.has("at")) "timer" else if ((x.optJSONArray("days")?.length() ?: 0) > 0) "repeating" else "one-time")
                .put("repeats_days", x.optJSONArray("days") ?: JSONArray()).put("paused", x.optBoolean("paused")).put("next", nextS)
                .put("gentle", x.optInt("rise", 0) > 0).put("rise_seconds", x.optInt("rise", 0)))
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
            if (x.optBoolean("paused")) continue                  // paused: kept in the list, never given to the phone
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
        AlarmService.start(ctx, label.ifBlank { AlarmVoice.words(ctx).alarm }, x.optString("time"), speak, x.optInt("rise", 0))
        // a one-time alarm that just rang is finished
        if (x.has("at") || x.optString("date").isNotBlank()) { val l = all(ctx); val k = JSONArray(); for (i in 0 until l.length()) if (l.getJSONObject(i).optInt("id") != id) k.put(l.getJSONObject(i)); put(ctx, k) }
    }

    /** "5 minutes later": a hidden one-time copy. */
    fun snooze(ctx: Context, label: String, speak: String, minutes: Int = 5, rise: Int = 0) {
        val j = JSONObject().put("at", System.currentTimeMillis() + minutes * 60_000L).put("label", label).put("speak", speak).put("snooze", true)
        if (rise > 0) j.put("rise_seconds", rise)               // the same soft start again after "5 minutes later"
        set(ctx, j)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { Alarms.ring(c, i.getIntExtra("id", -1)) }
}
