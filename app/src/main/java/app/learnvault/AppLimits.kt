package app.learnvault

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import org.json.JSONObject
import java.util.Calendar

/**
 * रोज़ की ऐप समय-सीमा (Regain के app limit जैसी). हर ऐप के लिए मिनट तय होते हैं; आज का इस्तेमाल Android के UsageStats से पढ़ा जाता है.
 * सीमा पूरी हो तो ReelWatcher पूरी स्क्रीन का cover दिखाता है; "5 more minutes" आज के लिए 5 मिनट बढ़ा देता है.
 * सब कुछ "lv_native" की "app_limits" key में रहता है. Focus चालू होना ज़रूरी नहीं.
 */
object AppLimits {
    private const val K = "app_limits"
    private const val MAX = 40
    const val WAIT_SEC = 7          // Regain: APP_LIMIT_REACHED_WAIT_TIME
    const val EXTRA_MIN = 5
    private val LOCK = Any()

    @Volatile private var hotMap: Map<String, Int> = emptyMap()   // pkg -> limit minutes
    @Volatile private var hotAt = 0L
    private val usedCache = HashMap<String, Pair<Long, Int>>()   // pkg -> (time, minutes)

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun day(): String {
        val c = Calendar.getInstance()
        return "" + c.get(Calendar.YEAR) + "-" + c.get(Calendar.DAY_OF_YEAR)
    }

    private fun fresh(ctx: Context): JSONObject = try {
        val o = JSONObject(sp(ctx).getString(K, "{}") ?: "{}")
        if (o.optJSONObject("lim") == null) o.put("lim", JSONObject())
        if (o.optJSONObject("ext") == null) o.put("ext", JSONObject())
        // extra minutes सिर्फ़ आज के लिए हैं
        if (o.optString("day") != day()) { o.put("ext", JSONObject()); o.put("day", day()) }
        o
    } catch (e: Throwable) { JSONObject().put("lim", JSONObject()).put("ext", JSONObject()).put("day", day()) }

    private fun save(ctx: Context, o: JSONObject) {
        synchronized(LOCK) { try { sp(ctx).edit().putString(K, o.toString()).commit() } catch (e: Throwable) { } }
        hotAt = 0L
        usedCache.clear()
    }

    private fun hot(ctx: Context) {
        val n = System.currentTimeMillis()
        if (n - hotAt < 3000L) return
        val o = fresh(ctx)
        val lim = o.optJSONObject("lim") ?: JSONObject()
        val ext = o.optJSONObject("ext") ?: JSONObject()
        val m = HashMap<String, Int>()
        val ks = lim.keys()
        while (ks.hasNext()) {
            val p = ks.next()
            val v = lim.optInt(p, 0)
            if (v > 0) m[p] = v + ext.optInt(p, 0)
        }
        hotMap = m; hotAt = n
    }

    /** कोई भी सीमा तय है? (सस्ती जाँच, हर event पर चल सकती है) */
    fun any(ctx: Context): Boolean { hot(ctx); return hotMap.isNotEmpty() }

    fun limited(ctx: Context, pkg: String): Boolean { hot(ctx); return hotMap.containsKey(pkg) }

    fun hasPermission(ctx: Context): Boolean = try {
        val ao = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        else @Suppress("DEPRECATION") ao.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Throwable) { false }

    /** आज (रात 12 बजे से अब तक) इस ऐप के foreground में बिताए मिनट; permission न हो तो -1. */
    fun usedMin(ctx: Context, pkg: String): Int {
        val now = System.currentTimeMillis()
        val c = usedCache[pkg]
        if (c != null && now - c.first < 4000L) return c.second
        if (!hasPermission(ctx)) return -1
        val v = try {
            val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            val m = usm.queryAndAggregateUsageStats(cal.timeInMillis, now)
            ((m[pkg]?.totalTimeInForeground ?: 0L) / 60000L).toInt()
        } catch (e: Throwable) { 0 }
        usedCache[pkg] = Pair(now, v)
        return v
    }

    /** इस ऐप की सीमा पूरी हो चुकी है? */
    fun exceeded(ctx: Context, pkg: String): Boolean {
        hot(ctx)
        val lim = hotMap[pkg] ?: return false
        val u = usedMin(ctx, pkg)
        return u >= 0 && u >= lim
    }

    private val warned = HashSet<String>()

    /** सीमा से पहले की चेतावनी: 1-5 मिनट बचे हों तो एक बार (दिन + ऐप + कुल सीमा पर) संदेश, वरना null. */
    fun preWarn(ctx: Context, pkg: String): String? {
        hot(ctx)
        val lim = hotMap[pkg] ?: return null
        val u = usedMin(ctx, pkg)
        if (u < 0) return null
        val left = lim - u
        if (left < 1 || left > 5) return null
        val key = day() + "|" + pkg + "|" + lim
        if (!warned.add(key)) return null
        val label = try { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Throwable) { pkg }
        return "$label: $left min left today"
    }

    /** Widget के लिए: (नाम, आज के मिनट, सीमा), सबसे ज़्यादा इस्तेमाल वाले पहले. */
    fun summary(ctx: Context): List<Triple<String, Int, Int>> {
        val app = ctx.applicationContext
        val o = fresh(app)
        val lim = o.optJSONObject("lim") ?: return emptyList()
        val ext = o.optJSONObject("ext") ?: JSONObject()
        val out = ArrayList<Triple<String, Int, Int>>()
        val ks = lim.keys()
        while (ks.hasNext()) {
            val p = ks.next()
            val label = try { app.packageManager.getApplicationLabel(app.packageManager.getApplicationInfo(p, 0)).toString() } catch (e: Throwable) { p }
            out.add(Triple(label, usedMin(app, p).coerceAtLeast(0), lim.optInt(p) + ext.optInt(p, 0)))
        }
        out.sortByDescending { it.second * 100 / it.third.coerceAtLeast(1) }
        return out
    }

    fun set(ctx: Context, pkg: String, minutes: Int): String? {
        val app = ctx.applicationContext
        if (pkg.isBlank() || pkg == app.packageName) return "Cannot limit this app"
        synchronized(LOCK) {
            val o = fresh(app)
            val lim = o.optJSONObject("lim") ?: JSONObject().also { o.put("lim", it) }
            if (minutes <= 0) lim.remove(pkg)
            else {
                if (lim.length() >= MAX && !lim.has(pkg)) return "List is full (max $MAX apps)"
                lim.put(pkg, minutes.coerceAtMost(600))
            }
            save(app, o)
        }
        try { UsageWidget.refresh(app) } catch (e: Throwable) { }
        return null
    }

    fun addExtra(ctx: Context, pkg: String) {
        val app = ctx.applicationContext
        synchronized(LOCK) {
            val o = fresh(app)
            val ext = o.optJSONObject("ext") ?: JSONObject().also { o.put("ext", it) }
            ext.put(pkg, ext.optInt(pkg, 0) + EXTRA_MIN)
            save(app, o)
        }
        RLog.add("app limit: +$EXTRA_MIN min for $pkg")
    }

    fun clear(ctx: Context) {
        val app = ctx.applicationContext
        synchronized(LOCK) { save(app, JSONObject().put("lim", JSONObject()).put("ext", JSONObject()).put("day", day())) }
    }

    /** पेज के लिए: permission, और हर सीमा के साथ आज का इस्तेमाल. */
    fun status(ctx: Context): JSONObject {
        val app = ctx.applicationContext
        val o = fresh(app)
        val lim = o.optJSONObject("lim") ?: JSONObject()
        val out = JSONObject()
        val ks = lim.keys()
        while (ks.hasNext()) {
            val p = ks.next()
            out.put(p, JSONObject().put("m", lim.optInt(p)).put("u", usedMin(app, p)))
        }
        return JSONObject().put("perm", hasPermission(app)).put("limits", out)
    }
}
