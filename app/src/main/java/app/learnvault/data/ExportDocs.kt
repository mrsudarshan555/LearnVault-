package app.learnvault.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** buildDoc()/doExport() of index.html, producing the document model Exporter understands. */
object ExportDocs {
    class Head(
        val sum: String, val pts: String, val terms: String, val src: String, val notes: String,
        val page: String, val of: String, val r: List<String>, val vids: String, val goal: String, val nx: String
    )

    private val EN = Head("Summary", "Key points", "Words to know", "Source", "My notes", "Page", "of",
        listOf("Good", "Medium", "Useless"), "What I watched", "Goal", "Next step")
    private val HI = Head("सारांश", "मुख्य बातें", "ज़रूरी शब्द", "स्रोत", "मेरे नोट्स", "पेज", "/",
        listOf("अच्छा", "ठीक-ठाक", "बेकार"), "मैंने क्या देखा", "लक्ष्य", "अगला कदम")
    private val HG = Head("Summary", "Mukhya baatein", "Zaroori shabd", "Source", "Mere notes", "Page", "of",
        listOf("Achha", "Theek-thaak", "Bekaar"), "Maine kya dekha", "Goal", "Agla kadam")

    fun head(lang: String): Head = when (lang) {
        "Hindi", "hi" -> HI
        "Hinglish", "hg" -> HG
        else -> EN
    }

    /** The old lc(): Auto -> the app language, Hinglish -> hi-Latn. */
    fun printLang(state: LvState): String = when (state.lang) {
        "Hindi" -> "hi"
        "Hinglish" -> "hi-Latn"
        else -> "en"
    }

    private fun detail(state: LvState): Boolean =
        state.prem && state.cfgString("pdflen", "short") == "detail"

    private fun H(state: LvState): Head = head(state.lang)

    fun build(state: LvState, itemsIn: List<JSONObject>, notesIn: List<JSONObject>, title: String): JSONObject? {
        val h = H(state)
        val blocks = JSONArray()
        val det = detail(state)
        var items = itemsIn.filter { it.str("summary").isNotBlank() && it.int("nopdf", 0) != 1 }
        val notes = notesIn.filter { it.str("body").isNotBlank() }
        if (items.isEmpty() && notes.isEmpty()) return null

        fun add(t: String, s: String) {
            if (s.isBlank()) return
            blocks.put(JSONObject().put("t", t).put("s", s))
        }
        fun tagSuffix(x: JSONObject): String {
            val tags = NotesRepo.tagsOf(x)
            var s = if (tags.isNotEmpty()) " · " + NotesRepo.tagStr(tags) else ""
            if (x.bool("pinned")) s += " · Pinned"
            return s
        }
        fun body(x: JSONObject, hd: String) {
            if (x.str("summary").isNotBlank()) {
                add(hd, h.sum)
                x.str("summary").split(Regex("\n{2,}")).forEach { q -> add("p", q.trim()) }
            }
            val pts = x.optJSONArray("points")
            if (pts != null && pts.length() > 0) {
                add(hd, h.pts)
                for (i in 0 until pts.length()) add("li", pts.optString(i))
            }
            if (det) {
                val sc = x.optJSONArray("sections")
                if (sc != null && sc.length() > 0) {
                    add(hd, x.str("sh").ifBlank { h.sum })
                    for (i in 0 until sc.length()) {
                        val z = sc.optJSONObject(i) ?: continue
                        val p = z.str("p")
                        if (p.isBlank()) continue
                        if (z.str("h").isNotBlank()) add(if (hd == "h2") "h3" else "meta", z.str("h"))
                        p.split(Regex("\n{2,}")).forEach { q ->
                            val t = q.trim()
                            if (t.isNotBlank()) {
                                val box = Regex("^(Video ke alawa|Video ke bahar|वीडियो के अलावा|वीडियो के बाहर|Beyond the video|Outside the video)", RegexOption.IGNORE_CASE).containsMatchIn(t)
                                add(if (box) "box" else "p", t)
                            }
                        }
                    }
                }
                val tm = x.optJSONArray("terms")
                if (tm != null && tm.length() > 0) {
                    add(hd, h.terms)
                    for (i in 0 until tm.length()) {
                        val z = tm.optJSONObject(i) ?: continue
                        val w = z.str("w")
                        val m = z.str("m")
                        add("li", w + (if (m.isNotBlank()) " — " + m else ""))
                        if (w.isNotBlank()) {
                            val last = blocks.optJSONObject(blocks.length() - 1) ?: continue
                            last.put("term", 1).put("w", w)
                        }
                    }
                }
                val td = x.optJSONArray("todo")
                if (td != null && td.length() > 0) {
                    add(hd, x.str("th").ifBlank { h.pts })
                    for (i in 0 until td.length()) add("li", td.optString(i))
                }
            }
        }
        fun link(x: JSONObject) {
            val ch = x.str("channel").trim()
            val pl = when (x.str("platform")) {
                "YouTube" -> "YouTube channel"
                "Instagram" -> "Instagram account"
                "TikTok" -> "TikTok account"
                "Facebook" -> "Facebook account"
                "Snapchat" -> "Snapchat account"
                else -> x.str("platform")
            }
            val lead = if (ch.isNotBlank()) "$pl: $ch" else ""
            val u = x.str("url")
            if (lead.isNotBlank() || u.isNotBlank()) {
                add("meta", h.src + ": " + listOf(lead, u).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
        val dt = { t: Long -> SimpleDateFormat("d MMM yyyy, HH:mm", Locale.ENGLISH).format(Date(t)) }

        if (items.size == 1 && notes.isEmpty()) {
            val x = items[0]
            body(x, "h2")
            link(x)
            val td = x.optJSONArray("todo")
            if (td != null && td.length() > 0) {
                add("h2", h.nx)
                add("p", td.optString(0))
            }
            val sub = listOf("LearnVault", h.r[x.int("cls", 1).coerceIn(0, 2)], x.str("platform"), x.str("channel"), x.str("folder"))
                .filter { it.isNotBlank() }.joinToString(" · ") + tagSuffix(x)
            return doc(x.str("title").ifBlank { x.str("platform").ifBlank { title } }, sub, state, blocks)
        }
        if (items.isEmpty() && notes.size == 1) {
            val n = notes[0]
            add("p", n.str("body"))
            val sub = listOf("LearnVault", dt(n.long("t")), n.str("folder")).filter { it.isNotBlank() }.joinToString(" · ") + tagSuffix(n)
            return doc(n.str("title").ifBlank { title }, sub, state, blocks)
        }
        if (items.isNotEmpty()) {
            add("h2", h.vids + " (" + items.size + ")")
            items.forEach { x ->
                add("h3", x.str("title").ifBlank { x.str("platform") })
                add("meta", listOf(
                    x.str("platform"), NotesRepo.kindOf(x), h.r[x.int("cls", 1).coerceIn(0, 2)],
                    dt(x.long("t")), x.str("channel"), x.str("folder")
                ).filter { it.isNotBlank() }.joinToString(" · ") + tagSuffix(x))
                body(x, "meta")
                link(x)
            }
        }
        if (notes.isNotEmpty()) {
            add("h2", h.notes + " (" + notes.size + ")")
            notes.forEach { n ->
                add("h3", n.str("title"))
                add("meta", listOf(dt(n.long("t")), n.str("folder")).filter { it.isNotBlank() }.joinToString(" · ") + tagSuffix(n))
                add("p", n.str("body"))
            }
        }
        val nx = items.firstOrNull { (it.optJSONArray("todo")?.length() ?: 0) > 0 }
        if (nx != null) {
            add("h2", h.nx)
            add("p", nx.optJSONArray("todo")!!.optString(0))
        }
        val sub = if (state.goal.isNotBlank()) h.goal + ": " + state.goal else ""
        return doc(title, sub, state, blocks)
    }

    private fun doc(title: String, sub: String, state: LvState, blocks: JSONArray): JSONObject =
        JSONObject()
            .put("title", title)
            .put("sub", sub)
            .put("blocks", blocks)
            .put("foot", "LearnVault")
            .put("pageWord", H(state).page)
            .put("ofWord", H(state).of)
            .put("lang", printLang(state))
            .put("bg", state.cfgBool("pdfbg", false))
            .put("acc", state.cfgString("pdfstyle", "orange") != "classic")
            .put("note", state.cfgBool("pdfnote", true))
            .put("font", state.cfgString("pdffont", "notes"))

    /** Build a doc for one item or note, used by the item/note screens. */
    fun buildOne(state: LvState, item: JSONObject): JSONObject? = build(state, listOf(item), emptyList(), item.str("title"))
    fun buildNote(state: LvState, note: JSONObject): JSONObject? = build(state, emptyList(), listOf(note), note.str("title"))

    /** "Export this day" / "Export everything"; returns the title too. */
    fun dayRange(daysAgo: Int): Pair<Long, Long> {
        val c = java.util.Calendar.getInstance()
        c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0)
        c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0)
        val today = c.timeInMillis
        val a = today - (6 - daysAgo) * 86400000L
        return a to (a + 86400000L)
    }

    fun dayTitle(a: Long): String =
        "LearnVault · " + SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(a))

    fun nowTitle(): String =
        "LearnVault · " + SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date())
}
