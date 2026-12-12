package app.learnvault.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * The old page's docs()/tags helpers and note writes. Items and notes are merged for search, folders,
 * tags and lists; notes remain inside LvState.notes so old data round-trips untouched.
 */
object NotesRepo {
    class Doc(
        val k: String,
        val id: String,
        val t: Long,
        val title: String,
        val folder: String,
        val tags: List<String>,
        val fav: Boolean,
        val pinned: Boolean,
        val sub: String,
        val hay: String,
        val cls: Int = 1,
        val kind: Int = 0,
        val platform: String = ""
    )

    fun normTag(t: String?): String =
        (t ?: "").replace(Regex("^#+"), "").replace(Regex("\\s+"), " ").trim().lowercase()

    fun tagsOf(o: JSONObject?): List<String> {
        if (o == null) return emptyList()
        val a = o.optJSONArray("tags") ?: return emptyList()
        val out = ArrayList<String>(8)
        for (i in 0 until a.length()) {
            val t = normTag(a.optString(i))
            if (t.isNotEmpty() && !out.contains(t) && out.size < 8) out.add(t)
        }
        return out
    }

    fun parseTags(s: String?): List<String> {
        val out = ArrayList<String>(8)
        (s ?: "").split(Regex("[,\\s]+")).forEach { raw ->
            val t = normTag(raw)
            if (t.isNotEmpty() && !out.contains(t) && out.size < 8) out.add(t)
        }
        return out
    }

    fun tagStr(tags: List<String>): String = tags.joinToString(" ") { "#$it" }

    fun tagJson(tags: List<String>): JSONArray {
        val a = JSONArray()
        tags.take(8).forEach { a.put(it) }
        return a
    }

    fun docs(items: List<JSONObject>, notes: JSONArray): List<Doc> {
        val out = ArrayList<Doc>(items.size + notes.length())
        items.forEach { x ->
            val tags = tagsOf(x)
            val platform = x.str("platform")
            val kind = x.int("kind", 0)
            val cls = x.int("cls", 1).coerceIn(0, 2)
            val title = x.str("title").ifBlank { platform }
            val folder = x.str("folder").ifBlank { x.str("topic") }
            val hay = buildString {
                append(title); append(' ')
                append(x.str("topic")); append(' ')
                append(x.str("channel")); append(' ')
                append(platform); append(' ')
                append(x.str("summary")); append(' ')
                val pts = x.optJSONArray("points")
                if (pts != null) for (i in 0 until pts.length()) { append(pts.optString(i)); append(' ') }
                val terms = x.optJSONArray("terms")
                if (terms != null) for (i in 0 until terms.length()) {
                    val z = terms.optJSONObject(i) ?: continue
                    append(z.str("w")); append(' '); append(z.str("m")); append(' ')
                }
                append(tags.joinToString(" ")); append(' ')
                append(folder); append(' ')
                append(x.str("tx").take(24000))
            }.lowercase()
            out.add(Doc("item", x.str("id"), x.long("t"), title, folder, tags, x.bool("fav"), x.bool("pinned"),
                platform + " · " + kindOf(x) + " · " + labelOf(cls), hay, cls, kind, platform))
        }
        for (i in 0 until notes.length()) {
            val n = notes.optJSONObject(i) ?: continue
            val tags = tagsOf(n)
            val title = n.str("title")
            val folder = n.str("folder")
            val hay = buildString {
                append(title); append(' '); append(n.str("body")); append(' ')
                append(tags.joinToString(" ")); append(' '); append(folder)
            }.lowercase()
            out.add(Doc("note", n.str("id"), n.long("t"), title, folder, tags, n.bool("fav"), n.bool("pinned"),
                "Note", hay))
        }
        return out.sortedByDescending { it.t }
    }

    fun kindOf(x: JSONObject): String {
        if (x.str("platform") == "Text") return "Note"
        return when (x.int("kind", 0)) {
            1 -> "Reel"
            2 -> "Short"
            else -> "Video"
        }
    }

    fun labelOf(cls: Int): String = when (cls) {
        0 -> "Good"
        2 -> "Useless"
        else -> "Medium"
    }

    fun tagCounts(docs: List<Doc>): List<Pair<String, Int>> {
        val c = HashMap<String, Int>()
        docs.forEach { d -> d.tags.forEach { t -> c[t] = (c[t] ?: 0) + 1 } }
        return c.map { it.key to it.value }
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
    }

    fun topLabels(docs: List<Doc>): List<String> {
        val c = HashMap<String, Int>()
        docs.forEach { d ->
            if (d.folder.isNotBlank()) c[d.folder] = (c[d.folder] ?: 0) + 1
            d.tags.forEach { t -> c["#$t"] = (c["#$t"] ?: 0) + 1 }
        }
        return c.entries.sortedByDescending { it.value }.take(10).map { it.key }
    }

    fun noteById(notes: JSONArray, id: String): JSONObject? {
        for (i in 0 until notes.length()) {
            val n = notes.optJSONObject(i) ?: continue
            if (n.str("id") == id) return n
        }
        return null
    }

    /** Create or update a written note; returns a new state (copy-on-write, like the old save()). */
    fun saveNote(state: LvState, idIn: String?, title: String, body: String, folder: String, tags: List<String>): LvState {
        val notes = state.notes.copyJson()
        val id = idIn ?: ("n" + System.currentTimeMillis())
        var n: JSONObject? = null
        for (i in 0 until notes.length()) {
            val z = notes.optJSONObject(i) ?: continue
            if (z.str("id") == id) { n = z; break }
        }
        if (n == null) {
            n = JSONObject()
            n.put("id", id)
            n.put("t", System.currentTimeMillis())
            notes.put(n)
        }
        n.put("title", title.trim().take(120))
        n.put("body", body)
        n.put("folder", folder.trim().take(40))
        n.put("tags", tagJson(tags))
        return state.copy(notes = notes)
    }

    fun deleteNote(state: LvState, id: String): LvState {
        val notes = state.notes.copyJson()
        val out = JSONArray()
        for (i in 0 until notes.length()) {
            val n = notes.optJSONObject(i) ?: continue
            if (n.str("id") != id) out.put(n)
        }
        val q = JSONObject(state.q.toString())
        q.remove(id)
        return state.copy(notes = out, q = q)
    }

    fun toggleNoteFlag(state: LvState, id: String, key: String): LvState {
        val notes = state.notes.copyJson()
        for (i in 0 until notes.length()) {
            val n = notes.optJSONObject(i) ?: continue
            if (n.str("id") == id) n.put(key, !n.bool(key))
        }
        return state.copy(notes = notes)
    }
}
