package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Keeps what was said to the floating Saathi (the widget's Ask) so it is not lost.
 * The app page reads these chats (Android.bubbleChats) and adds them to its own saved chats list, the same list the
 * in-app talk uses. While the floating Saathi is still running its chat is marked "live", so the app shows the same chat
 * as it grows. Closing the floating Saathi ends that chat; the next start is a new chat.
 * Roles use the same letters as the app page: "u" = learner, "m" = Saathi.
 */
object BubbleChats {
    private const val KEY = "bubble_chats"
    private const val KEEP = 12

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    @Synchronized private fun read(ctx: Context): JSONArray =
        try { JSONArray(sp(ctx).getString(KEY, "[]")) } catch (e: Exception) { JSONArray() }

    @Synchronized private fun write(ctx: Context, a: JSONArray) {
        var arr = a
        while (arr.length() > KEEP) {
            val n = JSONArray()
            for (i in 1 until arr.length()) n.put(arr.get(i))
            arr = n
        }
        sp(ctx).edit().putString(KEY, arr.toString()).apply()
    }

    fun newId(): String = "b" + System.currentTimeMillis()

    /** Writes (or replaces) one chat. [msgs] are (role, text) pairs in order. Empty chats are not stored. */
    @Synchronized fun save(ctx: Context, id: String, msgs: List<Pair<String, String>>, live: Boolean) {
        val clean = msgs.filter { it.second.isNotBlank() }
        if (clean.isEmpty()) return
        val now = System.currentTimeMillis()
        val all = read(ctx)
        var created = now
        val out = JSONArray()
        for (i in 0 until all.length()) {
            val o = all.optJSONObject(i) ?: continue
            if (o.optString("id") == id) created = o.optLong("t", now) else out.put(o)
        }
        val ms = JSONArray()
        for ((r, t) in clean.takeLast(80)) ms.put(JSONObject().put("r", r).put("t", t.take(4000)))
        val first = clean.firstOrNull { it.first == "u" } ?: clean[0]
        val title = first.second.replace(Regex("\\s+"), " ").trim().take(42).ifBlank { "Chat" }
        out.put(JSONObject().put("id", id).put("t", created).put("u", now).put("title", title).put("msgs", ms).put("live", live))
        write(ctx, out)
    }

    /** Marks a chat as finished (not live any more). */
    @Synchronized fun finish(ctx: Context, id: String) {
        val all = read(ctx)
        for (i in 0 until all.length()) {
            val o = all.optJSONObject(i) ?: continue
            if (o.optString("id") == id) o.put("live", false)
        }
        write(ctx, all)
    }

    fun json(ctx: Context): String = read(ctx).toString()

    /** The app page has copied these chats into its own list: forget them here (never a chat that is still live). */
    @Synchronized fun drop(ctx: Context, idsJson: String) {
        val ids = HashSet<String>()
        try { val a = JSONArray(idsJson); for (i in 0 until a.length()) ids.add(a.optString(i)) } catch (e: Exception) { return }
        val all = read(ctx)
        val out = JSONArray()
        for (i in 0 until all.length()) {
            val o = all.optJSONObject(i) ?: continue
            if (!(o.optString("id") in ids && !o.optBoolean("live", false))) out.put(o)
        }
        write(ctx, out)
    }
}
