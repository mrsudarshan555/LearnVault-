package app.learnvault.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** User-added connector name + https URL, plus the icon-only switch of the connectors screen. */
object CustomConnectors {
    private const val PREFS = "lv_native"
    private const val KEY = "custom_connectors"
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun list(c: Context): List<JSONObject> {
        val a = try { JSONArray(sp(c).getString(KEY, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
        val out = ArrayList<JSONObject>(a.length())
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
        return out
    }

    private fun put(c: Context, a: JSONArray) = sp(c).edit().putString(KEY, a.toString()).apply()

    fun add(c: Context, name: String, url: String) {
        val a = JSONArray(); list(c).forEach { a.put(it) }
        a.put(JSONObject().put("n", name.trim().take(60)).put("u", url.trim().take(500)))
        put(c, a)
    }

    fun remove(c: Context, index: Int) {
        val a = JSONArray(); list(c).forEachIndexed { i, o -> if (i != index) a.put(o) }
        put(c, a)
    }

    fun iconsOnly(c: Context): Boolean = sp(c).getBoolean("conn_icons_only", false)
    fun setIconsOnly(c: Context, on: Boolean) = sp(c).edit().putBoolean("conn_icons_only", on).apply()
}
