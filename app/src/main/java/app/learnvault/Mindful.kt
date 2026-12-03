package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Mindful Launch: before one of the apps the learner picked under "Lock these apps" opens, a full-screen pause
 * shows a breathing circle, a countdown, the learner's goal and today's open count. "Go back" closes the app;
 * "Open anyway" waits for the countdown and then gives a short free pass (2 / 5 / 10 minutes) for that app.
 * The same list is reused, nothing is uploaded, and the pause stays quiet while a phone lock, focus session or
 * study lock is running (that lock does its own job).
 */
object Mindful {
    private const val K = "mindful_launch"
    private const val DEFAULT_DELAY = 10
    private const val DEFAULT_PASS = 5
    private val DELAYS = setOf(5, 10, 15)
    private val PASSES = setOf(2, 5, 10)
    private val LOCK = Any()

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun read(ctx: Context): JSONObject = synchronized(LOCK) {
        try { JSONObject(sp(ctx).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
    }

    private fun write(ctx: Context, o: JSONObject) {
        synchronized(LOCK) { sp(ctx).edit().putString(K, o.toString()).apply() }
    }

    private fun delayOf(o: JSONObject): Int {
        val d = o.optInt("delay", DEFAULT_DELAY)
        return if (d in DELAYS) d else DEFAULT_DELAY
    }

    private fun passOf(o: JSONObject): Int {
        val p = o.optInt("pass", DEFAULT_PASS)
        return if (p in PASSES) p else DEFAULT_PASS
    }

    /** Today's per-app counts. A new day starts from zero, the old numbers are dropped. */
    private fun countsOf(o: JSONObject): JSONObject =
        if (o.optString("day", "") == today()) (o.optJSONObject("counts") ?: JSONObject()) else JSONObject()

    fun status(ctx: Context): JSONObject {
        val o = read(ctx)
        val now = System.currentTimeMillis()
        val until = o.optLong("pass_until", 0L)
        val passPkg = if (until > now) o.optString("pass_pkg", "") else ""
        val left = if (passPkg.isNotEmpty()) (until - now + 999L) / 1000L else 0L
        return JSONObject()
            .put("on", o.optBoolean("on", false))
            .put("delay", delayOf(o))
            .put("pass", passOf(o))
            .put("counts", countsOf(o))
            .put("pass_pkg", passPkg)
            .put("pass_left", left)
            .put("apps", JSONArray(AppLock.chosen(ctx).toList()))
    }

    /** json: {"on":true,"delay":10,"pass":5}. Returns null when saved, else the text to show. */
    fun save(ctx: Context, json: String): String? = synchronized(LOCK) { saveLocked(ctx, json) }

    private fun saveLocked(ctx: Context, json: String): String? {
        val n = try { JSONObject(json) } catch (e: Throwable) { return "bad data" }
        val on = n.optBoolean("on", false)
        if (on && AppLock.chosen(ctx).isEmpty()) return "Choose the apps first in Lock these apps."
        val o = read(ctx)
        val day = today()
        if (o.optString("day", "") != day) {
            o.put("day", day).put("counts", JSONObject()).put("pass_pkg", "").put("pass_until", 0L)
        }
        o.put("on", on)
        val d = n.optInt("delay", delayOf(o))
        o.put("delay", if (d in DELAYS) d else DEFAULT_DELAY)
        val p = n.optInt("pass", passOf(o))
        o.put("pass", if (p in PASSES) p else DEFAULT_PASS)
        write(ctx, o)
        return null
    }

    /** True when the pause screen should come before [pkg] opens. */
    fun shouldShow(ctx: Context, pkg: String): Boolean {
        if (pkg.isEmpty() || pkg == ctx.packageName) return false
        val o = read(ctx)
        if (!o.optBoolean("on", false)) return false
        if (pkg !in AppLock.chosen(ctx)) return false
        if (AppLock.blocked(ctx, pkg)) return false          // the app lock already handles it
        if (StudyLock.activeNow(ctx)) return false           // phone lock / study lock is running
        if (FocusGuard.active(ctx)) return false             // a focus session is running
        val now = System.currentTimeMillis()
        if (o.optString("pass_pkg", "") == pkg && o.optLong("pass_until", 0L) > now) return false
        if (pkg == allowedPkg && now - allowedAt < 8000L) return false
        return true
    }

    @Volatile private var allowedPkg = ""
    @Volatile private var allowedAt = 0L

    /** Counts one open for today and returns the new number. */
    fun markShown(ctx: Context, pkg: String): Int = synchronized(LOCK) {
        val o = read(ctx)
        val day = today()
        val c = if (o.optString("day", "") == day) (o.optJSONObject("counts") ?: JSONObject()) else JSONObject()
        val n = c.optInt(pkg, 0) + 1
        c.put(pkg, n)
        o.put("day", day).put("counts", c)
        write(ctx, o)
        n
    }

    /** "Open anyway": lets this app stay open for the chosen minutes, then the pause comes again. */
    fun allow(ctx: Context, pkg: String): Int = synchronized(LOCK) {
        val o = read(ctx)
        val min = passOf(o)
        val now = System.currentTimeMillis()
        o.put("pass_pkg", pkg).put("pass_until", now + min * 60_000L)
        write(ctx, o)
        allowedPkg = pkg
        allowedAt = now
        min
    }

    fun goal(ctx: Context): String = try { Store(ctx).goal.trim() } catch (e: Throwable) { "" }
}
