package app.learnvault

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Count only reels that are not for my goal."
 * The idea (taken from how blocking apps work, no code copied): decide by CHANNEL, not by every single video.
 *  1. A channel the learner already saved a real video note from is good.
 *  2. A channel the learner marked good / bad by hand is final.
 *  3. Any other channel is asked from Gemini ONCE ("is this channel for this goal?") and the answer is kept for 30 days.
 * Only channels judged bad count toward the reel limit. A channel that is unknown or unsure is never counted.
 * Off by default, because the channel name and one video title go to Gemini when it is on.
 */
object ChannelGate {
    private const val KEY = "chan_gate"
    private const val KEEP_MS = 30L * 24 * 3600 * 1000
    private const val MAX = 200
    private val LOCK = Any()
    private val pending = HashMap<String, Int>()      // channel key -> reels waiting for the answer
    private val failUntil = HashMap<String, Long>()   // channel key -> do not ask again before this time
    @Volatile private var notesAt = 0L
    @Volatile private var notesSet: Set<String> = emptySet()

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun read(ctx: Context): JSONObject = try {
        val o = JSONObject(sp(ctx).getString(KEY, "{}") ?: "{}")
        if (o.optJSONObject("ch") == null) o.put("ch", JSONObject())
        o
    } catch (e: Exception) { JSONObject().put("on", false).put("ch", JSONObject()) }

    private fun write(ctx: Context, o: JSONObject) {
        try { sp(ctx).edit().putString(KEY, o.toString()).commit() } catch (e: Exception) { }
    }

    /** Letters and digits only, lower case: "@Khan Academy" and "khan academy" are one channel. */
    fun norm(s: String): String {
        val sb = StringBuilder()
        for (ch in s.lowercase()) if (ch.isLetterOrDigit()) sb.append(ch)
        return sb.toString().take(60)
    }

    private fun goalHash(goal: String): String = goal.trim().lowercase().hashCode().toString()

    fun enabled(ctx: Context): Boolean = synchronized(LOCK) { read(ctx).optBoolean("on", false) }

    /** Channels of real videos the learner saved as notes (not auto-made reel notes). They are always good. */
    private fun fromNotes(ctx: Context): Set<String> {
        val now = System.currentTimeMillis()
        if (now - notesAt < 60_000L) return notesSet
        val out = HashSet<String>()
        try {
            val a = Store(ctx).all()
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                if (x.optInt("rl", 0) == 1) continue
                val k = norm(x.optString("channel"))
                if (k.isNotEmpty()) out.add(k)
            }
        } catch (e: Throwable) { }
        notesSet = out; notesAt = now
        return out
    }

    private fun netOk(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val c = cm.getNetworkCapabilities(cm.activeNetwork)
        c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            !(Store(ctx).wifiOnly && c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
    } catch (e: Throwable) { false }

    /**
     * Should this reel count toward the reel limit?
     * true = yes (rule is off, or the channel is judged bad); false = no (good channel); null = not known now (not counted).
     * When the channel is new, Gemini is asked in the background; if it answers "bad", the waiting reels are counted then.
     */
    fun offGoal(ctx: Context, platform: String, channel: String, title: String): Boolean? {
        val app = ctx.applicationContext
        val o = synchronized(LOCK) { read(app) }
        if (!o.optBoolean("on", false)) return true
        val k = norm(channel)
        if (k.isEmpty()) return null
        if (fromNotes(app).contains(k)) return false
        val st = Store(app)
        val gh = goalHash(st.goal)
        val e = o.optJSONObject("ch")?.optJSONObject(k)
        if (e != null) {
            val v = e.optString("v")
            if (e.optString("s") == "user") return if (v == "bad") true else if (v == "good") false else null
            if (e.optString("g") == gh && System.currentTimeMillis() - e.optLong("t", 0L) < KEEP_MS) {
                return when (v) { "good" -> false; "bad" -> true; else -> null }
            }
        }
        if (st.key.isBlank() || st.goal.isBlank() || !netOk(app)) return null
        val now = System.currentTimeMillis()
        synchronized(pending) {
            if ((failUntil[k] ?: 0L) > now) return null
            val n = pending[k]
            if (n != null) { pending[k] = n + 1; return null }
            pending[k] = 1
        }
        val goal = st.goal; val key = st.key
        Thread {
            val r = try { Ai.channelFit(key, goal, platform, channel, title) } catch (x: Throwable) { Ai.Result(null, "error") }
            val fit = r.data?.optString("fit", "")?.lowercase() ?: ""
            val verdict = when (fit) { "yes" -> "good"; "no" -> "bad"; "unsure" -> "unsure"; else -> "" }
            val waiting: Int
            synchronized(pending) {
                waiting = pending.remove(k) ?: 0
                if (verdict.isEmpty()) failUntil[k] = System.currentTimeMillis() + 120_000L
            }
            if (verdict.isNotEmpty()) {
                remember(app, k, channel, verdict, "ai", gh)
                if (verdict == "bad") for (i in 0 until waiting) try { StudyLock.reelSeen(app) } catch (x: Throwable) { }
            }
        }.start()
        return null
    }

    /** What the learner decided about a channel: "good" (marked good, or a real video note was saved from it), "bad" (marked bad) or null. Final, no AI. */
    fun userVerdict(ctx: Context, channel: String): String? {
        val app = ctx.applicationContext
        val k = norm(channel)
        if (k.isEmpty()) return null
        val e = synchronized(LOCK) { read(app) }.optJSONObject("ch")?.optJSONObject(k)
        if (e != null && e.optString("s") == "user") {
            val v = e.optString("v")
            if (v == "good" || v == "bad") return v
        }
        return if (fromNotes(app).contains(k)) "good" else null
    }

    /** The goal guard shows the channels it judged in the "Channels seen" list, so the learner can mark one Good or Bad by hand. */
    fun seen(ctx: Context, channel: String, good: Boolean) {
        val k = norm(channel)
        if (k.isEmpty()) return
        val app = ctx.applicationContext
        val e = synchronized(LOCK) { read(app) }.optJSONObject("ch")?.optJSONObject(k)
        if (e != null && e.optString("s") == "user") return
        remember(app, k, channel, if (good) "good" else "bad", "ai", goalHash(Store(app).goal))
    }

    private fun remember(ctx: Context, k: String, name: String, verdict: String, src: String, gh: String) {
        synchronized(LOCK) {
            val o = read(ctx)
            val ch = o.optJSONObject("ch") ?: JSONObject().also { o.put("ch", it) }
            ch.put(k, JSONObject().put("n", name.take(60)).put("v", verdict).put("s", src).put("t", System.currentTimeMillis()).put("g", gh))
            // keep it small: drop the oldest answers the learner did not set by hand
            while (ch.length() > MAX) {
                var oldK: String? = null; var oldT = Long.MAX_VALUE
                val keys = ch.keys()
                while (keys.hasNext()) {
                    val kk = keys.next(); val z = ch.optJSONObject(kk) ?: continue
                    if (z.optString("s") != "user" && z.optLong("t", 0L) < oldT) { oldT = z.optLong("t", 0L); oldK = kk }
                }
                if (oldK == null) break
                ch.remove(oldK)
            }
            write(ctx, o)
        }
    }

    /** The Settings page and the AI read this. */
    fun status(ctx: Context): JSONObject {
        val app = ctx.applicationContext
        val o = synchronized(LOCK) { read(app) }
        val st = Store(app)
        val list = ArrayList<JSONObject>()
        val ch = o.optJSONObject("ch") ?: JSONObject()
        val keys = ch.keys()
        while (keys.hasNext()) {
            val k = keys.next(); val z = ch.optJSONObject(k) ?: continue
            list.add(JSONObject().put("k", k).put("n", z.optString("n")).put("v", z.optString("v")).put("s", z.optString("s")).put("t", z.optLong("t", 0L)))
        }
        list.sortByDescending { it.optLong("t", 0L) }
        val arr = JSONArray()
        for (z in list.take(40)) arr.put(z)
        return JSONObject()
            .put("on", o.optBoolean("on", false))
            .put("has_key", st.key.isNotBlank())
            .put("has_goal", st.goal.isNotBlank())
            .put("list", arr)
    }

    fun setOn(ctx: Context, on: Boolean): String? {
        val app = ctx.applicationContext
        if (on) {
            val st = Store(app)
            if (st.key.isBlank()) return "Add your Gemini key in Settings first"
            if (st.goal.isBlank()) return "Set your study goal first"
        }
        synchronized(LOCK) { val o = read(app); o.put("on", on); write(app, o) }
        return null
    }

    /** verdict = good, bad, or forget (let Gemini decide again). */
    fun mark(ctx: Context, key: String, verdict: String): String? {
        val app = ctx.applicationContext
        val k = key.trim()
        if (k.isEmpty()) return "no channel"
        synchronized(LOCK) {
            val o = read(app)
            val ch = o.optJSONObject("ch") ?: return "no channel"
            val z = ch.optJSONObject(k) ?: return "no channel"
            when (verdict.trim().lowercase()) {
                "good", "bad" -> { z.put("v", verdict.trim().lowercase()); z.put("s", "user"); z.put("t", System.currentTimeMillis()) }
                "forget" -> ch.remove(k)
                else -> return "verdict must be good, bad or forget"
            }
            write(app, o)
        }
        return null
    }
}
