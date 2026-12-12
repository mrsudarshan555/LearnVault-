package app.learnvault.data

import org.json.JSONArray
import org.json.JSONObject

/** Small, null-safe helpers shared by the native repos (Step 3). */
internal fun JSONArray.objList(): List<JSONObject> {
    val out = ArrayList<JSONObject>(length())
    for (i in 0 until length()) optJSONObject(i)?.let { out.add(it) }
    return out
}

internal fun JSONArray.strList(): List<String> {
    val out = ArrayList<String>(length())
    for (i in 0 until length()) optString(i).takeIf { it.isNotEmpty() }?.let { out.add(it) }
    return out
}

internal fun JSONObject.str(key: String, def: String = ""): String =
    if (has(key) && !isNull(key)) optString(key, def) else def

internal fun JSONObject.long(key: String, def: Long = 0L): Long =
    if (has(key) && !isNull(key)) optLong(key, def) else def

internal fun JSONObject.int(key: String, def: Int = 0): Int =
    if (has(key) && !isNull(key)) optInt(key, def) else def

internal fun JSONObject.bool(key: String, def: Boolean = false): Boolean =
    if (has(key) && !isNull(key)) optBoolean(key, def) else def

internal fun JSONObject.dblOrNull(key: String): Double? =
    if (has(key) && !isNull(key)) optDouble(key, 0.0) else null

internal fun JSONArray.copyJson(): JSONArray = JSONArray(toString())
internal fun JSONObject.copyJson(): JSONObject = JSONObject(toString())
