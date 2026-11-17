package app.learnvault

import android.content.Context
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * One reel / short = one item. The ReelWatcher says when a new reel starts, the Tracker says what was
 * spoken, and when the reel ends there is ONE note for it (never one note per pause in the sound).
 */
object ReelSessions {
    class Rec(val id: String, val start: Long, val platform: String, val kind: Int, val caption: String, val author: String) {
        @Volatile var end = 0L
        @Volatile var done = false
        @Volatile var prog = -1f      // furthest the video's progress bar got (0..1), -1 = not known
        @Volatile var kept = false    // got a note (was really watched)
        val key: String = keyOf(caption)
        val audio = StringBuilder()
    }

    private val recs = ArrayList<Rec>()
    private var open: Rec? = null
    @Volatile private var lastSeen = 0L
    private val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r).apply { isDaemon = true } }
    private const val GRACE_SEC = 5L

    /** Letters and digits only: the same title always gives the same key. */
    private fun keyOf(t: String): String { val sb = StringBuilder(); for (ch in t.lowercase()) if (ch.isLetterOrDigit()) sb.append(ch); return sb.toString().take(120) }
    private fun sameKey(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val n = minOf(a.length, b.length)
        return n >= 12 && a.take(minOf(n, 40)) == b.take(minOf(n, 40))
    }

    private fun titleOf(c: String): String = c.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(80) ?: ""

    @Synchronized fun currentId(): String? = open?.id

    /** The video's own progress bar was seen at [f] (0..1). */
    @Synchronized fun progress(f: Float) { open?.let { if (f > it.prog) it.prog = f } }

    fun touch() { lastSeen = System.currentTimeMillis() }

    @Synchronized fun start(app: Context, platform: String, kind: Int, caption: String, author: String) {
        val st = Store(app)
        if (!st.trkReels) return
        closeLocked(app)
        val now = System.currentTimeMillis()
        val k = keyOf(caption.trim().take(600))
        // the same reel (same title) within 30 minutes never makes a second item / second PDF
        if (k.isNotEmpty() && recs.any { (it.kept || !it.done) && sameKey(it.key, k) && now - (if (it.end > 0) it.end else it.start) < 1_800_000L }) return
        val r = Rec("r$now", now, platform, kind, caption.trim().take(600), author.trim().take(80))
        recs.add(r)
        recs.removeAll { it.done && now - it.end > 1_800_000L }
        while (recs.size > 30) recs.removeAt(0)
        open = r; lastSeen = now
        st.add(JSONObject().put("id", r.id).put("t", now).put("url", "").put("platform", platform).put("kind", kind)
            .put("title", titleOf(r.caption)).put("channel", r.author).put("cls", 1).put("aud", 0).put("tx", "").put("dur", 0).put("rl", 1))
        Tracker.onChange?.invoke(); Tracker.onOverlay?.invoke()
    }

    @Synchronized fun end(app: Context) { closeLocked(app) }

    private fun closeLocked(app: Context) {
        val r = open ?: return
        open = null
        r.end = System.currentTimeMillis()
        // late words from the speech engine still land on this reel for a few seconds
        timer.schedule({ try { finish(app.applicationContext, r) } catch (e: Throwable) { } }, GRACE_SEC, TimeUnit.SECONDS)
    }

    private fun finish(app: Context, r: Rec) {
        val spoken: String
        synchronized(this) { r.done = true; spoken = r.audio.toString().trim() }
        val st = Store(app)
        val dwell = ((r.end - r.start) / 1000).toInt()
        val cap = r.caption
        val words = spoken.split(Regex("\\s+")).count { it.isNotBlank() }
        // Only a reel that was really watched gets a note: at least 60% of it. The video's own progress bar tells how far it got;
        // when the app shows none, the time on screen is used (see MainActivity.enrichNow for the exact check once the length is known).
        val watched = if (r.prog >= 0f) (r.prog >= 0.6f || dwell >= 45) else dwell >= 8
        if (!watched) {                            // skipped / swiped past: not watched, no note, no PDF
            st.delete(r.id)
            Tracker.onChange?.invoke(); Tracker.onOverlay?.invoke()
            return
        }
        // Only the real spoken words make a note. The on-screen caption is never enough on its own:
        // with no words the note is written by finding and WATCHING the same video (see MainActivity.enrichNow).
        // safety net: if an item with the same title already got its note, this one is a copy and is removed
        val dup = synchronized(this) { recs.any { it !== r && it.kept && sameKey(it.key, r.key) } }
        if (dup) { st.delete(r.id); Tracker.onChange?.invoke(); Tracker.onOverlay?.invoke(); return }
        r.kept = true
        val f = JSONObject().put("tx", if (words >= 3) spoken.takeLast(24000) else "").put("cap", cap).put("dur", dwell).put("prog", r.prog.toDouble()).put("ai", 0).put("aiErr", 0)
            .put("aud", if (words >= 3) 1 else 0)
        st.update(r.id, f)
        ReelNudge.check(app)
        Tracker.onChange?.invoke(); Tracker.onOverlay?.invoke()
        Tracker.onItem?.invoke(r.id)
    }

    /**
     * Gives a spoken piece to the reel that was on screen in the middle of it.
     * Returns false when no reel was on screen then (the Tracker then keeps its old way).
     */
    fun attachAudio(app: Context, text: String, mid: Long): Boolean {
        var late: Rec? = null
        synchronized(this) {
            val now = System.currentTimeMillis()
            val o = open
            if (o != null && o.end == 0L && now - lastSeen > 180_000L) closeLocked(app)   // watcher went quiet
            for (r in recs.asReversed()) {
                val e = if (r.end == 0L) Long.MAX_VALUE else r.end + 1500
                if (mid >= r.start - 3000 && mid <= e) {
                    if (!r.done) { r.audio.append(text).append(' '); return true }
                    late = r; break
                }
            }
        }
        val r = late ?: return false
        // the note was already asked for: add the words and ask again
        val st = Store(app)
        val cur = st.get(r.id) ?: return true
        val tx = (cur.optString("tx") + " " + text).takeLast(24000)
        st.update(r.id, JSONObject().put("tx", tx).put("aud", 1).put("ai", 0).put("aiErr", 0).put("nopdf", 0))
        Tracker.onItem?.invoke(r.id)
        return true
    }
}


/** The last things the reel counter saw and decided. Shown in Settings so a wrongly counted reel can be understood and fixed. */
object RLog {
    private val lines = ArrayDeque<String>()
    private var last = ""
    private val fmt = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US)
    @Synchronized fun add(msg: String) {
        if (msg == last) return
        last = msg
        lines.addLast(fmt.format(java.util.Date()) + "  " + msg)
        while (lines.size > 80) lines.removeFirst()
    }
    @Synchronized fun text(): String = lines.toList().asReversed().joinToString("\n")
    @Synchronized fun clear() { lines.clear(); last = "" }
}
