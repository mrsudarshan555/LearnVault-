package app.learnvault.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Local community timeline: posts, likes and comments stay on this phone (no account needed). */
object Community {
    private const val PREFS = "lv_native"
    private const val KEY = "community_native"
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun posts(c: Context): List<JSONObject> {
        val raw = sp(c).getString(KEY, null)
        if (raw == null) {
            val legacy = LegacyMigration.readLegacy(c)?.optString("lvposts").orEmpty()
            if (legacy.isNotBlank()) {
                try {
                    val a = JSONArray(legacy); sp(c).edit().putString(KEY, a.toString()).apply()
                } catch (e: Exception) { }
            }
        }
        val a = try { JSONArray(sp(c).getString(KEY, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        val out = ArrayList<JSONObject>(a.length())
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
        return out.sortedByDescending { it.optLong("t", 0L) }
    }

    private fun write(c: Context, list: List<JSONObject>) {
        val a = JSONArray(); list.forEach { a.put(it) }
        sp(c).edit().putString(KEY, a.toString()).apply()
    }

    fun add(c: Context, name: String, text: String, title: String = ""): String {
        val id = UUID.randomUUID().toString()
        val p = JSONObject().put("id", id).put("name", name.ifBlank { "You" }).put("text", text.trim()).put("title", title.trim())
            .put("t", System.currentTimeMillis()).put("likes", 0).put("liked", false).put("mine", true)
            .put("comments", JSONArray())
        write(c, listOf(p) + posts(c))
        return id
    }

    fun toggleLike(c: Context, id: String) {
        val list = posts(c)
        for (p in list) if (p.optString("id") == id) {
            val liked = !p.optBoolean("liked")
            p.put("liked", liked).put("likes", Math.max(0, p.optInt("likes") + if (liked) 1 else -1))
        }
        write(c, list)
    }

    fun comment(c: Context, id: String, name: String, text: String) {
        val list = posts(c)
        for (p in list) if (p.optString("id") == id) {
            val ca = p.optJSONArray("comments") ?: JSONArray().also { p.put("comments", it) }
            ca.put(JSONObject().put("name", name.ifBlank { "You" }).put("text", text.trim()).put("t", System.currentTimeMillis()))
        }
        write(c, list)
    }

    fun delete(c: Context, id: String) = write(c, posts(c).filterNot { it.optString("id") == id })
}
