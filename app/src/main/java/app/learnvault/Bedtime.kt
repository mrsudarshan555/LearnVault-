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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Bedtime: a sleep time and a wake time on the chosen nights.
 *  - N minutes before bed (15 / 30 / 60) a notification says bedtime is close and how many quiz questions are due (same "dues" the revision reminder uses).
 *  - From bed time to wake time the apps picked under "Lock these apps" are closed. This is NOT a new lock: it starts a normal [FocusGuard] session
 *    (rules: "blocked apps" only, not strict) that ends by itself at wake time. The page's focus screen and "Skip tonight" are the ways out.
 *  - The wake time can add one alarm to the existing alarm list ([Alarms]). The alarm id is kept, so saving again replaces it and never doubles it.
 *  - "Skip tonight" turns tonight off only. The next night runs as usual.
 *  - A short morning note: "Bedtime ran from 11:00 PM to 6:30 AM" (a notification, nothing is uploaded).
 * Everything is in lv_native SharedPreferences on this phone. One exact alarm is set for the NEXT event only; reboot, a new time zone or a changed clock set it again (BootReceiver).
 * Every step is safe to repeat: [sync] looks at "now" and does what is missing, so a late alarm or a phone that was off still ends up right.
 */
object Bedtime {
    private const val K = "bedtime"
    private const val ACT = "app.learnvault.BEDTIME"
    private const val REQ = 4413
    private const val NID_REMIND = 4413
    private const val NID_MORNING = 4414
    private const val MIN = 60_000L

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun get(ctx: Context): JSONObject = try { JSONObject(sp(ctx).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
    private fun put(ctx: Context, o: JSONObject) { try { sp(ctx).edit().putString(K, o.toString()).commit() } catch (e: Throwable) { } }

    private fun mins(t: String): Int = try {
        val p = t.trim().split(":"); val h = p[0].trim().toInt(); val m = p[1].trim().toInt()
        if (p.size == 2 && h in 0..23 && m in 0..59) h * 60 + m else -1
    } catch (e: Throwable) { -1 }

    private fun daySet(o: JSONObject): Set<Int> {
        val a = o.optJSONArray("days"); val s = HashSet<Int>()
        if (a != null) for (i in 0 until a.length()) { val d = a.optInt(i, 0); if (d in 1..7) s.add(d) }
        return if (s.isEmpty()) setOf(1, 2, 3, 4, 5, 6, 7) else s
    }

    /** One night: bed time and wake time, in epoch millis. */
    private class Night(val bed: Long, val wake: Long)

    /** The nights from yesterday to a week ahead that start on a chosen day (Mon = 1 ... Sun = 7, the day the night STARTS). */
    private fun nights(o: JSONObject): List<Night> {
        val b = mins(o.optString("bed")); val w = mins(o.optString("wake"))
        if (b < 0 || w < 0 || b == w) return emptyList()
        val dur = (w - b + 1440) % 1440
        val days = daySet(o)
        val out = ArrayList<Night>()
        for (d in -1..8) {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, d)
            c.set(Calendar.HOUR_OF_DAY, b / 60); c.set(Calendar.MINUTE, b % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            val dow = ((c.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1
            if (dow !in days) continue
            val bed = c.timeInMillis
            c.add(Calendar.MINUTE, dur)
            out.add(Night(bed, c.timeInMillis))
        }
        return out
    }

    /** The night that is running at [now] and was not skipped, or null. */
    private fun window(o: JSONObject, now: Long): Night? {
        val skip = o.optLong("skip_until", 0L)
        return nights(o).firstOrNull { it.bed <= now && now < it.wake && it.bed >= skip }
    }

    // ---------- page side ----------

    fun status(ctx: Context): JSONObject {
        val app = ctx.applicationContext
        val o = get(app)
        val now = System.currentTimeMillis()
        val w = if (o.optBoolean("on", false)) window(o, now) else null
        val nextBed = if (o.optBoolean("on", false)) nights(o).filter { it.bed > now && it.bed >= o.optLong("skip_until", 0L) }.minByOrNull { it.bed } else null
        val skipped = o.optLong("skip_until", 0L) > now
        return JSONObject()
            .put("on", o.optBoolean("on", false)).put("bed", o.optString("bed", "23:00")).put("wake", o.optString("wake", "06:30"))
            .put("days", o.optJSONArray("days") ?: JSONArray()).put("remind", o.optInt("remind", 30))
            .put("lock", o.optBoolean("lock", true)).put("alarm", o.optBoolean("alarm", false))
            .put("running", w != null).put("skipped", skipped).put("skip_until", o.optLong("skip_until", 0L))
            .put("next_bed", nextBed?.bed ?: 0L).put("wake_at", w?.wake ?: 0L)
            .put("apps", AppLock.chosen(app).size).put("accessibility", try { StudyLock.isAccessibilityOn(app) } catch (e: Throwable) { false })
            .put("exact", try { Alarms.canExact(app) } catch (e: Throwable) { true })
    }

    /** json: {on, bed:"HH:MM", wake:"HH:MM", days:[1..7], remind:0|15|30|60, lock:b, alarm:b}. Null when saved, else the text to show. */
    fun save(ctx: Context, json: String): String? {
        val app = ctx.applicationContext
        val n = try { JSONObject(json) } catch (e: Throwable) { return "bad data" }
        val b = mins(n.optString("bed")); val w = mins(n.optString("wake"))
        if (b < 0) return "Choose the time you go to bed."
        if (w < 0) return "Choose the time you wake up."
        if (b == w) return "Bed time and wake time cannot be the same."
        val remind = n.optInt("remind", 30)
        if (remind != 0 && remind != 15 && remind != 30 && remind != 60) return "Choose 15, 30 or 60 minutes (or none)."
        val days = JSONArray()
        val a = n.optJSONArray("days")
        if (a != null) for (i in 0 until a.length()) { val d = a.optInt(i, 0); if (d in 1..7) days.put(d) }
        val old = get(app)
        val o = JSONObject(old.toString())
            .put("on", n.optBoolean("on")).put("bed", String.format(java.util.Locale.US, "%02d:%02d", b / 60, b % 60)).put("wake", String.format(java.util.Locale.US, "%02d:%02d", w / 60, w % 60))
            .put("days", days).put("remind", remind).put("lock", n.optBoolean("lock", true)).put("alarm", n.optBoolean("alarm"))
        put(app, o)
        var err: String? = null
        try { syncAlarm(app) } catch (e: Throwable) { err = "The wake-up alarm could not be set." }
        fire(app)
        return err
    }

    /** "Skip tonight": tonight's reminder, lock and summary are off. A running lock stops now. The wake-up alarm is not touched. */
    fun skipTonight(ctx: Context): String? {
        val app = ctx.applicationContext
        val o = get(app)
        if (!o.optBoolean("on", false)) return "Bedtime is off."
        val now = System.currentTimeMillis()
        val skip = o.optLong("skip_until", 0L)
        // the night that is running now, else the next one that has not started
        val ns = nights(o)
        val night = ns.firstOrNull { it.bed <= now && now < it.wake } ?: ns.filter { it.bed > now }.minByOrNull { it.bed } ?: return "No night found."
        if (skip >= night.wake) return null
        o.put("skip_until", night.wake).put("sess_start", 0L).put("sess_end", 0L)
        put(app, o)
        try { if (runningBed(app)) FocusGuard.stop(app) } catch (e: Throwable) { }
        RLog.add("bedtime: skipped tonight")
        fire(app)
        return null
    }

    /** Takes "skip tonight" back. */
    fun unskip(ctx: Context): String? {
        val app = ctx.applicationContext
        val o = get(app)
        o.put("skip_until", 0L)
        put(app, o)
        fire(app)
        return null
    }

    // ---------- wake-up alarm (existing alarm list) ----------

    /** Keeps exactly one alarm in [Alarms] for the wake time: removes the old one, adds a new one only when the switch is on. */
    private fun syncAlarm(app: Context) {
        val o = get(app)
        val oldId = o.optInt("alarm_id", 0)
        if (oldId > 0) { Alarms.cancel(app, oldId.toString()); o.put("alarm_id", 0); put(app, o) }
        if (!o.optBoolean("on", false) || !o.optBoolean("alarm", false)) return
        val b = mins(o.optString("bed")); val w = mins(o.optString("wake"))
        if (b < 0 || w < 0 || b == w) return
        val crosses = w < b                       // wake is on the next calendar day, so the alarm day is the night's day + 1
        val ds = JSONArray()
        for (d in daySet(o).sorted()) ds.put(if (crosses) (d % 7) + 1 else d)
        val r = Alarms.set(app, JSONObject().put("time", o.optString("wake")).put("days", ds).put("label", "Wake up").put("speak", ""))
        if (r.optBoolean("ok")) { o.put("alarm_id", r.optInt("id")); put(app, o) }
    }

    // ---------- the engine ----------

    private fun runningBed(app: Context): Boolean = try {
        val s = FocusGuard.status(app); s.optBoolean("on", false) && s.optString("src") == "bed"
    } catch (e: Throwable) { false }

    private fun startLock(app: Context, o: JSONObject, night: Night, now: Long) {
        o.put("started_for", night.bed)
        if (!o.optBoolean("lock", true) || AppLock.chosen(app).isEmpty()) { put(app, o); return }
        val s = try { FocusGuard.status(app) } catch (e: Throwable) { JSONObject() }
        if (s.optBoolean("on", false)) { put(app, o); return }       // a session is already running (the learner's own focus session is never replaced)
        val r = FocusGuard.start(app, JSONObject().put("until", night.wake).put("strict", false).put("src", "bed").toString())
        if (r == null) {
            o.put("sess_start", maxOf(now, night.bed)).put("sess_end", night.wake)
            RLog.add("bedtime: lock ON")
        }
        put(app, o)
    }

    /** Looks at "now" and does what is missing: starts or ends the lock, sends the reminder, sends the morning note. Safe to call any number of times. */
    fun sync(ctx: Context) {
        val app = ctx.applicationContext
        val o = get(app)
        val now = System.currentTimeMillis()
        val running = runningBed(app)
        if (!o.optBoolean("on", false)) { if (running) try { FocusGuard.stop(app) } catch (e: Throwable) { }; return }
        val w = window(o, now)
        if (w != null) {
            if (o.optLong("started_for", 0L) != w.bed) startLock(app, o, w, now)
            else if (!running && o.optLong("sess_start", 0L) > 0L && o.optLong("sess_end", 0L) > now) {
                put(app, o.put("sess_end", now))      // the learner ended the lock early: the note says when it really ended
            }
        } else {
            if (running) { try { FocusGuard.stop(app) } catch (e: Throwable) { }; }
            if (o.optLong("sess_start", 0L) > 0L) morning(app)      // the night is over (or the lock is gone): one morning note
        }
        // reminder: only before bed time, once per night
        val remind = o.optInt("remind", 30)
        if (remind > 0) {
            val skip = o.optLong("skip_until", 0L)
            val cur = get(app)
            val n = nights(cur).firstOrNull { it.bed >= skip && it.bed - remind * MIN <= now && now < it.bed }
            if (n != null && cur.optLong("reminded_for", 0L) != n.bed) {
                put(app, cur.put("reminded_for", n.bed))
                notifyRemind(app, n.bed)
            }
        }
    }

    /** The morning note. Once per night. */
    fun morning(ctx: Context) {
        val app = ctx.applicationContext
        val o = get(app)
        val s = o.optLong("sess_start", 0L); val e = o.optLong("sess_end", 0L)
        if (s <= 0L) return
        put(app, o.put("sess_start", 0L).put("sess_end", 0L))
        val f = SimpleDateFormat("h:mm a", Locale.US)
        val a = f.format(Date(s)); val b = f.format(Date(if (e > s) e else System.currentTimeMillis()))
        val l = lang(app)
        post(app, NID_MORNING, "lv_bed",
            when (l) { "hi" -> "सुप्रभात"; "hg" -> "Suprabhat"; else -> "Good morning" },
            when (l) { "hi" -> "कल रात $a से $b तक Bedtime चला।"; "hg" -> "Kal raat $a se $b tak Bedtime chala."; else -> "Last night Bedtime ran from $a to $b." })
    }

    /** Sets the one exact alarm for the next event (a reminder, bed time or wake time). */
    fun scheduleNext(ctx: Context) {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try { am.cancel(pi(app)) } catch (e: Throwable) { }
        val o = get(app)
        if (!o.optBoolean("on", false)) return
        val now = System.currentTimeMillis()
        val skip = o.optLong("skip_until", 0L)
        val remind = o.optInt("remind", 30)
        var best = Long.MAX_VALUE
        for (n in nights(o)) {
            if (n.bed >= skip) {
                if (remind > 0 && n.bed - remind * MIN > now + 1000L) best = minOf(best, n.bed - remind * MIN)
                if (n.bed > now + 1000L) best = minOf(best, n.bed)
            }
            if (n.wake > now + 1000L) best = minOf(best, n.wake)
        }
        if (best == Long.MAX_VALUE) return
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi(app)) }
        catch (e: Throwable) { try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, best, pi(app)) } catch (x: Throwable) { } }
    }

    /** The alarm, a reboot, a clock or time zone change, opening the app: do what is due, then set the next alarm. */
    fun fire(ctx: Context) {
        try { sync(ctx) } catch (e: Throwable) { }
        try { scheduleNext(ctx) } catch (e: Throwable) { }
    }

    private fun pi(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, REQ, Intent(ctx, BedtimeReceiver::class.java).setAction(ACT), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    // ---------- notifications ----------

    /** "hi", "hg" (Hinglish) or "en". */
    private fun lang(ctx: Context): String {
        var l = try { Store(ctx).lang } catch (e: Throwable) { "Auto" }
        if (l.isBlank() || l == "Auto") l = if (Locale.getDefault().language == "hi") "Hindi" else "English"
        return when (l) { "Hindi" -> "hi"; "Hinglish" -> "hg"; else -> "en" }
    }

    private fun dueCount(ctx: Context): Int = try {
        val a = JSONArray(Store(ctx).dues); val now = System.currentTimeMillis()
        (0 until a.length()).count { a.optLong(it) <= now }
    } catch (e: Throwable) { 0 }

    private fun notifyRemind(app: Context, bed: Long) {
        val t = SimpleDateFormat("h:mm a", Locale.US).format(Date(bed))
        val n = dueCount(app)
        val l = lang(app)
        val head = when (l) { "hi" -> "सोने का समय पास है"; "hg" -> "Sone ka samay paas hai"; else -> "Bedtime is close" }
        var body = when (l) { "hi" -> "$t पर सोने का समय है।"; "hg" -> "$t par sone ka samay hai."; else -> "Bedtime is at $t." }
        if (n > 0) body += when (l) {
            "hi" -> " कल के रिवीज़न के $n सवाल बाक़ी हैं।"
            "hg" -> " Revision ke $n sawaal baaki hain."
            else -> if (n == 1) " 1 question is ready to revise." else " $n questions are ready to revise."
        }
        post(app, NID_REMIND, "lv_bed", head, body)
    }

    private fun post(ctx: Context, id: Int, channel: String, title: String, text: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(channel, "Bedtime", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                ctx, id, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val b = NotificationCompat.Builder(ctx, channel).setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open).setAutoCancel(true)
            nm.notify(id, b.build())
        } catch (e: Throwable) { }
    }
}

class BedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) { Bedtime.fire(context) }
}
