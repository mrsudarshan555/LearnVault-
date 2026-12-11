package app.learnvault.data

import java.util.Calendar
import java.util.TimeZone

/**
 * window.lvSumData() from index.html: the numbers of the daily summary (streak, today's notes/videos/answers, due questions ...).
 * Pure Kotlin: time zone and "now" are parameters, so a JVM test can compare it with the JavaScript for any zone.
 * (Kotlin already has DailySummary.counts for the notification; this is the in-app version the page used.)
 */
object DaySummary {
    class NoteLite(val t: Double?, val tags: List<String>)

    class Input(
        val now: Double,
        val zone: TimeZone,
        val itemTimes: List<Double>,       // ITEMS[].t (saved videos/reels/shorts), 0/absent = no time
        val notes: List<NoteLite>,         // S.notes in order
        val qlog: List<Srs.QLogEntry>,     // S.qlog
        val focusDays: Map<String, Int>,   // ST().days  ("yyyy-MM-dd" -> minutes)
        val runningMinutes: Int,           // minutes of a focus session running now (0 when none)
        val target: Int,                   // daily focus goal; the JS default 60 is applied by the caller via targetOf()
        val dues: List<Double>             // due time of every quiz question that still has an owner
    )

    class Result(
        val day: String,
        val focus: Int,
        val running: Int,
        val target: Int,
        val pct: Int,
        val notes: Int,
        val videos: Int,
        val answered: Int,
        val right: Int,
        val streak: Int,
        val memoryLine: String,
        val dueNow: Int,
        val dueTomorrow: Int,
        val active: Boolean,
        val days: List<String>
    )

    /** JS: target=60; if the native summary says target>=10 use that. */
    fun targetOf(nativeTarget: Int?): Int = if (nativeTarget != null && nativeTarget >= 10) nativeTarget else 60

    private fun cal(zone: TimeZone, t: Double): Calendar {
        val c = Calendar.getInstance(zone)
        c.timeInMillis = t.toLong()
        return c
    }

    private fun p2(n: Int): String = if (n < 10) "0$n" else n.toString()

    /** JS tk(t): local date key yyyy-MM-dd. */
    fun dayKey(zone: TimeZone, t: Double): String {
        val c = cal(zone, t)
        return c.get(Calendar.YEAR).toString() + "-" + p2(c.get(Calendar.MONTH) + 1) + "-" + p2(c.get(Calendar.DAY_OF_MONTH))
    }

    /** JS back(n): the key of n days ago, computed from noon so daylight-saving changes cannot shift the day. */
    fun backKey(zone: TimeZone, now: Double, n: Int): String {
        val c = cal(zone, now)
        c.set(Calendar.HOUR_OF_DAY, 12)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        c.add(Calendar.DAY_OF_MONTH, -n)
        return dayKey(zone, c.timeInMillis.toDouble())
    }

    /** JS lvDay(0): local midnight of today. */
    fun midnight(zone: TimeZone, now: Double): Double {
        val c = cal(zone, now)
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis.toDouble()
    }

    fun compute(i: Input): Result {
        val now = i.now
        val t0 = midnight(i.zone, now)
        val today = backKey(i.zone, now, 0)
        val foc = i.focusDays[dayKey(i.zone, now)] ?: 0
        val todaysNotes = i.notes.filter { val t = it.t; t != null && t >= t0 }
        val notes = todaysNotes.size
        val videos = i.itemTimes.count { it >= t0 }
        val ql = i.qlog.filter { it.t >= t0 }
        val ans = ql.size
        var right = 0
        for (e in ql) right += if (e.ok != 0) 1 else 0

        val act = HashSet<String>()
        for (t in i.itemTimes) if (t != 0.0) act.add(dayKey(i.zone, t))
        for (n in i.notes) { val t = n.t; if (t != null && t != 0.0) act.add(dayKey(i.zone, t)) }
        for (e in i.qlog) act.add(dayKey(i.zone, e.t))
        for ((k, v) in i.focusDays) if (v > 0) act.add(k)
        val isAct = foc > 0 || notes > 0 || videos > 0 || ans > 0
        if (isAct) act.add(today)
        var streak = 0
        var o = if (act.contains(today)) 0 else 1
        while (o < 400 && act.contains(backKey(i.zone, now, o))) {
            streak++
            o++
        }

        val end = t0 + 2 * 864e5
        var dueNow = 0
        var dueTom = 0
        for (d in i.dues) {
            if (d <= now) dueNow++
            if (d < end) dueTom++
        }

        var memline = ""
        if (todaysNotes.isNotEmpty()) {
            val tg = Tags.tagsOf(todaysNotes[0].tags)
            val tt = if (tg.isNotEmpty()) tg[0] else "notes"
            memline = "Today: " + todaysNotes.size + " note" + (if (todaysNotes.size > 1) "s" else "") + " on #" + tt + "."
        } else if (videos > 0) {
            memline = "Today: " + videos + " video" + (if (videos > 1) "s" else "") + " saved, no own note yet."
        }

        val sorted = act.toList().sorted()
        val days = if (sorted.size > 400) sorted.subList(sorted.size - 400, sorted.size) else sorted
        return Result(
            day = today, focus = foc, running = i.runningMinutes, target = i.target,
            pct = Srs.jsRound(100.0 * foc / i.target).toInt(), notes = notes, videos = videos, answered = ans, right = right,
            streak = streak, memoryLine = memline, dueNow = dueNow, dueTomorrow = dueTom, active = isAct, days = days
        )
    }
}
