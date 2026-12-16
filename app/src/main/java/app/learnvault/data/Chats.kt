package app.learnvault.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Saved chats of the native assistant. The old page kept them in localStorage "lvchats"; the first
 * read copies those chats over, so a learner upgrading does not lose them. Shape stays compatible:
 * {id,title,u,msgs:[{r:"u"|"m",t:"..."}],pin,arc,proj}.
 */
object Chats {
    private const val PREFS = "lv_native"
    private const val KEY = "chats2"
    private const val MAX = 300

    data class Msg(val role: String, val text: String, val reaction: Int = 0)

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun readRaw(c: Context): JSONArray {
        val s = sp(c).getString(KEY, null)
        if (s != null) return try { JSONArray(s) } catch (e: Exception) { JSONArray() }
        val legacy = LegacyMigration.readLegacy(c)?.optString("lvchats").orEmpty()
        if (legacy.isNotBlank()) {
            val a = try { JSONArray(legacy) } catch (e: Exception) { JSONArray() }
            write(c, a)
            return a
        }
        return JSONArray()
    }

    private fun write(c: Context, a: JSONArray) {
        while (a.length() > MAX) a.remove(0)
        sp(c).edit().putString(KEY, a.toString()).apply()
    }

    /** For backups: the saved chats exactly as stored. */
    fun rawJson(c: Context): JSONArray = readRaw(c)

    /** For restore: adds the chats whose id is not here yet. Returns how many were added. */
    fun mergeRaw(c: Context, extra: JSONArray?): Int {
        if (extra == null) return 0
        val a = readRaw(c)
        val have = HashSet<String>()
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { have.add(it.optString("id")) }
        var n = 0
        for (i in 0 until extra.length()) {
            val o = extra.optJSONObject(i) ?: continue
            if (o.optString("id").isNotEmpty() && o.optString("id") !in have) { a.put(o); n++ }
        }
        if (n > 0) write(c, a)
        return n
    }

    fun all(c: Context): List<JSONObject> {
        val a = readRaw(c); val out = ArrayList<JSONObject>(a.length())
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
        return out.sortedByDescending { it.optLong("u", 0L) }
    }

    fun get(c: Context, id: String): JSONObject? {
        val a = readRaw(c)
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") == id) return o }
        return null
    }

    fun msgs(c: Context, id: String): List<Msg> {
        val o = get(c, id) ?: return emptyList()
        val m = o.optJSONArray("msgs") ?: return emptyList()
        val out = ArrayList<Msg>(m.length())
        for (i in 0 until m.length()) {
            val x = m.optJSONObject(i) ?: continue
            val r = x.optString("r", "m")
            val t = x.optString("t").ifBlank { x.optString("text") }
            if (t.isNotBlank()) out.add(Msg(if (r == "u") "u" else "m", t, x.optInt("reaction").coerceIn(-1, 1)))
        }
        return out
    }

    fun create(c: Context, first: String = ""): String {
        val a = readRaw(c)
        val id = UUID.randomUUID().toString()
        val o = JSONObject().put("id", id).put("title", titleOf(first)).put("u", System.currentTimeMillis())
            .put("msgs", JSONArray())
        if (first.isNotBlank()) o.getJSONArray("msgs").put(JSONObject().put("r", "u").put("t", first))
        a.put(o); write(c, a)
        return id
    }

    private fun titleOf(s: String): String =
        s.replace(Regex("\\s+"), " ").trim().take(48).ifBlank { "New chat" }

    fun add(c: Context, id: String, role: String, text: String) {
        val a = readRaw(c)
        var chat: JSONObject? = null
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") == id) { chat = o; break } }
        if (chat == null) {
            chat = JSONObject().put("id", id).put("title", "New chat").put("u", System.currentTimeMillis()).put("msgs", JSONArray())
            a.put(chat)
        }
        val ch = chat!!
        val m = ch.optJSONArray("msgs") ?: JSONArray().also { ch.put("msgs", it) }
        m.put(JSONObject().put("r", if (role == "u") "u" else "m").put("t", text))
        ch.put("u", System.currentTimeMillis())
        if (role == "u" && ch.optString("title") in setOf("", "New chat")) ch.put("title", titleOf(text))
        write(c, a)
    }

    /** v4.142: drops the last message of a chat (used when an unfinished answer is asked again). */
    fun removeLast(c: Context, id: String) {
        val a = readRaw(c)
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            if (o.optString("id") != id) continue
            val m = o.optJSONArray("msgs") ?: return
            if (m.length() == 0) return
            val keep = JSONArray()
            for (k in 0 until m.length() - 1) keep.put(m.opt(k))
            o.put("msgs", keep)
            write(c, a)
            return
        }
    }

    fun updateTitle(c: Context, id: String, title: String) {
        val a = readRaw(c)
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") == id) o.put("title", title.take(80)) }
        write(c, a)
    }

    fun setFlag(c: Context, id: String, key: String, on: Boolean) {
        val a = readRaw(c)
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") == id) o.put(key, on) }
        write(c, a)
    }

    fun setReaction(c: Context, id: String, index: Int, reaction: Int) {
        val chats = readRaw(c)
        for (i in 0 until chats.length()) {
            val chat = chats.optJSONObject(i) ?: continue
            if (chat.optString("id") != id) continue
            val messages = chat.optJSONArray("msgs") ?: return
            val message = messages.optJSONObject(index) ?: return
            if (message.optString("r", "m") != "u") message.put("reaction", reaction.coerceIn(-1, 1))
            write(c, chats)
            return
        }
    }

    /** Puts a chat into a project (or takes it out when [proj] is empty). */
    fun setProj(c: Context, id: String, proj: String) {
        val a = readRaw(c)
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") == id) { if (proj.isEmpty()) o.remove("proj") else o.put("proj", proj) } }
        write(c, a)
    }

    fun delete(c: Context, id: String) {
        val a = readRaw(c); val n = JSONArray()
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") != id) n.put(o) }
        write(c, n)
    }

    fun clear(c: Context) = sp(c).edit().remove(KEY).apply()
}
