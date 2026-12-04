package app.learnvault

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Goal guard: decides, for ONE reel / short / video, whether it is for the learner's goal.
 * Order of the check (fast first):
 *  1. The learner's own Good / Bad mark for the channel (or a channel a real note was saved from) is final.
 *  2. The goal's own words (and words Gemini listed once for the goal): two hits = good at once, no waiting.
 *  3. Gemini is asked about THIS title + channel (yes / partial / no / unsure). The answer is remembered.
 * Modes: 0 = off (every reel and short counts), 1 = count only the ones not for the goal, 2 = also close them.
 */
object GoalGuard {
    enum class V { GOOD, MID, BAD, UNSURE, UNKNOWN }

    private const val K_MODE = "gg_mode"
    private const val K_UNSURE = "gg_unsure_bad"
    private const val K_STATS = "gg_stats"
    private const val K_WORDS = "gg_words"

    private val pool = Executors.newFixedThreadPool(2) { r -> Thread(r).apply { isDaemon = true } }
    private val cache = object : LinkedHashMap<String, V>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean = size > 300
    }
    private val inflight = HashMap<String, MutableList<(V) -> Unit>>()
    private val failUntil = HashMap<String, Long>()
    @Volatile private var wordsAsking = false
    @Volatile private var wordsFailUntil = 0L
    @Volatile private var wordsMemGoal = ""
    @Volatile private var wordsMem: Set<String> = emptySet()

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    /** 0 off, 1 count only what is not for the goal, 2 also close it. A learner who had the old channel rule on gets 2. */
    fun mode(ctx: Context): Int {
        val p = sp(ctx)
        if (p.contains(K_MODE)) return p.getInt(K_MODE, 0).coerceIn(0, 2)
        if (ChannelGate.enabled(ctx)) return 2
        // never touched: ON as soon as a goal is set (the learner can still turn it off). Not asking again and again.
        return try { if (Store(ctx.applicationContext).goal.isNotBlank()) 2 else 0 } catch (e: Throwable) { 0 }
    }

    fun unsureBad(ctx: Context): Boolean = sp(ctx).getBoolean(K_UNSURE, true)

    fun setUnsureBad(ctx: Context, on: Boolean) { sp(ctx).edit().putBoolean(K_UNSURE, on).apply() }

    fun setMode(ctx: Context, m: Int): String? {
        val app = ctx.applicationContext
        if (m !in 0..2) return "mode must be 0, 1 or 2"
        if (m > 0) {
            val st = Store(app)
            if (st.key.isBlank()) return "Add your Gemini key in Settings first"
            if (st.goal.isBlank()) return "Set your study goal first"
        }
        sp(app).edit().putInt(K_MODE, m).commit()
        ReelWatcher.recheck = true
        if (m > 0) Thread { try { keywords(app, Store(app).goal) } catch (e: Throwable) { } }.start()
        return null
    }

    /** True when this verdict means "not for the goal" (a "not sure" counts too when the learner chose so). */
    /** True when this verdict means "not for the goal" (a "not sure" counts too when the learner chose so). Used for stats / counting (addTime). */
    fun isBad(ctx: Context, v: V): Boolean = v == V.BAD || (v == V.UNSURE && unsureBad(ctx))

    /**
     * Enforcement only (close / lock / overlay). In a Focus session with fail-closed on, UNKNOWN also blocks
     * (no internet or AI = no video). Stats keep using [isBad], so offline study time is not counted as useless.
     */
    fun isBlocked(ctx: Context, v: V): Boolean {
        if (isBad(ctx, v)) return true
        if (v == V.UNKNOWN) {
            return try { FocusGuard.active(ctx) && FocusGuard.failClosed(ctx) } catch (e: Throwable) { false }
        }
        return false
    }

    // ---------------- words ----------------

    private fun isWordCh(c: Char): Boolean {
        if (Character.isLetterOrDigit(c)) return true
        val t = Character.getType(c)
        return t == Character.NON_SPACING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt()   // Hindi vowel signs
    }

    private fun tokens(s: String): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        for (ch in s.lowercase()) {
            if (isWordCh(ch)) sb.append(ch) else if (sb.isNotEmpty()) { out.add(sb.toString()); sb.setLength(0) }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }

    private val SKIP = setOf("learn", "learning", "want", "the", "and", "for", "with", "skill", "skills", "how", "become", "get", "good", "best",
        "mujhe", "seekhna", "sikhna", "chahta", "chahti", "chahte", "karna", "hai", "mera", "meri", "main", "aur", "ka", "ki", "ke", "ko", "se")

    private fun goalTokens(goal: String): Set<String> {
        val out = LinkedHashSet<String>()
        for (t in tokens(goal)) {
            if (t in SKIP) continue
            val wide = t.any { it.code > 127 }
            if (t.length >= 3 || (wide && t.length >= 2)) out.add(t)
        }
        return out
    }

    /** The goal's own words plus the words Gemini listed for this goal (asked once, kept). Never waits for the network. */
    private fun keywords(ctx: Context, goal: String): Set<String> {
        val app = ctx.applicationContext
        val gh = goal.trim().lowercase().hashCode().toString()
        val base = goalTokens(goal)
        if (wordsMemGoal == gh) return base + wordsMem
        var ai: Set<String> = emptySet()
        var have = false
        try {
            val o = JSONObject(sp(app).getString(K_WORDS, "{}") ?: "{}")
            if (o.optString("g") == gh) {
                val a = o.optJSONArray("w")
                val set = HashSet<String>()
                if (a != null) for (i in 0 until a.length()) { val w = a.optString(i).trim().lowercase(); if (w.length >= 2) set.add(w) }
                ai = set; have = true
            }
        } catch (e: Throwable) { }
        if (have) { wordsMemGoal = gh; wordsMem = ai; return base + ai }
        val st = Store(app)
        if (!wordsAsking && System.currentTimeMillis() > wordsFailUntil && st.key.isNotBlank() && netOk(app)) {
            wordsAsking = true
            val key = st.key
            pool.execute {
                try {
                    val r = Ai.goalWords(key, goal)
                    val a = r.data?.optJSONArray("words")
                    if (a != null && a.length() > 0) {
                        val keep = JSONArray()
                        val set = HashSet<String>()
                        for (i in 0 until a.length()) {
                            val w = a.optString(i).trim().lowercase()
                            if (w.length >= 2 && w !in SKIP && !w.contains(' ') && set.add(w)) keep.put(w)
                        }
                        sp(app).edit().putString(K_WORDS, JSONObject().put("g", gh).put("w", keep).toString()).commit()
                        wordsMem = set; wordsMemGoal = gh
                    } else wordsFailUntil = System.currentTimeMillis() + 120_000L
                } catch (e: Throwable) { wordsFailUntil = System.currentTimeMillis() + 120_000L }
                wordsAsking = false
            }
        }
        return base
    }

    private fun hits(words: Set<String>, text: List<String>): Int {
        var n = 0
        for (w in words) {
            var ok = false
            for (t in text) {
                if (t == w || (w.length >= 4 && t.length > w.length && t.startsWith(w))) { ok = true; break }
            }
            if (ok) n++
        }
        return n
    }

    private fun netOk(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val c = cm.getNetworkCapabilities(cm.activeNetwork)
        c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            !(Store(ctx).wifiOnly && c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
    } catch (e: Throwable) { false }

    // ---------------- the decision ----------------

    /**
     * A non-null answer is final and arrives now ([done] is not called).
     * null means Gemini is being asked: [done] is called ONCE, later, on another thread, with the answer
     * (UNKNOWN when Gemini could not be reached).
     * No goal set: everything is GOOD (nothing to judge against, nothing is ever closed).
     */
    fun judge(ctx: Context, platform: String, channel: String, title: String, done: (V) -> Unit): V? {
        val app = ctx.applicationContext
        val st = Store(app)
        val goal = st.goal.trim()
        if (goal.isEmpty()) return V.GOOD
        if (title.isBlank() && channel.isBlank()) return V.UNKNOWN
        ChannelGate.userVerdict(app, channel)?.let { return if (it == "good") V.GOOD else V.BAD }
        val gh = goal.lowercase().hashCode().toString()
        val ckey = gh + "|" + ChannelGate.norm(channel) + "|" + ChannelGate.norm(title).take(80)
        synchronized(cache) { cache[ckey]?.let { return it } }
        val h = hits(keywords(app, goal), tokens("$title $channel"))
        if (h >= 2) { synchronized(cache) { cache[ckey] = V.GOOD }; return V.GOOD }
        // cannot ask Gemini now: a keyword hit is enough, otherwise "not known" (it counts, but is never closed)
        if (st.key.isBlank() || !netOk(app)) return if (h >= 1) V.GOOD else V.UNKNOWN
        val now = System.currentTimeMillis()
        synchronized(inflight) {
            if ((failUntil[ckey] ?: 0L) > now) return if (h >= 1) V.GOOD else V.UNKNOWN
            val waiting = inflight[ckey]
            if (waiting != null) { waiting.add(done); return null }
            inflight[ckey] = mutableListOf(done)
        }
        val key = st.key
        pool.execute {
            val r = try { Ai.videoFit(key, goal, platform, channel, title) } catch (x: Throwable) { Ai.Result(null, "error") }
            var v = when (r.data?.optString("fit", "")?.lowercase() ?: "") {
                "yes" -> V.GOOD; "partial" -> V.MID; "no" -> V.BAD; "unsure" -> V.UNSURE; else -> V.UNKNOWN
            }
            if (v == V.UNSURE && h >= 1) v = V.GOOD        // Gemini does not know, but the title has a word of the goal
            val cbs: MutableList<(V) -> Unit>
            synchronized(inflight) {
                cbs = inflight.remove(ckey) ?: mutableListOf()
                if (v == V.UNKNOWN) failUntil[ckey] = System.currentTimeMillis() + 60_000L
            }
            if (v != V.UNKNOWN) {
                synchronized(cache) { cache[ckey] = v }
                if (v == V.GOOD || v == V.BAD) try { ChannelGate.seen(app, channel, v == V.GOOD) } catch (x: Throwable) { }
            }
            for (cb in cbs) try { cb(v) } catch (x: Throwable) { }
        }
        return null
    }

    // ---------------- time spent, today ----------------

    private val statLock = Any()
    private var bufGood = 0L; private var bufMid = 0L; private var bufBad = 0L; private var bufUnk = 0L
    private var lastFlush = 0L

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    /** Adds [ms] of watching to today's totals. A "not for the goal" piece also feeds the "useless minutes" lock rule. */
    fun addTime(ctx: Context, v: V, ms: Long) {
        if (ms <= 0L) return
        val app = ctx.applicationContext
        val bad = isBad(app, v)
        synchronized(statLock) {
            when {
                bad -> bufBad += ms
                v == V.GOOD -> bufGood += ms
                v == V.MID -> bufMid += ms
                else -> bufUnk += ms
            }
            val now = System.currentTimeMillis()
            if (now - lastFlush >= 8000L) { lastFlush = now; flushLocked(app) }
        }
        if (bad) try { StudyLock.wasteTick(app, ms) } catch (e: Throwable) { }
    }

    private fun flushLocked(app: Context) {
        try {
            val day = today()
            var o = try { JSONObject(sp(app).getString(K_STATS, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
            if (o.optString("day") != day) o = JSONObject().put("day", day)
            o.put("good", o.optLong("good", 0L) + bufGood).put("mid", o.optLong("mid", 0L) + bufMid)
                .put("bad", o.optLong("bad", 0L) + bufBad).put("unk", o.optLong("unk", 0L) + bufUnk)
            bufGood = 0L; bufMid = 0L; bufBad = 0L; bufUnk = 0L
            sp(app).edit().putString(K_STATS, o.toString()).apply()
        } catch (e: Throwable) { }
    }

    /** The Settings page reads this. */
    fun status(ctx: Context): JSONObject {
        val app = ctx.applicationContext
        val st = Store(app)
        synchronized(statLock) { flushLocked(app) }
        val o = try { JSONObject(sp(app).getString(K_STATS, "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
        val same = o.optString("day") == today()
        fun mins(k: String): Long = if (same) (o.optLong(k, 0L) + 30_000L) / 60_000L else 0L
        return JSONObject()
            .put("mode", mode(app))
            .put("unsure_bad", unsureBad(app))
            .put("has_key", st.key.isNotBlank())
            .put("has_goal", st.goal.isNotBlank())
            .put("today", JSONObject().put("good_min", mins("good")).put("mid_min", mins("mid")).put("bad_min", mins("bad")).put("unk_min", mins("unk")))
    }
}
