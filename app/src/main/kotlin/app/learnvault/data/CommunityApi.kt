package app.learnvault.data

import android.content.Context
import app.learnvault.Account
import app.learnvault.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Native client for the Community endpoints on the Cloudflare worker.
 * It uses the same routes as the old page through LVSRV.call / Android.apiCall.
 * Safety rules: only community and account routes; only GET, POST, and DELETE;
 * reject traversal, encoded dots or slashes, and request bodies larger than 2 MB.
 * The session token lives in Store.session and is sent only to our own HTTPS
 * address (Account.call checks that).
 */
object CommunityApi {
    class Res(val code: Int, val json: JSONObject?) {
        val ok: Boolean get() = code in 200..299
        /** worker error code, e.g. "not_member", "daily_limit", "file_too_big" (empty when none). */
        val error: String get() = json?.optString("error", "") ?: ""
    }

    fun hasSession(ctx: Context): Boolean = Store(ctx.applicationContext).session.isNotBlank()
    fun myUid(ctx: Context): String = Store(ctx.applicationContext).uid
    fun clearSession(ctx: Context) {
        val st = Store(ctx.applicationContext)
        st.session = ""
        st.uid = ""
    }

    private fun allowed(method: String, path: String): Boolean {
        val low = path.substringBefore('?').lowercase()
        if (low.contains("..") || low.contains("%2e") || low.contains("%2f") || low.contains("\\") || low.contains("//") || low.contains("@")) return false
        if (!(path.startsWith("/community/") || path == "/account" || path.startsWith("/account/"))) return false
        return method == "GET" || method == "POST" || method == "DELETE"
    }

    /** One call. Runs on Dispatchers.IO. A 401 ends the session (the page did the same in lvSessionEnded). */
    suspend fun call(ctx: Context, method: String, path: String, body: JSONObject? = null): Res = withContext(Dispatchers.IO) {
        if (!allowed(method, path)) return@withContext Res(400, null)
        val text = body?.toString() ?: ""
        if (text.length > 2 * 1024 * 1024) return@withContext Res(413, null)
        val r = Account.call(Store(ctx.applicationContext).session, method, path, text)
        val j: JSONObject? = try { JSONObject(r.second) } catch (e: Exception) { null }
        if (r.first == 401) {
            clearSession(ctx)
            Repo.update { it.copy(auth = false) }
        }
        Res(r.first, j)
    }
}
