package app.learnvault

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import java.io.ByteArrayOutputStream
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * "Lock these apps": the learner picks apps; while the rule is active (all day, or inside a daily time window),
 * opening one of them sends the learner back to the home screen. Phone, contacts, clock, Settings, the home
 * screen app and LearnVault itself can never be picked. The rule is either a timer (30 min, 1 hour...) that ends by itself,
 * a daily window, or all day until stopped. While it is active it cannot be edited; it can only be stopped in two steps
 * (ask, wait 2 minutes, confirm) so stopping is never an impulse.
 */
object AppLock {
    private const val K = "app_lock"
    private const val MAX_APPS = 60
    private val NEVER = setOf(
        "com.android.settings", "com.android.phone", "com.android.dialer", "com.google.android.dialer", "com.android.emergency",
        "com.android.contacts", "com.google.android.contacts", "com.google.android.deskclock", "com.android.deskclock", "com.android.systemui"
    )

    @Volatile private var cached: JSONObject? = null
    @Volatile private var cachedAt = 0L

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun read(ctx: Context): JSONObject {
        val n = System.currentTimeMillis()
        val c = cached
        if (c != null && n - cachedAt < 1500L) return c
        val o = try { JSONObject(sp(ctx).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
        cached = o; cachedAt = n
        return o
    }

    private fun pkgs(o: JSONObject): Set<String> {
        val a = o.optJSONArray("pkgs") ?: return emptySet()
        val s = HashSet<String>()
        for (i in 0 until a.length()) { val p = a.optString(i); if (p.isNotEmpty()) s.add(p) }
        return s
    }

    private fun minutes(s: String): Int {
        val p = s.split(":")
        return (p.getOrNull(0)?.trim()?.toIntOrNull() ?: 0) * 60 + (p.getOrNull(1)?.trim()?.toIntOrNull() ?: 0)
    }

    private fun validTime(s: String): Boolean {
        val p = s.split(":")
        val h = p.getOrNull(0)?.trim()?.toIntOrNull() ?: return false
        val m = p.getOrNull(1)?.trim()?.toIntOrNull() ?: return false
        return p.size == 2 && h in 0..23 && m in 0..59
    }

    private fun inWindow(o: JSONObject): Boolean {
        val f = o.optString("from", "")
        val t = o.optString("to", "")
        if (f.isEmpty() || t.isEmpty()) return true
        val c = Calendar.getInstance()
        val now = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        val a = minutes(f)
        val b = minutes(t)
        return if (a == b) true else if (a < b) (now >= a && now < b) else (now >= a || now < b)
    }

    /** A timer lock (until > 0) runs until that time and then ends by itself; otherwise the daily window / all day rule applies. */
    private fun timerOver(o: JSONObject, now: Long = System.currentTimeMillis()): Boolean {
        val u = o.optLong("until", 0L)
        return u > 0L && now >= u
    }

    private fun active(o: JSONObject): Boolean {
        if (!o.optBoolean("on", false) || pkgs(o).isEmpty()) return false
        val u = o.optLong("until", 0L)
        return if (u > 0L) System.currentTimeMillis() < u else inWindow(o)
    }

    /** How long the learner must wait after asking to stop, so stopping is never an impulse. */
    private const val STOP_WAIT_MS = 120_000L
    /** After the wait is over the stop can be confirmed for this long, then the request lapses. */
    private const val STOP_OPEN_MS = 600_000L

    /** True when [pkg] must not be open right now. */
    fun blocked(ctx: Context, pkg: String): Boolean {
        if (pkg.isEmpty() || pkg == ctx.packageName || pkg in NEVER) return false
        val o = read(ctx)
        return active(o) && pkg in pkgs(o)
    }

    /** The apps the learner picked under "Lock these apps" / "Blocked apps" (never the ones that must stay open). Used by Ultra Focus. */
    fun chosen(ctx: Context): Set<String> = pkgs(read(ctx)) - NEVER - ctx.packageName

    fun status(ctx: Context): JSONObject {
        val o = try { JSONObject(sp(ctx).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
        val now = System.currentTimeMillis()
        val over = timerOver(o, now)
        val sa = o.optLong("stop_at", 0L)
        val stopOpen = sa > 0L && now - sa < STOP_WAIT_MS + STOP_OPEN_MS
        return JSONObject()
            .put("on", o.optBoolean("on", false) && !over)
            .put("pkgs", JSONArray(pkgs(o).toList()))
            .put("from", o.optString("from", ""))
            .put("to", o.optString("to", ""))
            .put("until", if (over) 0L else o.optLong("until", 0L))
            .put("active", active(o))
            .put("stop_wait", if (stopOpen) Math.max(0L, (sa + STOP_WAIT_MS - now + 999L) / 1000L) else -1L)
    }

    /** json: {"on":true,"pkgs":["com.x"],"from":"09:00","to":"18:00"} (from and to both empty = all day). Returns null when saved, else the text to show. */
    fun save(ctx: Context, json: String): String? {
        val app = ctx.applicationContext
        if (FocusGuard.running(app)) return "A focus session is running. Blocked apps cannot be changed until it ends."
        val old = try { JSONObject(sp(app).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
        if (active(old)) return "App lock is running now. It cannot be changed until it ends."
        val n = try { JSONObject(json) } catch (e: Throwable) { return "bad data" }
        val from = n.optString("from", "").trim()
        val to = n.optString("to", "").trim()
        if ((from.isEmpty() != to.isEmpty()) || (from.isNotEmpty() && (!validTime(from) || !validTime(to)))) return "Choose both times, or leave both empty for all day."
        val list = LinkedHashSet<String>()
        val a = n.optJSONArray("pkgs")
        if (a != null) for (i in 0 until a.length()) {
            val p = a.optString(i).trim()
            if (p.isNotEmpty() && p != app.packageName && p !in NEVER) list.add(p)
        }
        if (list.size > MAX_APPS) return "Choose at most $MAX_APPS apps."
        val on = n.optBoolean("on", false) && list.isNotEmpty()
        // mins > 0: a timer lock that ends by itself. mins == 0: the daily window (from/to) or all day until stopped.
        val mins = n.optInt("mins", 0).coerceIn(0, 24 * 60)
        val until = if (on && mins > 0) System.currentTimeMillis() + mins * 60_000L else 0L
        val o = JSONObject().put("on", on).put("pkgs", JSONArray(list.toList())).put("from", if (mins > 0) "" else from).put("to", if (mins > 0) "" else to)
            .put("until", until).put("stop_at", 0L)
        sp(app).edit().putString(K, o.toString()).commit()
        cached = null
        return null
    }

    /** Step 1 of stopping a lock that is running: starts the wait. Returns null when started, else the text to show. */
    fun requestStop(ctx: Context): String? {
        val app = ctx.applicationContext
        val o = try { JSONObject(sp(app).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
        if (!active(o)) return "App lock is not running."
        val now = System.currentTimeMillis()
        val sa = o.optLong("stop_at", 0L)
        if (sa > 0L && now - sa < STOP_WAIT_MS + STOP_OPEN_MS) return null   // already waiting
        o.put("stop_at", now)
        sp(app).edit().putString(K, o.toString()).commit()
        cached = null
        return null
    }

    /** Step 2: after the wait, really turns the lock off. Returns null when it is off, else the text to show. */
    fun confirmStop(ctx: Context): String? {
        val app = ctx.applicationContext
        val o = try { JSONObject(sp(app).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }
        val sa = o.optLong("stop_at", 0L)
        val now = System.currentTimeMillis()
        if (sa <= 0L) return "Ask to stop first."
        if (now - sa >= STOP_WAIT_MS + STOP_OPEN_MS) {
            o.put("stop_at", 0L); sp(app).edit().putString(K, o.toString()).commit(); cached = null
            return "The stop request ran out. Ask again."
        }
        val left = (sa + STOP_WAIT_MS - now + 999L) / 1000L
        if (left > 0L) return "Wait " + left + " more seconds, then confirm."
        o.put("on", false).put("until", 0L).put("stop_at", 0L)
        sp(app).edit().putString(K, o.toString()).commit()
        cached = null
        return null
    }

    fun cancelStop(ctx: Context) {
        val app = ctx.applicationContext
        val o = try { JSONObject(sp(app).getString(K, "{}") ?: "{}") } catch (e: Throwable) { return }
        o.put("stop_at", 0L)
        sp(app).edit().putString(K, o.toString()).commit()
        cached = null
    }

    /** Apps with a launcher icon, minus the ones that must never be locked. [{"p":package,"n":name}] */
    fun installed(ctx: Context): JSONArray {
        val pm = ctx.packageManager
        val skip = HashSet<String>(NEVER)
        skip.add(ctx.packageName)
        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            for (r in pm.queryIntentActivities(home, 0)) skip.add(r.activityInfo.packageName)
        } catch (e: Throwable) { }
        val seen = HashSet<String>()
        val rows = ArrayList<Pair<String, String>>()
        try {
            val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            for (r in pm.queryIntentActivities(main, 0)) {
                val p = r.activityInfo.packageName
                if (p in skip || !seen.add(p)) continue
                rows.add(Pair(p, r.loadLabel(pm).toString()))
            }
        } catch (e: Throwable) { }
        rows.sortBy { it.second.lowercase() }
        val out = JSONArray()
        for (r in rows) out.put(JSONObject().put("p", r.first).put("n", r.second))
        return out
    }

    private val iconCache = HashMap<String, String>()

    /** {package: "data:image/png;base64,..."} for the apps in [installed], so the page can show real icons. Kept in memory after the first call. */
    fun icons(ctx: Context): JSONObject {
        val pm = ctx.packageManager
        val out = JSONObject()
        val arr = installed(ctx)
        for (i in 0 until arr.length()) {
            val p = arr.getJSONObject(i).getString("p")
            var c = synchronized(iconCache) { iconCache[p] }
            if (c == null) { c = encodeIcon(pm, p); if (c != null) synchronized(iconCache) { iconCache[p] = c } }
            if (c != null) out.put(p, c)
        }
        return out
    }

    private fun encodeIcon(pm: PackageManager, p: String): String? = try {
        val d = pm.getApplicationIcon(p)
        val sz = 72
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, sz, sz)
        d.draw(Canvas(bmp))
        val bo = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, bo)
        bmp.recycle()
        "data:image/png;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
    } catch (e: Throwable) { null }
}
