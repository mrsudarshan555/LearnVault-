package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar

/** Counted videos/reels/shorts + small settings, kept as JSON in private app storage. */
class Store(ctx: Context) {
    private val app: Context = ctx.applicationContext
    private fun tell() { try { LvWidget.refresh(app) } catch (e: Throwable) { } }
    private val sp = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)
    private val shots = File(ctx.filesDir, "shots")
    private fun dropShot(id: String) { try { File(shots, "$id.jpg").delete() } catch (e: Exception) { } }

    @Synchronized fun all(): JSONArray =
        try { JSONArray(sp.getString("items", "[]")) } catch (e: Exception) { JSONArray() }

    @Synchronized fun replaceAll(a: JSONArray) { save(a) }

    @Synchronized private fun save(a: JSONArray) { sp.edit().putString("items", a.toString()).apply(); onChange?.invoke() }

    private fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Returns false if the same link was already counted today (duplicate). */
    @Synchronized fun add(o: JSONObject): Boolean {
        val a = all()
        val day = startOfToday()
        if (o.optString("url").isNotBlank()) for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            if (x.optString("url") == o.optString("url") && x.optLong("t") >= day) return false
        }
        a.put(o)
        while (a.length() > MAX_ITEMS) a.remove(0)
        save(a); tell(); return true
    }

    /** The item with this link that was counted today, if any. */
    @Synchronized fun findToday(url: String): JSONObject? {
        if (url.isBlank()) return null
        val a = all(); val day = startOfToday()
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            if (x.optString("url") == url && x.optLong("t") >= day) return x
        }
        return null
    }

    @Synchronized fun get(id: String): JSONObject? {
        val a = all()
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("id") == id) return a.getJSONObject(i)
        return null
    }

    /** Merge fields into one item. */
    @Synchronized fun update(id: String, fields: JSONObject) {
        val a = all()
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            if (x.optString("id") == id) {
                val it = fields.keys()
                while (it.hasNext()) { val k = it.next(); x.put(k, fields.get(k)) }
            }
        }
        save(a)
    }

    /** User rating always wins over the AI rating. */
    @Synchronized fun setClass(id: String, cls: Int) =
        update(id, JSONObject().put("cls", cls.coerceIn(0, 2)).put("manual", 1))

    @Synchronized fun delete(id: String) {
        dropShot(id)
        val a = all(); val n = JSONArray()
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("id") != id) n.put(a.getJSONObject(i))
        save(n); tell()
    }

    @Synchronized fun clear() { sp.edit().remove("items").apply(); try { shots.listFiles()?.forEach { it.delete() } } catch (e: Exception) { }; onChange?.invoke() }

    /** Remove all saved reel pictures but keep the notes. */
    @Synchronized fun clearShots() {
        try { shots.listFiles()?.forEach { it.delete() } } catch (e: Exception) { }
        val a = all(); for (i in 0 until a.length()) { val x = a.getJSONObject(i); if (x.optString("thumb").contains("/shots/")) x.remove("thumb") }; save(a)
    }

    companion object {
        /** Your Cloudflare Worker address, e.g. https://learnvault-proxy.yourname.workers.dev  (no slash at the end). */
        const val PROXY = "https://learnvault-proxy.skboy809226.workers.dev"
        /** Called after any write to the item list; the native screens use it to refresh their StateFlow. */
        @Volatile var onChange: (() -> Unit)? = null
        const val PROXY_TAG = "LVPROXY:"
        /** The *Web application* OAuth client ID from Google Cloud (ends with .apps.googleusercontent.com). */
        const val GOOGLE_WEB_CLIENT_ID = "132274309014-m9ncjfnjkdeg611c2g4qubndq4qsn3lj.apps.googleusercontent.com"
        private const val MAX_ITEMS = 5000
    }
    /** Unguessable token carried by widget intents, so another app cannot fire them directly. */
    val actionToken: String
        get() {
            var v = sp.getString("action_token", "") ?: ""
            if (v.length < 32) {
                v = java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID().toString()
                sp.edit().putString("action_token", v).apply()
            }
            return v
        }
    /** A random id for this install (not the phone's identity). The server uses it to count daily use. */
    val installId: String
        get() {
            var v = sp.getString("iid", "") ?: ""
            if (v.length < 32) { v = java.util.UUID.randomUUID().toString(); sp.edit().putString("iid", v).apply() }
            return v
        }
    /** If the proxy is set up, a marker that sends the call through your server. */
    var key: String
        get() {
            return if (PROXY.startsWith("https://")) PROXY_TAG + installId else ""
        }
        set(v) { sp.edit().putString("gkey", v).apply() }
    /** Sign-in session for your server (empty = not signed in). */
    var session: String
        get() = Vault.open(sp.getString("sess2", "") ?: "")
        set(v) { sp.edit().remove("sess").putString("sess2", Vault.seal(v)).apply() }   // "sess" = the old unencrypted copy, removed on the next sign-in or sign-out
    var uid: String
        get() = sp.getString("suid", "") ?: ""
        set(v) { sp.edit().putString("suid", v).apply() }
    var goal: String
        get() = sp.getString("goal", "") ?: ""
        set(v) { sp.edit().putString("goal", v).apply() }
    var lang: String
        get() = sp.getString("lang", "Auto") ?: "Auto"
        set(v) { sp.edit().putString("lang", v).apply(); Ai.NAME = SaathiName.of(v) }
    init {
        Ai.NAME = SaathiName.of(sp.getString("lang", "Auto") ?: "Auto")
        Ai.MEM = sp.getString("memcard", "") ?: ""
        Ai.TOOLS_OFF = parseToolsOff(sp.getString("tools_off", "") ?: "")
        val c = app
        Ai.SESSION_OF = { Vault.open(c.getSharedPreferences("lv_native", Context.MODE_PRIVATE).getString("sess2", "") ?: "") }
    }
    /** Gentle nudge when this many reels/shorts were watched in a day (0 = off). */
    var reelLimit: Int
        get() = sp.getInt("reel_limit", 40)
        set(v) { sp.edit().putInt("reel_limit", v).apply() }
    /** "yyyy-MM-dd:level" of the last nudge, so each level is told once a day. */
    var nudgeMark: String
        get() = sp.getString("nudge_mark", "") ?: ""
        set(v) { sp.edit().putString("nudge_mark", v).apply() }
    /** Phase 1: a copy of the learner's "always with you" memory, so the floating Saathi and notes have it even before the page loads. */
    var memCard: String
        get() = sp.getString("memcard", "") ?: ""
        set(v) { sp.edit().putString("memcard", v).apply() }
    /** JSON array of tool names switched off in Settings > Abilities. Saved here so the floating Saathi obeys it too. */
    var toolsOff: String
        get() = sp.getString("tools_off", "") ?: ""
        set(v) { sp.edit().putString("tools_off", v).apply(); Ai.TOOLS_OFF = parseToolsOff(v) }
    private fun parseToolsOff(j: String): Set<String> = try {
        val a = org.json.JSONArray(j); val s = HashSet<String>()
        for (i in 0 until a.length()) { val n = a.optString(i); if (n.isNotEmpty()) s.add(n) }
        s
    } catch (e: Exception) { emptySet() }
    /** Voice used in the live talk */
    var voice: String
        get() = sp.getString("voice", "Aoede") ?: "Aoede"
        set(v) { sp.edit().putString("voice", v).apply() }
    /** Auto / Student / Developer / Editor / Research / General */
    var mode: String
        get() = sp.getString("mode", "Auto") ?: "Auto"
        set(v) { sp.edit().putString("mode", v).apply() }
    /** Daily revision reminder time: Off, 8 AM, 1 PM, 6 PM or 9 PM */
    var rtime: String
        get() = sp.getString("rtime", "Off") ?: "Off"
        set(v) { sp.edit().putString("rtime", v).apply() }
    /** When each quiz question becomes due (JSON array of ms), so the reminder knows how many are ready */
    var dues: String
        get() = sp.getString("dues", "[]") ?: "[]"
        set(v) { sp.edit().putString("dues", v).apply() }
    /** Quiz questions the ringing alarm asks (JSON array of {q,o,a}), refreshed by the page whenever the questions change */
    var alarmQs: String
        get() = sp.getString("alarm_qs", "[]") ?: "[]"
        set(v) { sp.edit().putString("alarm_qs", v).apply() }
    /** How many quiz answers must be right before an alarm can be stopped. 0 = plain Stop button. */
    var alarmQuizN: Int
        get() = sp.getInt("alarm_quiz_n", 15)
        set(v) { sp.edit().putInt("alarm_quiz_n", v).apply() }
    /** Which speech model the audio tracking uses: "hi" (Hindi / Hinglish) or "en" (Indian English) */
    var speechLang: String
        get() = sp.getString("slang", "hi") ?: "hi"
        set(v) { sp.edit().putString("slang", v).apply() }
    /** The copied link we already showed a preview for, so the same old clipboard link does not pop up again and again. */
    var lastClip: String
        get() = sp.getString("lastclip", "") ?: ""
        set(v) { sp.edit().putString("lastclip", v).apply() }
    /** What tracking counts (same choice as the "What should we track?" sheet and the floating panel). */
    var trkVideos: Boolean
        get() = sp.getBoolean("trk_v", true)
        set(v) { sp.edit().putBoolean("trk_v", v).apply() }
    /** Package names of the apps whose sound is made into notes (JSON list). Empty = all media sound. */
    var trkApps: String
        get() = sp.getString("trk_apps", "[]") ?: "[]"
        set(v) { sp.edit().putString("trk_apps", v).apply() }
    var trkReels: Boolean
        get() = sp.getBoolean("trk_r", true)
        set(v) { sp.edit().putBoolean("trk_r", v).apply() }
    /** Floating panel: edge ("right" or "left"), handle height as a fraction of the screen, and "do not ask again" for the permission screen. */
    var ovEdge: String
        get() = sp.getString("ov_edge", "right") ?: "right"
        set(v) { sp.edit().putString("ov_edge", if (v == "left") "left" else "right").apply() }
    var ovY: Float
        get() = sp.getFloat("ov_y", 0.35f)
        set(v) { sp.edit().putFloat("ov_y", v.coerceIn(0f, 1f)).apply() }
    var ovSkip: Boolean
        get() = sp.getBoolean("ov_skip", false)
        set(v) { sp.edit().putBoolean("ov_skip", v).apply() }

    /** How many notes counted today are Good / Medium / Useless. */
    fun todayCounts(): IntArray {
        val day = startOfToday(); val c = IntArray(3); val a = all()
        for (i in 0 until a.length()) {
            val x = a.optJSONObject(i) ?: continue
            if (x.optLong("t") >= day) c[x.optInt("cls", 1).coerceIn(0, 2)]++
        }
        return c
    }

    /** Tracking switch for the Reel counter (Accessibility). The widget's Stop turns it off, Start turns it on. */
    /** Home-screen widget teaching: ever added, how many times the card was closed, how many times it was removed again. */
    var widgetAdded: Boolean
        get() = sp.getBoolean("w_added", false)
        set(v) { sp.edit().putBoolean("w_added", v).apply() }
    var widgetDismissed: Int
        get() = sp.getInt("w_dismiss", 0)
        set(v) { sp.edit().putInt("w_dismiss", v).apply() }
    var widgetBack: Int
        get() = sp.getInt("w_back", 0)
        set(v) { sp.edit().putInt("w_back", v).apply() }
    var watch: Boolean
        get() = sp.getBoolean("watch", true)
        set(v) { sp.edit().putBoolean("watch", v).apply(); ReelWatcher.recheck = true }

    var wifiOnly: Boolean
        get() = sp.getBoolean("wifi", false)
        set(v) { sp.edit().putBoolean("wifi", v).apply() }

    /** v4.142: Google Search inside the Live voice talk (experimental). Off by default; if a call stops connecting, switch it off in Settings > Voice. */
    var liveSearch: Boolean
        get() = sp.getBoolean("live_search", false)
        set(v) { sp.edit().putBoolean("live_search", v).apply() }
}
