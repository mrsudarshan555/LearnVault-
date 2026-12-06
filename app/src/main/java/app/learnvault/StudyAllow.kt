package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Focus Mode की allowlists: कौन से YouTube channels और कौन सी websites खुली रहेंगी।
 * ChannelGate "अच्छा/बुरा" बताता है; यह उससे अलग है — यह कड़ी सूची है:
 * सूची में नहीं = बंद (default deny), AI से कुछ पूछा ही नहीं जाता, offline भी चलता है।
 * सब कुछ "lv_native" में एक ही key में रहता है, ताकि बाक़ी ऐप का storage न छुए।
 */
object StudyAllow {
    private const val K = "study_allow"
    private const val MAX_CH = 80
    private const val MAX_SITE = 120
    private val LOCK = Any()

    @Volatile private var cached: JSONObject? = null
    @Volatile private var cachedAt = 0L
    // Accessibility हर event पर JSON parse नहीं कर सकती: गरम सेट अलग रखे हैं
    @Volatile private var hotCh: Set<String> = emptySet()
    @Volatile private var hotSite: Set<String> = emptySet()
    @Volatile private var hotBc: Set<String> = emptySet()
    /** हर बदलाव पर बढ़ता है: ReelWatcher इससे पुरानी "ठीक है" याद भुला देता है. */
    @Volatile var ver = 0
    @Volatile private var hotAt = 0L

    private fun sp(ctx: Context) =
        ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun fresh(ctx: Context): JSONObject = try {
        val o = JSONObject(sp(ctx).getString(K, "{}") ?: "{}")
        if (o.optJSONObject("ch") == null) o.put("ch", JSONObject())
        if (o.optJSONArray("site") == null) o.put("site", JSONArray())
        o
    } catch (e: Throwable) {
        JSONObject().put("ch", JSONObject()).put("site", JSONArray())
    }

    private fun read(ctx: Context): JSONObject {
        val n = System.currentTimeMillis()
        val c = cached
        if (c != null && n - cachedAt < 1000L) return c
        val o = fresh(ctx)
        cached = o; cachedAt = n
        return o
    }

    private fun write(ctx: Context, o: JSONObject) {
        synchronized(LOCK) {
            try { sp(ctx).edit().putString(K, o.toString()).commit() } catch (e: Throwable) { }
        }
        cached = null; hotAt = 0L; ver++
        ReelWatcher.recheck = true
    }

    private fun hot(ctx: Context) {
        val n = System.currentTimeMillis()
        if (n - hotAt < 1500L) return
        val o = read(ctx)
        val cs = HashSet<String>()
        val ch = o.optJSONObject("ch") ?: JSONObject()
        val ks = ch.keys()
        while (ks.hasNext()) cs.add(ks.next())
        val ss = HashSet<String>()
        val sa = o.optJSONArray("site") ?: JSONArray()
        for (i in 0 until sa.length()) {
            val d = sa.optString(i, ""); if (d.isNotEmpty()) ss.add(d)
        }
        val bs = HashSet<String>()
        val bc = o.optJSONObject("bch") ?: JSONObject()
        val bk = bc.keys()
        while (bk.hasNext()) bs.add(bk.next())
        hotCh = cs; hotSite = ss; hotBc = bs; hotAt = n
    }

    // ---------------- YouTube channels ----------------

    /** "youtube.com/@PhysicsWallah", "@PhysicsWallah" या सिर्फ़ नाम — तीनों से नाम निकालता है. */
    fun channelName(raw: String): String {
        var s = raw.trim()
        if (s.isEmpty()) return ""
        val low = s.lowercase()
        if (low.contains("youtube.com") || low.contains("youtu.be")) {
            s = s.substringAfter("youtube.com").substringAfter("youtu.be")
            s = s.substringBefore('?').substringBefore('#')
            val seg = s.split('/').filter { it.isNotBlank() }
            s = when {
                seg.isEmpty() -> ""
                seg[0] == "channel" || seg[0] == "c" || seg[0] == "user" -> seg.getOrNull(1) ?: ""
                else -> seg[0]
            }
        }
        return s.removePrefix("@").replace('_', ' ').replace('-', ' ').trim().take(60)
    }

    /** null = जुड़ गया, वरना दिखाने लायक़ वजह. */
    fun addChannel(ctx: Context, raw: String): String? {
        val app = ctx.applicationContext
        val name = channelName(raw)
        if (name.isEmpty()) return "Channel name is empty"
        val k = ChannelGate.norm(name)
        if (k.isEmpty()) return "Could not read that channel name"
        synchronized(LOCK) {
            val o = fresh(app)
            val ch = o.optJSONObject("ch") ?: JSONObject().also { o.put("ch", it) }
            if (ch.length() >= MAX_CH && !ch.has(k)) return "List is full (max $MAX_CH channels)"
            ch.put(k, JSONObject().put("n", name).put("t", System.currentTimeMillis()))
            write(app, o)
        }
        RLog.add("study allow: +channel $name")
        return null
    }

    fun removeChannel(ctx: Context, key: String): String? {
        val app = ctx.applicationContext
        val k = if (key.isEmpty()) "" else ChannelGate.norm(key).ifEmpty { key }
        synchronized(LOCK) {
            val o = fresh(app)
            val ch = o.optJSONObject("ch") ?: return "no channel"
            if (!ch.has(k)) return "no channel"
            ch.remove(k)
            write(app, o)
        }
        return null
    }

    fun channels(ctx: Context): JSONArray {
        val o = read(ctx.applicationContext)
        val ch = o.optJSONObject("ch") ?: JSONObject()
        val list = ArrayList<JSONObject>()
        val ks = ch.keys()
        while (ks.hasNext()) {
            val k = ks.next(); val z = ch.optJSONObject(k) ?: continue
            list.add(JSONObject().put("k", k).put("n", z.optString("n")).put("t", z.optLong("t", 0L)))
        }
        list.sortBy { it.optString("n").lowercase() }
        val a = JSONArray(); for (z in list) a.put(z)
        return a
    }

    fun hasChannels(ctx: Context): Boolean { hot(ctx.applicationContext); return hotCh.isNotEmpty() }

    /**
     * YouTube से पढ़ा हुआ नाम सूची में है या नहीं.
     * सीधा बराबर मिलाना काम नहीं करता: YouTube "Physics Wallah ✓", "Physics Wallah • 2M views"
     * जैसा भी देता है, इसलिए साफ़ करके दोनों तरफ़ से prefix भी देखा जाता है.
     */
    fun channelAllowed(ctx: Context, channel: String): Boolean {
        hot(ctx.applicationContext)
        if (hotCh.isEmpty()) return true          // सूची ख़ाली = यह नियम लागू ही नहीं
        val k = ChannelGate.norm(clean(channel))
        if (k.isEmpty()) return false
        if (k in hotCh) return true
        for (s in hotCh) {
            if (s.length >= 4 && (k.startsWith(s) || s.startsWith(k))) return true
        }
        return false
    }

    private fun clean(s: String): String {
        var t = s
        for (c in charArrayOf('✓', '✔', '☑', '•')) t = t.replace(c.toString(), " ")
        t = t.substringBefore(" - ")
        return t.trim()
    }

    // ---------------- blocked (distracting) channels ----------------

    fun addBlocked(ctx: Context, raw: String): String? {
        val app = ctx.applicationContext
        val name = channelName(raw)
        if (name.isEmpty()) return "Channel name is empty"
        val k = ChannelGate.norm(name)
        if (k.isEmpty()) return "Could not read that channel name"
        synchronized(LOCK) {
            val o = fresh(app)
            val b = o.optJSONObject("bch") ?: JSONObject().also { o.put("bch", it) }
            if (b.length() >= MAX_CH && !b.has(k)) return "List is full (max $MAX_CH channels)"
            b.put(k, JSONObject().put("n", name).put("t", System.currentTimeMillis()))
            write(app, o)
        }
        return null
    }

    fun removeBlocked(ctx: Context, key: String): String? {
        val app = ctx.applicationContext
        synchronized(LOCK) {
            val o = fresh(app)
            val b = o.optJSONObject("bch") ?: return "no channel"
            if (!b.has(key)) return "no channel"
            b.remove(key)
            write(app, o)
        }
        return null
    }

    fun blockedChannels(ctx: Context): JSONArray {
        val b = read(ctx.applicationContext).optJSONObject("bch") ?: JSONObject()
        val list = ArrayList<JSONObject>()
        val ks = b.keys()
        while (ks.hasNext()) {
            val k = ks.next(); val z = b.optJSONObject(k) ?: continue
            list.add(JSONObject().put("k", k).put("n", z.optString("n")))
        }
        list.sortBy { it.optString("n").lowercase() }
        val a = JSONArray(); for (z in list) a.put(z)
        return a
    }

    fun hasBlockedChannels(ctx: Context): Boolean { hot(ctx.applicationContext); return hotBc.isNotEmpty() }

    /** YouTube से पढ़ा हुआ नाम "बंद" सूची में है? (allowlist जैसा ही prefix मिलान) */
    fun channelBlocked(ctx: Context, channel: String): Boolean {
        hot(ctx.applicationContext)
        if (hotBc.isEmpty()) return false
        val k = ChannelGate.norm(clean(channel))
        if (k.isEmpty()) return false
        if (k in hotBc) return true
        for (s in hotBc) if (s.length >= 4 && (k.startsWith(s) || s.startsWith(k))) return true
        return false
    }

    // ---------------- websites ----------------

    /** "https://www.khanacademy.org/math" -> "khanacademy.org" */
    fun domain(raw: String): String {
        var s = raw.trim().lowercase()
        if (s.isEmpty()) return ""
        s = s.substringAfter("://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        s = s.substringAfterLast('@')          // user:pass@host
        s = s.substringBefore(':')             // port
        s = s.removePrefix("www.")
        if (s.isEmpty() || !s.contains('.')) return ""
        if (s.any { it != '.' && it != '-' && !it.isLetterOrDigit() }) return ""
        return s.take(80)
    }

    fun addSite(ctx: Context, raw: String): String? {
        val app = ctx.applicationContext
        val d = domain(raw)
        if (d.isEmpty()) return "That does not look like a website"
        synchronized(LOCK) {
            val o = fresh(app)
            val a = o.optJSONArray("site") ?: JSONArray().also { o.put("site", it) }
            for (i in 0 until a.length()) if (a.optString(i) == d) return null
            if (a.length() >= MAX_SITE) return "List is full (max $MAX_SITE sites)"
            a.put(d)
            write(app, o)
        }
        RLog.add("study allow: +site $d")
        return null
    }

    fun removeSite(ctx: Context, raw: String): String? {
        val app = ctx.applicationContext
        val d = domain(raw)
        synchronized(LOCK) {
            val o = fresh(app)
            val a = o.optJSONArray("site") ?: return "no site"
            val keep = JSONArray()
            var hit = false
            for (i in 0 until a.length()) {
                val v = a.optString(i)
                if (v == d) hit = true else keep.put(v)
            }
            if (!hit) return "no site"
            o.put("site", keep)
            write(app, o)
        }
        return null
    }

    fun sites(ctx: Context): JSONArray {
        val a = read(ctx.applicationContext).optJSONArray("site") ?: JSONArray()
        val out = JSONArray()
        for (i in 0 until a.length()) out.put(a.optString(i))
        return out
    }

    fun hasSites(ctx: Context): Boolean { hot(ctx.applicationContext); return hotSite.isNotEmpty() }

    /** host और उसके सब domains (docs.google.com, google.com दोनों चलेंगे अगर google.com सूची में है). */
    fun siteAllowed(ctx: Context, host: String): Boolean {
        hot(ctx.applicationContext)
        if (hotSite.isEmpty()) return true
        val h = domain(host)
        if (h.isEmpty()) return false
        if (h in hotSite) return true
        for (d in hotSite) if (h.endsWith(".$d")) return true
        return false
    }

    /** पेज और AI दोनों यही पढ़ते हैं. */
    fun status(ctx: Context): JSONObject = JSONObject()
        .put("channels", channels(ctx))
        .put("sites", sites(ctx))
        .put("blocked", blockedChannels(ctx))

    /** सूचियाँ साफ़ करने के लिए (Settings में "Clear"). */
    fun clear(ctx: Context, what: String) {
        val app = ctx.applicationContext
        synchronized(LOCK) {
            val o = fresh(app)
            if (what == "channels" || what == "all") o.put("ch", JSONObject())
            if (what == "sites" || what == "all") o.put("site", JSONArray())
            if (what == "blocked" || what == "all") o.put("bch", JSONObject())
            write(app, o)
        }
    }
}
