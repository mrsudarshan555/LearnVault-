package app.learnvault.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Focus minutes the page kept in localStorage "lvfst" ({days:{"yyyy-MM-dd":min},tot:min,n:sessions}).
 * A session can be finished after the app process was killed, so this is plain SharedPreferences and not Compose state.
 */
object FocusStore {
    private const val KEY = "focus_stats"
    private const val RUN = "focus_run"

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun dayKey(ms: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))

    private fun empty(): JSONObject = JSONObject().put("days", JSONObject()).put("tot", 0).put("n", 0)

    private fun normalize(o: JSONObject): JSONObject {
        val days = o.optJSONObject("days") ?: JSONObject()
        val out = JSONObject()
        val it = days.keys()
        while (it.hasNext()) {
            val k = it.next()
            val v = days.optInt(k, 0)
            if (k.length == 10 && v > 0) out.put(k, v)
        }
        return JSONObject().put("days", out).put("tot", o.optInt("tot", 0).coerceAtLeast(0))
            .put("n", o.optInt("n", 0).coerceAtLeast(0))
    }

    private fun parse(s: String?): JSONObject? = try {
        if (s.isNullOrBlank()) null else JSONObject(s)
    } catch (e: Throwable) { null }

    /** The old HTML app's lvfst, once, so focus history is not lost when the native build starts. */
    private fun fromLegacy(ctx: Context): JSONObject? {
        val s = LegacyMigration.readLegacy(ctx)?.optString("lvfst", "") ?: ""
        return parse(s)
    }

    fun read(ctx: Context): JSONObject {
        val sp = sp(ctx)
        val own = parse(sp.getString(KEY, null))
        if (own != null) return normalize(own)
        val old = fromLegacy(ctx)
        val o = normalize(old ?: empty())
        sp.edit().putString(KEY, o.toString()).apply()
        return o
    }

    private fun write(ctx: Context, o: JSONObject) {
        sp(ctx).edit().putString(KEY, normalize(o).toString()).apply()
    }

    fun add(ctx: Context, minutes: Int) {
        if (minutes < 1) return
        val o = read(ctx)
        val days = o.optJSONObject("days") ?: JSONObject()
        val k = dayKey()
        days.put(k, days.optInt(k, 0) + minutes)
        o.put("days", days).put("tot", o.optInt("tot", 0) + minutes).put("n", o.optInt("n", 0) + 1)
        write(ctx, o)
    }

    fun today(ctx: Context): Int = read(ctx).optJSONObject("days")?.optInt(dayKey(), 0) ?: 0

    fun total(ctx: Context): Int = read(ctx).optInt("tot", 0)

    fun streak(ctx: Context): Int {
        val days = read(ctx).optJSONObject("days") ?: return 0
        var back = if (days.optInt(dayKey(), 0) > 0) 0 else 1
        var n = 0
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 12); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        while (back < 400) {
            c.add(Calendar.DAY_OF_YEAR, if (n == 0) -back else -1)
            val k = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.time)
            if (days.optInt(k, 0) <= 0) break
            n++
            back++
        }
        return n
    }

    /** Math.round(tot / 6) / 10, exactly like stLine() in the page. */
    fun totalHours(ctx: Context): Double = Math.round(total(ctx) / 6.0) / 10.0

    fun line(ctx: Context): String {
        val st = streak(ctx)
        val h = totalHours(ctx)
        val hs = if (h % 1.0 == 0.0) h.toInt().toString() else h.toString()
        return "Today ${today(ctx)} min \u00b7 Streak $st ${if (st == 1) "day" else "days"} \u00b7 Total $hs h"
    }

    fun running(ctx: Context): Boolean = FocusSession.state(ctx).optBoolean("on", false)

    // ----- the running session (screen re-opens after the WebView-free app restarts) -----
    fun readRun(ctx: Context): JSONObject? = parse(sp(ctx).getString(RUN, null))
    fun writeRun(ctx: Context, o: JSONObject?) {
        if (o == null) sp(ctx).edit().remove(RUN).apply() else sp(ctx).edit().putString(RUN, o.toString()).apply()
    }

    fun days(ctx: Context): Map<String, Int> {
        val d = read(ctx).optJSONObject("days") ?: return emptyMap()
        val out = LinkedHashMap<String, Int>()
        val it = d.keys()
        while (it.hasNext()) {
            val k = it.next()
            out[k] = d.optInt(k, 0)
        }
        return out
    }

    fun daysArray(ctx: Context): JSONArray {
        val a = JSONArray()
        days(ctx).toSortedMap().forEach { (k, v) -> if (v > 0) a.put(k) }
        return a
    }
}
