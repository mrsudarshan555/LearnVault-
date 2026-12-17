package app.learnvault

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Daily summary: once a day, at the time the learner picked, a short summary of the day.
 *  - A notification (2-3 lines). Tapping it opens the full summary page in the app ([ACT_OPEN] -> MainActivity -> page "dsum").
 *  - The numbers: focus minutes and how much of the daily focus goal that is, own notes made, videos/reels counted, quiz questions answered and
 *    how many were right, the streak of active days, and how many quiz questions will be waiting tomorrow.
 *  - Where the numbers come from: videos/reels and the quiz due times are read here from [Store] (always right, even if the app was not opened).
 *    Focus minutes, own notes, quiz answers and the list of active days live in the page, so the page sends a small COUNTS-ONLY snapshot ([setData])
 *    after every change. If the snapshot is not from today, those three are 0 (the app was not opened today, so nothing was done in it).
 *  - The summary is complete WITHOUT the AI. The AI line ("the best thing you did today") is a separate switch, off by default. When on, ONE short
 *    call is made after the plain notification is already shown, and the notification is updated in place when the line arrives. Only numbers are
 *    sent (no goal text, no note text). If there is no network or the daily limit is over, the plain summary just stays.
 *  - Settings: on/off, time, "send even if nothing was done", AI line, daily focus goal (minutes).
 * Everything is in lv_native SharedPreferences on this phone. One exact alarm is set for the NEXT summary only; reboot, a clock or time-zone change
 * and opening the app set it again (BootReceiver, MainActivity). [sync] looks at "now", so a late alarm or a phone that was off still sends it once.
 */
object DailySummary {
    private const val K = "dsum"
    const val ACT_OPEN = "app.learnvault.OPEN_SUMMARY"
    private const val ACT = "app.learnvault.DAILY_SUMMARY"
    private const val REQ = 4421
    private const val NID = 4421
    private const val CH = "lv_dsum"
    private const val DAY = 86_400_000L
    private val LOCK = Any()   // v4.82: the alarm, the app opening and the settings page can all reach the same saved text at once

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)
    private fun get(ctx: Context): JSONObject = try { JSONObject(sp(ctx).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
    private fun put(ctx: Context, o: JSONObject) { try { sp(ctx).edit().putString(K, o.toString()).commit() } catch (e: Throwable) { } }

    private fun mins(t: String): Int = try {
        val p = t.trim().split(":"); val h = p[0].trim().toInt(); val m = p[1].trim().toInt()
        if (p.size == 2 && h in 0..23 && m in 0..59) h * 60 + m else -1
    } catch (e: Throwable) { -1 }

    private fun dayKey(ms: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
    private fun startOfDay(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Today's summary time as epoch millis. */
    private fun timeToday(o: JSONObject, now: Long): Long {
        val m = mins(o.optString("time", "21:00")).let { if (it < 0) 21 * 60 else it }
        return Calendar.getInstance().apply {
            timeInMillis = now; set(Calendar.HOUR_OF_DAY, m / 60); set(Calendar.MINUTE, m % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    // ---------- page side ----------

    /** Settings, and the AI line if one was made today. */
    fun status(ctx: Context): JSONObject {
        val app = ctx.applicationContext
        val o = get(app); val now = System.currentTimeMillis()
        val on = o.optBoolean("on", false)
        val sentToday = o.optString("sent_day") == dayKey(now)
        val next = if (!on) 0L else if (!sentToday && now < timeToday(o, now)) timeToday(o, now) else Calendar.getInstance().apply {
            timeInMillis = timeToday(o, now); add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        val line = if (o.optString("ai_day") == dayKey(now)) o.optString("ai_text") else ""
        return JSONObject()
            .put("on", on).put("time", o.optString("time", "21:00")).put("empty", o.optBoolean("empty", false))
            .put("ai", o.optBoolean("ai", false)).put("target", o.optInt("target", 60).coerceIn(10, 600))
            .put("sent_today", sentToday).put("next_at", next).put("ai_line", line)
            .put("exact", try { Alarms.canExact(app) } catch (e: Throwable) { true })
            .put("notif", try { androidx.core.app.NotificationManagerCompat.from(app).areNotificationsEnabled() } catch (e: Throwable) { true })
    }

    /** json: {on, time:"HH:MM", empty:b, ai:b, target:10..600}. Null when saved, else the text to show. */
    fun save(ctx: Context, json: String): String? = synchronized(LOCK) { saveLocked(ctx, json) }

    private fun saveLocked(ctx: Context, json: String): String? {
        val app = ctx.applicationContext
        val n = try { JSONObject(json) } catch (e: Throwable) { return "bad data" }
        val t = mins(n.optString("time"))
        if (t < 0) return "Choose the time for your summary."
        val target = n.optInt("target", 60)
        if (target < 10 || target > 600) return "Choose a daily focus goal between 10 and 600 minutes."
        val old = get(app)
        val time = String.format(java.util.Locale.US, "%02d:%02d", t / 60, t % 60)
        val o = JSONObject(old.toString())
            .put("on", n.optBoolean("on")).put("time", time).put("empty", n.optBoolean("empty"))
            .put("ai", n.optBoolean("ai")).put("target", target)
        // switching on, or moving the time, after today's time has passed: the first summary is tomorrow's, not an instant one
        val now = System.currentTimeMillis()
        if (o.optBoolean("on") && (!old.optBoolean("on") || old.optString("time") != time) && now >= timeToday(o, now)) o.put("sent_day", dayKey(now))
        put(app, o)
        fire(app)
        return null
    }

    /** The page's counts-only snapshot: {day:"yyyy-MM-dd", focus:min, notes:n, answered:n, right:n, days:["yyyy-MM-dd",...]}. */
    fun setData(ctx: Context, json: String) {
        val app = ctx.applicationContext
        try {
            val n = JSONObject(json)
            val days = JSONArray(); val a = n.optJSONArray("days")
            if (a != null) for (i in 0 until minOf(a.length(), 400)) { val s = a.optString(i); if (s.length == 10) days.put(s) }
            val snap = JSONObject().put("day", n.optString("day")).put("focus", n.optInt("focus", 0).coerceIn(0, 1440))
                .put("notes", n.optInt("notes", 0).coerceIn(0, 9999)).put("answered", n.optInt("answered", 0).coerceIn(0, 9999))
                .put("right", n.optInt("right", 0).coerceIn(0, 9999)).put("days", days)
            sp(app).edit().putString("dsum_snap", snap.toString()).apply()
        } catch (e: Throwable) { }
    }

    private fun snap(ctx: Context): JSONObject = try { JSONObject(sp(ctx).getString("dsum_snap", "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }

    /** Today's numbers. Same meaning as the page's own numbers (lvSumData in index.html). */
    fun counts(ctx: Context, now: Long = System.currentTimeMillis()): JSONObject {
        val app = ctx.applicationContext
        val o = get(app); val s = snap(app)
        val today = dayKey(now); val day0 = startOfDay(now)
        val fresh = s.optString("day") == today
        val focus = if (fresh) s.optInt("focus", 0) else 0
        val notes = if (fresh) s.optInt("notes", 0) else 0
        val answered = if (fresh) s.optInt("answered", 0) else 0
        val right = if (fresh) s.optInt("right", 0) else 0
        // videos and reels: from the phone's own list
        var videos = 0; val active = HashSet<String>()
        try {
            val a = Store(app).all()
            for (i in 0 until a.length()) {
                val t = a.optJSONObject(i)?.optLong("t", 0L) ?: 0L
                if (t <= 0L) continue
                active.add(dayKey(t)); if (t >= day0) videos++
            }
        } catch (e: Throwable) { }
        val sd = s.optJSONArray("days"); if (sd != null) for (i in 0 until sd.length()) active.add(sd.optString(i))
        val isActive = focus > 0 || notes > 0 || videos > 0 || answered > 0
        if (isActive) active.add(today)
        // streak: days in a row with something done. If today has nothing yet it does not break the streak, it starts from yesterday.
        var streak = 0; var d = if (active.contains(today)) 0 else 1
        while (d < 400 && active.contains(dayKey(day0 - d * DAY + DAY / 2))) { streak++; d++ }
        // quiz questions that will be waiting tomorrow: due by the end of tomorrow (what is already waiting is included)
        val endTomorrow = day0 + 2 * DAY
        var dueNow = 0; var dueTomorrow = 0
        try {
            val a = JSONArray(Store(app).dues)
            for (i in 0 until a.length()) { val t = a.optLong(i); if (t <= now) dueNow++; if (t < endTomorrow) dueTomorrow++ }
        } catch (e: Throwable) { }
        val target = o.optInt("target", 60).coerceIn(10, 600)
        return JSONObject().put("day", today).put("focus", focus).put("target", target).put("pct", Math.round(100.0 * focus / target).toInt())
            .put("notes", notes).put("videos", videos).put("answered", answered).put("right", right)
            .put("streak", streak).put("due_now", dueNow).put("due_tomorrow", dueTomorrow).put("active", isActive)
    }

    // ---------- the engine ----------

    /** Looks at "now": sends today's summary once, if it is time. [done] is called when everything (including the optional AI line) is finished. */
    fun sync(ctx: Context, done: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        val now = System.currentTimeMillis()
        val today = dayKey(now)
        // check and mark in one step: two calls at the same moment (alarm + app opening) can no longer both send it
        val o = synchronized(LOCK) {
            val x = get(app)
            if (!x.optBoolean("on", false) || x.optString("sent_day") == today || now < timeToday(x, now)) null
            else { put(app, x.put("sent_day", today)); x }
        }
        if (o == null) { done?.invoke(); return }
        val c = counts(app, now)
        if (!c.optBoolean("active") && !o.optBoolean("empty", false)) { RLog.add("daily summary: nothing done today, not sent"); done?.invoke(); return }
        send(app, c, o.optBoolean("ai", false) && c.optBoolean("active"), done)
    }

    /** "Preview now" button: sends the summary at once. Does not count as today's summary. */
    fun preview(ctx: Context): String? {
        val app = ctx.applicationContext
        val c = counts(app)
        send(app, c, get(app).optBoolean("ai", false) && c.optBoolean("active"), null)
        return null
    }

    private fun send(app: Context, c: JSONObject, wantAi: Boolean, done: (() -> Unit)?) {
        val l = lang(app)
        post(app, c, l, "")
        RLog.add("daily summary: sent")
        if (!wantAi) { done?.invoke(); return }
        Thread {
            try {
                val line = Ai.dayLine(Store(app).key, l, c)
                if (line.isNotBlank()) {
                    synchronized(LOCK) { put(app, get(app).put("ai_day", c.optString("day")).put("ai_text", line)) }
                    post(app, c, l, line)
                }
            } catch (e: Throwable) { }
            finally { try { done?.invoke() } catch (e: Throwable) { } }
        }.apply { isDaemon = true }.start()
    }

    /** One exact alarm for the next summary. */
    fun scheduleNext(ctx: Context) {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try { am.cancel(pi(app)) } catch (e: Throwable) { }
        val o = get(app)
        if (!o.optBoolean("on", false)) return
        val now = System.currentTimeMillis()
        var at = timeToday(o, now)
        if (o.optString("sent_day") == dayKey(now) || at <= now + 1000L) {
            at = Calendar.getInstance().apply { timeInMillis = timeToday(o, now); add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis
        }
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(app)) }
        catch (e: Throwable) { try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(app)) } catch (x: Throwable) { } }
    }

    /** The alarm, a reboot, a clock or time-zone change, opening the app: send what is due, then set the next alarm. */
    fun fire(ctx: Context, done: (() -> Unit)? = null) {
        try { sync(ctx, done) } catch (e: Throwable) { try { done?.invoke() } catch (x: Throwable) { } }
        try { scheduleNext(ctx) } catch (e: Throwable) { }
    }

    private fun pi(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, REQ, Intent(ctx, DailySummaryReceiver::class.java).setAction(ACT), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    // ---------- the notification ----------

    /** "hi", "hg" (Hinglish) or "en". */
    private fun lang(ctx: Context): String {
        var l = try { Store(ctx).lang } catch (e: Throwable) { "Auto" }
        if (l.isBlank() || l == "Auto") l = if (Locale.getDefault().language == "hi") "Hindi" else "English"
        return when (l) { "Hindi" -> "hi"; "Hinglish" -> "hg"; else -> "en" }
    }

    private fun hm(min: Int, l: String): String {
        val h = min / 60; val m = min % 60
        return when (l) {
            "hi" -> if (h > 0) "$h घंटे" + (if (m > 0) " $m मिनट" else "") else "$m मिनट"
            "hg" -> if (h > 0) "$h ghante" + (if (m > 0) " $m min" else "") else "$m min"
            else -> if (h > 0) "${h}h" + (if (m > 0) " ${m}m" else "") else "$m min"
        }
    }

    /** The lines of the notification, one per fact, so the same words are used on the full page in the app. */
    fun lines(c: JSONObject, l: String): List<String> {
        val out = ArrayList<String>()
        val f = c.optInt("focus"); val p = c.optInt("pct")
        out.add(when (l) {
            "hi" -> "फ़ोकस " + hm(f, l) + " (लक्ष्य का $p%)"
            "hg" -> "Focus " + hm(f, l) + " (goal ka $p%)"
            else -> "Focus " + hm(f, l) + " ($p% of your goal)"
        })
        val n = c.optInt("notes"); val v = c.optInt("videos")
        out.add(when (l) {
            "hi" -> "$n नोट, $v वीडियो/रील गिने"
            "hg" -> "$n note, $v video/reel gine"
            else -> "$n note" + (if (n == 1) "" else "s") + ", $v video/reel" + (if (v == 1) "" else "s") + " counted"
        })
        val a = c.optInt("answered"); val r = c.optInt("right"); val s = c.optInt("streak"); val d = c.optInt("due_tomorrow")
        out.add(when (l) {
            "hi" -> "Revise: $a में से $r सही · लगातार $s दिन · कल $d सवाल"
            "hg" -> "Revise: $a me se $r sahi · lagataar $s din · kal $d sawaal"
            else -> "Revise: $r of $a right · $s-day streak · $d question" + (if (d == 1) "" else "s") + " tomorrow"
        })
        return out
    }

    private fun post(ctx: Context, c: JSONObject, l: String, aiLine: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "Daily summary", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                ctx, NID, Intent(ctx, MainActivity::class.java).setAction(ACT_OPEN).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val ls = lines(c, l)
            val title = when (l) { "hi" -> "आज का सार"; "hg" -> "Aaj ka saar"; else -> "Your day today" }
            val big = ls.joinToString("\n") + (if (aiLine.isNotBlank()) "\n" + aiLine else "")
            val b = NotificationCompat.Builder(ctx, CH).setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(title).setContentText(ls.first()).setStyle(NotificationCompat.BigTextStyle().bigText(big))
                .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true)
            LvNotif.style(ctx, b, title.toString(), ls.first().toString(), R.drawable.n_bg_green)
            nm.notify(NID, b.build())
        } catch (e: Throwable) { }
    }
}

class DailySummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pr = goAsync()
        // v4.82: a receiver may hold the phone for about 10 seconds at most. The plain summary is already shown by then;
        // the optional AI line can take longer, so the receiver is released after 8 seconds whatever the network does.
        val finished = java.util.concurrent.atomic.AtomicBoolean(false)
        val finish: () -> Unit = { if (finished.compareAndSet(false, true)) { try { pr.finish() } catch (e: Throwable) { } } }
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 8000L)
        DailySummary.fire(context) { finish() }
    }
}
