package app.learnvault.data

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Spaced revision, ported 1:1 from index.html (v4.76 "FSRS-style memory model": fsClamp, fsR, fsGap, fsNext, rrecord,
 * recall, nextDue, dueList). Pure Kotlin, no Android classes, so it runs in plain JVM unit tests and is compared with
 * golden files made by the original JavaScript (tests/golden/srs.json, tools: tests/golden/gen_golden.mjs).
 *
 * Times are epoch milliseconds held in Double (like JS numbers).
 */
object Srs {
    const val DAY: Double = 864e5
    private val INT: IntArray = intArrayOf(1, 3, 7, 14, 30)
    private val FW: DoubleArray = doubleArrayOf(0.4, 0.6, 2.4, 5.8, 4.93, 0.94, 0.86, 0.01, 1.49, 0.14, 0.94, 2.18, 0.05, 0.34, 1.26, 0.29, 2.61)
    private const val RET: Double = 0.9
    private const val MAXD: Double = 365.0

    /** One quiz question's memory state (the JS fields s, d, due, last, n, st). null = field missing, like undefined in JS. */
    class Card(
        var s: Double? = null,
        var d: Double? = null,
        var due: Double? = null,
        var last: Double? = null,
        var n: Int = 0,
        var st: Int = 0
    )

    class Next(val s: Double, val d: Double, val due: Double)

    /** JS Math.round: halves go up. */
    fun jsRound(x: Double): Double = Math.floor(x + 0.5)

    fun clamp(d: Double): Double = min(10.0, max(1.0, d))
    fun retrievability(t: Double, s: Double): Double = 1.0 / (1.0 + t / (9.0 * s))
    fun gap(s: Double): Double = min(MAXD, max(1.0, jsRound(9.0 * s * (1.0 / RET - 1.0))))

    fun next(q: Card, g: Int, now: Double): Next {
        val w = FW
        var s: Double
        var d: Double
        val s0 = q.s
        if (!(s0 != null && s0 > 0.0)) {
            if (!(q.n > 0)) {
                val first = w[g - 1]
                return Next(first, clamp(w[4] - (g - 3) * w[5]), now + (if (g == 1) 1.0 else gap(first)) * DAY)
            }
            s = INT[min(max(q.st, 0), 4)].toDouble()
            d = 5.0
        } else {
            s = s0
            d = q.d ?: 0.0
        }
        if (!(d > 0.0)) d = 5.0
        val last = q.last
        val t = if (last != null) max(0.0, (now - last) / DAY) else s
        val r = retrievability(t, s)
        val d2 = clamp(w[7] * w[4] + (1.0 - w[7]) * (d - w[6] * (g - 3)))
        var s2: Double
        if (g == 1) {
            s2 = min(s, max(0.1, w[11] * d.pow(-w[12]) * ((s + 1.0).pow(w[13]) - 1.0) * exp(w[14] * (1.0 - r))))
        } else {
            s2 = s * (1.0 + exp(w[8]) * (11.0 - d) * s.pow(-w[9]) * (exp(w[10] * (1.0 - r)) - 1.0))
        }
        s2 = min(s2, MAXD * 3.0)
        return Next(s2, d2, now + (if (g == 1) 1.0 else gap(s2)) * DAY)
    }

    /** rrecord(ok): update one answered question. Returns true when it must be asked again in the same session (wrong answer). */
    fun record(q: Card, ok: Boolean, now: Double): Boolean {
        val f = next(q, if (ok) 3 else 1, now)
        q.s = f.s
        q.d = f.d
        q.due = f.due
        q.last = now
        q.n = q.n + 1
        if (ok) {
            q.st = min(q.st + 1, 5)
        } else {
            q.st = 0
        }
        return !ok
    }

    /** One answer in the quiz log (qlog entry [time, 1|0]). */
    class QLogEntry(val t: Double, val ok: Int)

    /** recall(): percent right over the last 30 days, or null when nothing was answered. */
    fun recall(log: List<QLogEntry>, now: Double): Int? {
        val c = now - 30.0 * DAY
        var count = 0
        var sum = 0.0
        for (e in log) {
            if (e.t >= c) {
                count++
                sum += e.ok
            }
        }
        return if (count == 0) null else jsRound(100.0 * sum / count).toInt()
    }

    /** A question together with where it lives (note/video id, index in its set, title of the owner). */
    class Ref(val id: String, val index: Int, val title: String, val card: Card)

    /** dueList(): questions due now, weakest topics first (weak = how many times the memory log flagged the title), then most practised, then oldest due. */
    fun dueList(all: List<Ref>, now: Double, weak: Map<String, Int>): List<Ref> {
        val due = all.filter { (it.card.due ?: 0.0) <= now }
        fun wk(r: Ref): Int = weak[r.title.lowercase()] ?: 0
        return due.sortedWith(Comparator { a, b ->
            val c1 = wk(b).compareTo(wk(a))
            if (c1 != 0) return@Comparator c1
            val c2 = b.card.n.compareTo(a.card.n)
            if (c2 != 0) return@Comparator c2
            (a.card.due ?: 0.0).compareTo(b.card.due ?: 0.0)
        })
    }

    /** nextDue(): earliest due time that is still in the future, 0 when none. */
    fun nextDue(all: List<Ref>, now: Double): Double {
        var m = 0.0
        for (r in all) {
            val d = r.card.due ?: 0.0
            if (d > now && (m == 0.0 || d < m)) m = d
        }
        return m
    }
}
