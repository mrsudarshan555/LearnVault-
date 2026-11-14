package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Counted videos/reels/shorts + small settings, kept as JSON in private app storage. */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    @Synchronized fun all(): JSONArray =
        try { JSONArray(sp.getString("items", "[]")) } catch (e: Exception) { JSONArray() }

    @Synchronized private fun save(a: JSONArray) { sp.edit().putString("items", a.toString()).apply() }

    private fun startOfToday(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Returns false if the same link was already counted today (duplicate). */
    @Synchronized fun add(o: JSONObject): Boolean {
        val a = all()
        val day = startOfToday()
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            if (x.optString("url") == o.optString("url") && x.optLong("t") >= day) return false
        }
        a.put(o); save(a); return true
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
        val a = all(); val n = JSONArray()
        for (i in 0 until a.length()) if (a.getJSONObject(i).optString("id") != id) n.put(a.getJSONObject(i))
        save(n)
    }

    @Synchronized fun clear() { sp.edit().remove("items").apply() }

    var key: String
        get() = sp.getString("key", "") ?: ""
        set(v) { sp.edit().putString("key", v).apply() }
    var goal: String
        get() = sp.getString("goal", "") ?: ""
        set(v) { sp.edit().putString("goal", v).apply() }
    var lang: String
        get() = sp.getString("lang", "Auto") ?: "Auto"
        set(v) { sp.edit().putString("lang", v).apply() }
    var wifiOnly: Boolean
        get() = sp.getBoolean("wifi", false)
        set(v) { sp.edit().putBoolean("wifi", v).apply() }
}
