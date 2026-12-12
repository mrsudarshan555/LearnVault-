package app.learnvault.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Small on-phone store for the Phase 8 study tools (flashcards, habits, exam date, glossary,
 * highlights, doubts, shortcuts, canvas, timeline). The old page kept all of it in one
 * localStorage JSON object; that object is copied here on first use and then saved natively.
 */
object P8Store {
    private const val PREFS = "lv_native"
    private const val KEY = "p8_native"
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(c: Context): JSONObject {
        val raw = sp(c).getString(KEY, null)
        if (raw != null) return try { JSONObject(raw) } catch (e: Exception) { JSONObject() }
        val legacy = LegacyMigration.readLegacy(c)?.optString("lvp8").orEmpty()
        val o = if (legacy.isBlank()) JSONObject() else try { JSONObject(legacy) } catch (e: Exception) { JSONObject() }
        sp(c).edit().putString(KEY, o.toString()).apply()
        return o
    }

    fun write(c: Context, o: JSONObject) = sp(c).edit().putString(KEY, o.toString()).apply()

    fun array(c: Context, name: String): JSONArray = read(c).optJSONArray(name) ?: JSONArray()

    fun putArray(c: Context, name: String, a: JSONArray) { val o = read(c); o.put(name, a); write(c, o) }

    fun add(c: Context, name: String, item: JSONObject) {
        val a = array(c, name).put(item); putArray(c, name, a)
    }

    fun remove(c: Context, name: String, id: String) {
        val a = array(c, name); val n = JSONArray()
        for (i in 0 until a.length()) { val o = a.optJSONObject(i) ?: continue; if (o.optString("id") != id) n.put(o) }
        putArray(c, name, n)
    }

    fun id(): String = UUID.randomUUID().toString()

    fun cards(c: Context): List<JSONObject> = items(c, "cards")
    fun habits(c: Context): List<JSONObject> = items(c, "habits")
    fun glossary(c: Context): List<JSONObject> = items(c, "glossary")
    fun highlights(c: Context): List<JSONObject> = items(c, "highlights")
    fun doubts(c: Context): List<JSONObject> = items(c, "doubts")
    fun prompts(c: Context): List<JSONObject> = items(c, "prompts")
    fun timeline(c: Context): List<JSONObject> = items(c, "timeline")

    private fun items(c: Context, name: String): List<JSONObject> {
        val a = array(c, name); val out = ArrayList<JSONObject>(a.length())
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
        return out.sortedByDescending { it.optLong("t", 0L) }
    }

    fun exam(c: Context): JSONObject = read(c).optJSONObject("exam") ?: JSONObject()

    fun setExam(c: Context, name: String, date: String) {
        val o = read(c); o.put("exam", JSONObject().put("name", name).put("date", date)); write(c, o)
    }

    fun daysLeft(c: Context): Int = try {
        val d = exam(c).optString("date")
        if (d.length != 10) 0 else {
            val end = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(d)?.time ?: 0L
            val today = java.util.Calendar.getInstance().apply {
                set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
                set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            }.timeInMillis
            Math.max(0, ((end - today) / 86_400_000L).toInt())
        }
    } catch (e: Exception) { 0 }

    fun todayKey(): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
}
