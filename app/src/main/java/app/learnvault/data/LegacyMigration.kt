package app.learnvault.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File

/**
 * One-time rescue of ALL the data the old HTML app kept in the WebView's localStorage (about 25 keys: lv, lvfst, lvchats, lvmem, lvposts, lvprojs, lvfocus, the P8 data ...).
 *
 * A hidden WebView is opened ONCE on the same origin the old app used (https://appassets.androidplatform.net), every key
 * is read and written to filesDir/legacy_localstorage.json (atomic write). The old localStorage is NOT touched or deleted,
 * so nothing can be lost; the flag is only set after the file was written. Step 2 (Repo) turns this file into the new store.
 *
 * This is the ONLY place that still uses a WebView. It is removed together with the old UI after the migration has shipped
 * for a few versions (see PORT_STATUS.md).
 */
object LegacyMigration {
    private const val PREFS: String = "lv_native"
    private const val FLAG: String = "compose_migrated_v1"
    private const val ORIGIN: String = "https://appassets.androidplatform.net/assets/index.html"
    private const val TIMEOUT_MS: Long = 8000L
    // v4.124: reads EVERY localStorage key (the old page keeps about 25 of them: lv, lvfst, lvchats, lvmem, lvposts, lvprojs, lvfocus, p8 data ...),
    // so nothing that a later port step needs can be missed. Values stay plain strings, exactly as the page stored them.
    private const val READ_JS: String =
        "(function(){try{var r={};for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);r[k]=localStorage.getItem(k)}return JSON.stringify(r)}catch(e){return ''}})()"

    fun isDone(ctx: Context): Boolean =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(FLAG, false)

    /** Counts failed attempts (WebView missing, timeout ...). After 5 the native app starts with an empty state; the old app's data stays where it is. */
    fun noteFailure(ctx: Context): Int {
        val sp = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val n = sp.getInt("compose_migrate_failures", 0) + 1
        sp.edit().putInt("compose_migrate_failures", n).apply()
        return n
    }

    fun legacyFile(ctx: Context): File = File(ctx.applicationContext.filesDir, "legacy_localstorage.json")

    /** The rescued keys, or null when there is nothing (fresh install) or the migration has not run yet. */
    fun readLegacy(ctx: Context): JSONObject? {
        return try {
            val f = legacyFile(ctx)
            if (!f.exists()) null else JSONObject(f.readText(Charsets.UTF_8))
        } catch (e: Exception) {
            null
        }
    }

    /** Must be called on the main thread. onDone(true) when the data was saved (or was already), false when it should be retried next launch. */
    @SuppressLint("SetJavaScriptEnabled")
    fun runIfNeeded(ctx: Context, onDone: (Boolean) -> Unit) {
        val app = ctx.applicationContext
        if (isDone(app)) {
            onDone(true)
            return
        }
        val handler = Handler(Looper.getMainLooper())
        val web = try {
            WebView(app)
        } catch (e: Exception) {
            onDone(false)   // WebView missing/updating: try again next launch
            return
        }
        var finished = false
        fun finish(ok: Boolean) {
            if (finished) return
            finished = true
            handler.removeCallbacksAndMessages(null)
            try {
                web.stopLoading()
                web.destroy()
            } catch (e: Exception) {
            }
            onDone(ok)
        }
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                if (finished) return
                view.evaluateJavascript(READ_JS) { raw ->
                    finish(save(app, raw))
                }
            }
        }
        handler.postDelayed({ finish(false) }, TIMEOUT_MS)
        web.loadDataWithBaseURL(ORIGIN, "<html><body></body></html>", "text/html", "utf-8", null)
    }

    /** raw is what evaluateJavascript returned: a JSON string literal that contains our JSON text. */
    private fun save(app: Context, raw: String?): Boolean {
        return try {
            if (raw == null) return false
            val v: Any? = JSONTokener(raw).nextValue()
            if (v !is String || v.isEmpty()) return false
            val obj = JSONObject(v)   // validates it
            val out = legacyFile(app)
            val tmp = File(out.parentFile, out.name + ".tmp")
            tmp.writeText(obj.toString(), Charsets.UTF_8)
            if (out.exists()) out.delete()
            if (!tmp.renameTo(out)) return false
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(FLAG, true).apply()
            true
        } catch (e: Exception) {
            false
        }
    }
}
