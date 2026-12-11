package app.learnvault.data

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Disk persistence of LvState: filesDir/lv_state.json, written atomically (temp file + rename), so a crash or a full disk
 * can never leave half a file. Blocking I/O: call from a background dispatcher only (Repo does).
 *
 * First start of the native app: if there is no lv_state.json yet but the one-time migration saved the old page's localStorage
 * (legacy_localstorage.json, see LegacyMigration), the old key "lv" is parsed into the new state and saved.
 */
object LvStateStore {
    private const val FILE: String = "lv_state.json"

    fun file(ctx: Context): File = File(ctx.applicationContext.filesDir, FILE)

    fun load(ctx: Context): LvState {
        val f = file(ctx)
        if (f.exists()) {
            try {
                return LvState.fromJson(JSONObject(f.readText(Charsets.UTF_8)))
            } catch (e: Exception) {
                // damaged file: keep a copy for inspection and fall through to the legacy import / defaults
                try { f.renameTo(File(f.parentFile, FILE + ".bad")) } catch (e2: Exception) { }
            }
        }
        val legacy = LegacyMigration.readLegacy(ctx)
        if (legacy != null) {
            val st = fromLegacy(legacy)
            save(ctx, st)
            return st
        }
        return LvState()
    }

    /** legacy = {key: stringValue} as dumped by LegacyMigration. */
    fun fromLegacy(legacy: JSONObject): LvState {
        val raw = legacy.optString("lv", "")
        if (raw.isEmpty() || legacy.isNull("lv")) return LvState()
        return try { LvState.fromJson(JSONObject(raw)) } catch (e: Exception) { LvState() }
    }

    fun save(ctx: Context, st: LvState): Boolean {
        return try {
            val out = file(ctx)
            val tmp = File(out.parentFile, FILE + ".tmp")
            tmp.writeText(st.toJson().toString(), Charsets.UTF_8)
            if (out.exists()) out.delete()
            tmp.renameTo(out)
        } catch (e: Exception) {
            false
        }
    }
}
