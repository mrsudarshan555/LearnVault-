package app.learnvault.data

import org.json.JSONArray
import org.json.JSONObject

/** Quiz sets, due list and review logging (the old allQ/dueList/recall/rrecord). */
object QuizRepo {
    class Ref(val id: String, val index: Int, val title: String, val kind: String, val card: Srs.Card)

    class Source(val k: String, val title: String, val text: String, val ok: Boolean)

    fun refs(state: LvState, validIds: Set<String>): List<Ref> {
        val out = ArrayList<Ref>()
        val keys = state.q.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            if (!validIds.contains(id)) continue
            val set = state.q.optJSONObject(id) ?: continue
            val title = set.str("t")
            val kind = set.str("k", "item")
            val qs = set.optJSONArray("qs") ?: continue
            for (i in 0 until qs.length()) {
                val q = qs.optJSONObject(i) ?: continue
                val card = Srs.Card(
                    s = q.dblOrNull("s"), d = q.dblOrNull("d"), due = q.dblOrNull("due"),
                    last = q.dblOrNull("last"), n = q.int("n", 0), st = q.int("st", 0)
                )
                out.add(Ref(id, i, title, kind, card))
            }
        }
        return out
    }

    fun dueList(refs: List<Ref>, now: Double, weak: Map<String, Int> = emptyMap()): List<Ref> =
        Srs.dueList(refs.map { Srs.Ref(it.id, it.index, it.title, it.card) }, now, weak)
            .map { r ->
                val orig = refs.first { it.id == r.id && it.index == r.index }
                orig
            }

    fun dueCount(state: LvState, validIds: Set<String>, now: Double): Int =
        refs(state, validIds).count { (it.card.due ?: 0.0) <= now }

    fun recall(state: LvState, now: Double): Int? = Srs.recall(state.qlog, now)

    fun mastered(refs: List<Ref>): Int = refs.count { it.card.st >= 3 }

    fun nextDue(refs: List<Ref>, now: Double): Double =
        Srs.nextDue(refs.map { Srs.Ref(it.id, it.index, it.title, it.card) }, now)

    fun source(items: List<JSONObject>, notes: JSONArray, id: String): Source? {
        items.firstOrNull { it.str("id") == id }?.let { x ->
            val points = x.optJSONArray("points")
            val terms = x.optJSONArray("terms")
            val text = buildString {
                append(x.str("title")); append("\n\n")
                append(x.str("summary")); append("\n\n")
                if (points != null) for (i in 0 until points.length()) { append(points.optString(i)); append('\n') }
                append('\n')
                if (terms != null) for (i in 0 until terms.length()) {
                    val z = terms.optJSONObject(i) ?: continue
                    append(z.str("w")); append(": "); append(z.str("m")); append('\n')
                }
            }.trim()
            return Source("item", x.str("title").ifBlank { x.str("platform") }, text, x.str("summary").isNotBlank())
        }
        for (i in 0 until notes.length()) {
            val n = notes.optJSONObject(i) ?: continue
            if (n.str("id") != id) continue
            val body = n.str("body")
            return Source("note", n.str("title"), n.str("title") + "\n\n" + body, body.trim().length >= 80)
        }
        return null
    }

    /** Merge a Gemini response into S.q[id]; returns the new state and how many new questions were added. */
    fun mergeQuiz(state: LvState, id: String, title: String, kind: String, data: JSONObject): Pair<LvState, Int> {
        val q = JSONObject(state.q.toString())
        val cur = q.optJSONObject(id) ?: JSONObject().apply {
            put("t", title)
            put("k", kind)
            put("qs", JSONArray())
        }
        if (!cur.has("t") || cur.str("t").isBlank()) cur.put("t", title)
        if (!cur.has("k") || cur.str("k").isBlank()) cur.put("k", kind)
        val qs = cur.optJSONArray("qs") ?: JSONArray().also { cur.put("qs", it) }
        val have = HashSet<String>()
        for (i in 0 until qs.length()) qs.optJSONObject(i)?.let { have.add(it.str("q")) }
        var add = 0
        val incoming = data.optJSONArray("qs") ?: JSONArray()
        for (i in 0 until incoming.length()) {
            val x = incoming.optJSONObject(i) ?: continue
            val text = x.optString("q", "").trim()
            val o = x.optJSONArray("o")
            val a = x.optInt("a", -1)
            if (text.isEmpty() || o == null || o.length() != 4 || a < 0 || a > 3 || have.contains(text)) continue
            val opts = JSONArray()
            for (k in 0 until 4) opts.put(o.opt(k)?.toString() ?: "")
            qs.put(JSONObject().apply {
                put("q", text)
                put("o", opts)
                put("a", a)
                put("e", x.optString("e", ""))
                put("st", 0)
                put("n", 0)
                put("due", 0)
            })
            have.add(text)
            add++
        }
        if (add > 0) q.put(id, cur)
        return state.copy(q = q) to add
    }

    /** rrecord(ok): update the memory fields and qlog for one answered question. */
    fun record(state: LvState, ref: Ref, ok: Boolean, now: Double): LvState {
        val q = JSONObject(state.q.toString())
        val set = q.optJSONObject(ref.id) ?: return state
        val qs = set.optJSONArray("qs") ?: return state
        val obj = qs.optJSONObject(ref.index) ?: return state
        val card = Srs.Card(
            s = obj.dblOrNull("s"), d = obj.dblOrNull("d"), due = obj.dblOrNull("due"),
            last = obj.dblOrNull("last"), n = obj.int("n", 0), st = obj.int("st", 0)
        )
        Srs.record(card, ok, now)
        obj.put("s", card.s ?: 0.0)
        obj.put("d", card.d ?: 0.0)
        obj.put("due", card.due ?: 0.0)
        obj.put("last", card.last ?: now)
        obj.put("n", card.n)
        obj.put("st", card.st)
        val log = ArrayList<Srs.QLogEntry>(state.qlog.size + 1)
        log.addAll(state.qlog)
        log.add(Srs.QLogEntry(now, if (ok) 1 else 0))
        val trimmed = if (log.size > 400) log.subList(log.size - 400, log.size).toList() else log
        return state.copy(q = q, qlog = trimmed)
    }

    fun questionsFor(state: LvState, id: String): Int =
        state.q.optJSONObject(id)?.optJSONArray("qs")?.length() ?: 0
}
