package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Named app groups, like Curbox: a group is either "block" (these apps stay closed) or "allow" (only these apps open).
 * The group chosen in Focus (cfg "group") is applied when a session starts.
 */
object AppGroups {
    private const val K = "fgroups"
    private const val MAX_GROUPS = 20
    private const val MAX_APPS = 60
    private val LOCK = Any()
    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun read(ctx: Context): JSONArray =
        try { JSONArray(sp(ctx).getString(K, "[]") ?: "[]") } catch (e: Throwable) { JSONArray() }

    /** [{id,name,mode,pkgs:[...]}] */
    fun list(ctx: Context): List<JSONObject> {
        val a = read(ctx)
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    fun get(ctx: Context, id: String): JSONObject? = list(ctx).firstOrNull { it.optString("id") == id }

    /** id empty = new group. Returns null when saved, else the text to show. */
    fun save(ctx: Context, id: String, name: String, mode: String, pkgs: List<String>, sites: List<String> = emptyList(), dnd: Boolean = false, locked: Boolean = false): String? {
        val nm = name.trim()
        if (nm.isEmpty()) return "Give the group a name"
        if (mode != "block" && mode != "allow") return "Choose Block or Allow"
        val clean = LinkedHashSet<String>()
        for (p in pkgs) if (p.isNotBlank() && p != ctx.packageName) clean.add(p.trim())
        val cleanSites = LinkedHashSet<String>()
        for (x in sites) { val d = StudyAllow.domain(x); if (d.isNotEmpty()) cleanSites.add(d) }
        if (cleanSites.size > 40) return "Choose at most 40 websites"
        if (clean.isEmpty() && cleanSites.isEmpty()) return "Choose at least one app or website"
        if (clean.size > MAX_APPS) return "Choose at most $MAX_APPS apps"
        if (FocusGuard.running(ctx.applicationContext)) return "A focus session is running. Groups cannot be changed until it ends."
        synchronized(LOCK) {
            val all = list(ctx).toMutableList()
            if (all.any { it.optString("name").equals(nm, true) && it.optString("id") != id }) return "A group with this name already exists"
            val obj = JSONObject().put("id", if (id.isEmpty()) "g" + System.currentTimeMillis() else id)
                .put("name", nm).put("mode", mode).put("pkgs", JSONArray(clean.toList())).put("sites", JSONArray(cleanSites.toList())).put("dnd", dnd).put("locked", locked)
            val i = all.indexOfFirst { it.optString("id") == id }
            if (i >= 0) all[i] = obj else { if (all.size >= MAX_GROUPS) return "At most $MAX_GROUPS groups"; all.add(obj) }
            val out = JSONArray(); for (g in all) out.put(g)
            sp(ctx).edit().putString(K, out.toString()).commit()
        }
        return null
    }

    fun delete(ctx: Context, id: String): String? {
        if (FocusGuard.running(ctx.applicationContext)) return "A focus session is running. Groups cannot be changed until it ends."
        synchronized(LOCK) {
            val out = JSONArray(); for (g in list(ctx)) if (g.optString("id") != id) out.put(g)
            sp(ctx).edit().putString(K, out.toString()).commit()
        }
        return null
    }

    /**
     * Puts the chosen group into a focus config. "allow" group: Study mode with exactly these apps.
     * "block" group: extra blocked apps for this session ("gbl"), on top of the apps under Blocked apps.
     */
    fun apply(ctx: Context, c: JSONObject): JSONObject {
        val g = get(ctx, c.optString("group", "")) ?: return c
        val pk = g.optJSONArray("pkgs") ?: JSONArray()
        val st = g.optJSONArray("sites") ?: JSONArray()
        if (g.optString("mode") == "allow") {
            if (pk.length() > 0) c.put("study", true).put("allow", pk)
            c.put("gsa", st)
        } else { c.put("gbl", pk); c.put("gsb", st) }
        if (g.optBoolean("dnd", false)) c.put("notif", true)
        if (g.optBoolean("locked", false) && c.optString("mode") != "stopwatch") c.put("strict", true)
        return c
    }
}
