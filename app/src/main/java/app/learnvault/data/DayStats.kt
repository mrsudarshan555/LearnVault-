package app.learnvault.data

import java.util.Calendar
import java.util.TimeZone

/**
 * recompute() from index.html: the 7-day buckets behind the Home dial and the week bars.
 * Item.cls is the AI class of a saved clip: 0 = good, 1 = medium, 2 = useless. Item.kind: 0 = video, 1 = reel, 2 = short.
 */
object DayStats {
    class Item(val t: Double, val cls: Int, val kind: Int, val topic: String?, val hasSummary: Boolean)

    class Result(
        val days: List<IntArray>,   // 7 entries, oldest first: [good, medium, useless] saved that day
        val today: IntArray,        // T  = days[6]
        val total: Int,             // TOT
        val week: IntArray,         // WEEK[k] = sum over the 7 days of class k
        val typesToday: IntArray,   // TYPES[k][2]: how many of kind k were saved today
        val topics: Int,            // number of different topics (case-insensitive)
        val summaries: Int,         // items that have a summary
        val g: Double,              // G  = good share today
        val gm: Double              // GM = medium share today
    )

    fun compute(items: List<Item>, now: Double, zone: TimeZone): Result {
        val c = Calendar.getInstance(zone)
        c.timeInMillis = now.toLong()
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        val t0 = c.timeInMillis.toDouble()
        val days = ArrayList<IntArray>()
        for (i in 6 downTo 0) {
            val a = t0 - i * 864e5
            val b = a + 864e5
            val cnt = intArrayOf(0, 0, 0)
            for (x in items) {
                if (x.t >= a && x.t < b && x.cls in 0..2) cnt[x.cls]++
            }
            days.add(cnt)
        }
        val tod = days[6]
        val tot = tod[0] + tod[1] + tod[2]
        val week = IntArray(3) { k -> days.sumOf { it[k] } }
        val types = IntArray(3)
        for (x in items) if (x.t >= t0 && x.kind in 0..2) types[x.kind]++
        val topics = HashSet<String>()
        for (x in items) if (!x.topic.isNullOrEmpty()) topics.add(x.topic.lowercase())
        val summ = items.count { it.hasSummary }
        val g = if (tot > 0) tod[0].toDouble() / tot else 0.0
        val gm = if (tot > 0) tod[1].toDouble() / tot else 0.0
        return Result(days, tod, tot, week, types, topics.size, summ, g, gm)
    }
}
