package app.learnvault.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * AppState = the object S of the old page, i.e. exactly what its save() wrote to localStorage key "lv":
 * {ob, goal, notes, auth, prof, prem, plan, cfg, acc, q, qlog}.
 *
 * notes, prof, cfg and q stay JSON objects on purpose: the old page added fields over many versions (about 100 cfg keys,
 * note tags/folders/pins, quiz fields w, d, s ...). Keeping them as JSON means a note or setting written by the old app is
 * written back untouched, and screens read typed values through the small accessors below.
 *
 * The class is immutable; Repo replaces it on every change (copy-on-write), so StateFlow collectors always see a consistent value.
 */
class LvState(
    val ob: Boolean = false,
    val goal: String = "",
    val notes: JSONArray = JSONArray(),
    val auth: Boolean = false,
    val prof: JSONObject = defaultProf(),
    val prem: Boolean = false,
    val plan: String = "year",
    val cfg: JSONObject = defaultCfg(),
    val acc: Long = 0L,
    val q: JSONObject = JSONObject(),
    val qlog: List<Srs.QLogEntry> = emptyList()
) {
    fun copy(
        ob: Boolean = this.ob, goal: String = this.goal, notes: JSONArray = this.notes, auth: Boolean = this.auth,
        prof: JSONObject = this.prof, prem: Boolean = this.prem, plan: String = this.plan, cfg: JSONObject = this.cfg,
        acc: Long = this.acc, q: JSONObject = this.q, qlog: List<Srs.QLogEntry> = this.qlog
    ): LvState = LvState(ob, goal, notes, auth, prof, prem, plan, cfg, acc, q, qlog)

    // ---- typed reads (the screens use these, never raw keys) ----
    fun cfgString(key: String, def: String): String = if (cfg.has(key) && !cfg.isNull(key)) cfg.optString(key, def) else def
    fun cfgBool(key: String, def: Boolean): Boolean = if (cfg.has(key) && !cfg.isNull(key)) cfg.optBoolean(key, def) else def
    fun cfgInt(key: String, def: Int): Int = if (cfg.has(key) && !cfg.isNull(key)) cfg.optInt(key, def) else def
    fun profString(key: String): String = prof.optString(key, "")
    val lang: String get() = cfgString("lang", "Auto")
    val theme: String get() = cfgString("theme", "system")

    /** The learner's own name for greetings; the old page treats "Learner" and "Guest" as no name. */
    val displayName: String
        get() { val n = profString("name"); return if (n == "Learner" || n == "Guest") "" else n }

    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("ob", ob)
        o.put("goal", goal)
        o.put("notes", notes)
        o.put("auth", auth)
        o.put("prof", prof)
        o.put("prem", prem)
        o.put("plan", plan)
        o.put("cfg", cfg)
        o.put("acc", acc)
        o.put("q", q)
        val ql = JSONArray()
        for (e in qlog) { val a = JSONArray(); a.put(e.t.toLong()); a.put(e.ok); ql.put(a) }
        o.put("qlog", ql)
        return o
    }

    companion object {
        fun defaultProf(): JSONObject {
            val p = JSONObject()
            p.put("name", ""); p.put("user", ""); p.put("bio", ""); p.put("city", ""); p.put("email", ""); p.put("via", ""); p.put("photo", "")
            p.put("comm", JSONArray()); p.put("show", true)
            return p
        }

        fun defaultCfg(): JSONObject {
            val c = JSONObject()
            c.put("notif", true); c.put("pdf", true); c.put("pdfT", "10 PM"); c.put("lang", "Auto"); c.put("wifi", false); c.put("theme", "system")
            return c
        }

        /** Same rules as the JS loader: a bad or missing part falls back to its default, never throws. */
        fun fromJson(d: JSONObject?): LvState {
            if (d == null) return LvState()
            val prof = defaultProf()
            d.optJSONObject("prof")?.let { merge(prof, it) }
            val cfg = defaultCfg()
            d.optJSONObject("cfg")?.let { merge(cfg, it) }
            val notes = d.optJSONArray("notes") ?: JSONArray()
            val q = d.optJSONObject("q") ?: JSONObject()
            val log = ArrayList<Srs.QLogEntry>()
            val qa = d.optJSONArray("qlog")
            if (qa != null) {
                for (i in 0 until qa.length()) {
                    val e = qa.optJSONArray(i) ?: continue
                    log.add(Srs.QLogEntry(e.optDouble(0, 0.0), e.optInt(1, 0)))
                }
            }
            val plan = d.optString("plan", "")
            return LvState(
                ob = d.optBoolean("ob", false),
                goal = if (d.isNull("goal")) "" else d.optString("goal", ""),
                notes = notes,
                auth = d.optBoolean("auth", false),
                prof = prof,
                prem = d.optBoolean("prem", false),
                plan = if (plan.isEmpty()) "year" else plan,
                cfg = cfg,
                acc = d.optLong("acc", 0L),
                q = q,
                qlog = log
            )
        }

        private fun merge(into: JSONObject, from: JSONObject) {
            val it = from.keys()
            while (it.hasNext()) { val k = it.next(); into.put(k, from.get(k)) }
        }
    }
}
