package app.learnvault

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.JsPromptResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var store: Store
    private var pageReady = false
    private var pending: Intent? = null
    private val io = Executors.newSingleThreadExecutor()

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(applicationContext)
        web = WebView(this)
        setContentView(web)
        applyBar("system")

        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, false)
        } else if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(s, WebSettingsCompat.FORCE_DARK_AUTO)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
                WebSettingsCompat.setForceDarkStrategy(s, WebSettingsCompat.DARK_STRATEGY_WEB_THEME_DARKENING_ONLY)
            }
        }

        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                loader.shouldInterceptRequest(request.url)

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.host == "appassets.androidplatform.net") return false
                try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (e: Exception) { }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { pageReady = false }

            override fun onPageFinished(view: WebView, url: String?) {
                pageReady = true
                handleIntent(pending ?: intent)
                pending = null
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onJsPrompt(view: WebView, url: String, message: String, defaultValue: String?, result: JsPromptResult): Boolean {
                val input = EditText(this@MainActivity)
                input.setSingleLine()
                input.setText(defaultValue ?: "")
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("LearnVault").setMessage(message).setView(input)
                    .setPositiveButton("OK") { _, _ -> result.confirm(input.text.toString()) }
                    .setNegativeButton("Cancel") { _, _ -> result.cancel() }
                    .setOnCancelListener { result.cancel() }
                    .show()
                return true
            }
        }
        web.addJavascriptInterface(Bridge(), "Android")
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("(window.lvBack&&lvBack())") { r -> if (r != "true") finish() }
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (pageReady) handleIntent(intent) else pending = intent
    }

    override fun onResume() {
        super.onResume()
        if (pageReady) js("window.lvRefresh&&lvRefresh()")
        enrichAll()
    }

    private fun js(code: String) { web.post { web.evaluateJavascript(code, null) } }

    private fun addText(text: String, subject: String?): String {
        val p = LinkParser.parse(text, subject) ?: return "bad"
        val now = System.currentTimeMillis()
        val o = JSONObject()
            .put("id", "i$now").put("t", now).put("url", p.url)
            .put("platform", p.platform).put("kind", p.kind)
            .put("title", p.title).put("cls", 1)
        if (!store.add(o)) return "dup"
        val id = o.getString("id")
        io.execute { enrich(id) }
        return "ok"
    }

    /** Share-to-Learn: a link shared from YouTube/Instagram/etc. is counted as one item. */
    private fun handleIntent(i: Intent?) {
        if (i == null || i.action != Intent.ACTION_SEND || i.type?.startsWith("text/") != true) return
        val r = addText(i.getStringExtra(Intent.EXTRA_TEXT) ?: "", i.getStringExtra(Intent.EXTRA_SUBJECT))
        val msg = when (r) {
            "ok" -> if (store.key.isBlank()) "Counted ✓ Add your Claude key in Settings for AI notes" else "Counted ✓ AI is writing the note"
            "dup" -> "Already counted today"
            else -> "No video link found"
        }
        i.action = null
        js("lvRefresh(" + JSONObject.quote(msg) + ")")
    }

    /** False when "Wi-Fi only" is on and the phone is not on Wi-Fi. */
    private fun networkOk(): Boolean {
        if (!store.wifiOnly) return true
        return try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork ?: return false
            cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } catch (e: Exception) { false }
    }

    /** A few things the learner saved lately, so the AI can connect a new video to earlier learning. */
    private fun recent(exceptId: String): String {
        val a = store.all()
        val sb = StringBuilder()
        var n = 0
        for (i in a.length() - 1 downTo 0) {
            val x = a.getJSONObject(i)
            if (x.optString("id") == exceptId || x.optString("topic").isBlank()) continue
            sb.append("- ").append(x.optString("topic")).append(": ").append(x.optString("title").take(70)).append('\n')
            n++
            if (n >= 6) break
        }
        return sb.toString()
    }

    /** Gets the title and captions/description, then asks Claude for the detailed note and the Good/Medium/Useless rating. */
    private fun enrich(id: String) {
        val cur = store.get(id) ?: return
        if (cur.optInt("ai") == 1 || cur.optInt("aiErr") == 1) return
        val key = store.key
        if (key.isBlank() || !networkOk()) { js("window.lvRefresh&&lvRefresh()"); return }

        var title = cur.optString("title")
        var channel = cur.optString("channel")
        var extra = ""
        var src = "title"
        val url = cur.optString("url")
        if (cur.optString("platform") == "YouTube") {
            if (channel.isEmpty()) {
                Ai.youtubeInfo(url)?.let { (t, c) ->
                    if (t.isNotBlank()) title = t
                    channel = c
                    store.update(id, JSONObject().put("title", title).put("channel", channel))
                }
            }
            Ai.youtubeText(url)?.let { (k, t) -> src = k; extra = t }
        }
        val kind = listOf("video", "reel", "short")[cur.optInt("kind").coerceIn(0, 2)]
        val r = Ai.analyze(key, store.goal, store.lang, title, channel, cur.optString("platform"), kind, extra, src, recent(id))
        val d = r.data
        if (d != null) {
            val topic = d.optString("topic").take(40)
            val f = JSONObject().put("ai", 1).put("src", src).put("topic", topic)
                .put("summary", d.optString("summary").take(3500)).put("why", d.optString("why").take(200))
            d.optJSONArray("points")?.let { f.put("points", it) }
            d.optJSONArray("terms")?.let { f.put("terms", it) }
            val latest = store.get(id)
            if (latest != null && latest.optInt("manual") != 1) f.put("cls", d.optInt("cls", 1).coerceIn(0, 2))
            if (latest != null && latest.optString("folder").isBlank()) f.put("folder", topic)
            store.update(id, f)
            js("window.lvRefresh&&lvRefresh()")
        } else if (r.error == "key") {
            js("window.lvRefresh&&lvRefresh('Claude key was rejected. Check it in Settings.')")
        } else if (r.error == "network") {
            js("window.lvRefresh&&lvRefresh('No internet. AI will try again when you open the app.')")
        } else {
            store.update(id, JSONObject().put("aiErr", 1))
            js("window.lvRefresh&&lvRefresh(" + JSONObject.quote("AI could not finish this one (" + (r.error ?: "error") + "). Use “Write summary again”.") + ")")
        }
    }

    /** Runs AI for any counted item that has no note yet (newest first, max 15). */
    private fun enrichAll() {
        if (store.key.isBlank()) return
        val a = store.all()
        val ids = ArrayList<String>()
        for (i in a.length() - 1 downTo 0) {
            val x = a.getJSONObject(i)
            if (x.optInt("ai") != 1 && x.optInt("aiErr") != 1 && ids.size < 15) ids.add(x.getString("id"))
        }
        ids.forEach { id -> io.execute { enrich(id) } }
    }

    private fun applyBar(theme: String) {
        val night = when (theme) {
            "dark" -> true
            "light" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val c = if (night) Color.BLACK else Color.parseColor("#F7F6F4")
        @Suppress("DEPRECATION") run { window.statusBarColor = c; window.navigationBarColor = c }
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        web.setBackgroundColor(c)
    }

    inner class Bridge {
        @JavascriptInterface fun getItems(): String = store.all().toString()

        @JavascriptInterface fun pasteLink(): String {
            var text = ""
            val latch = CountDownLatch(1)
            runOnUiThread {
                try {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    text = cm.primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity)?.toString() ?: ""
                } catch (e: Exception) { }
                latch.countDown()
            }
            latch.await(1, TimeUnit.SECONDS)
            return if (text.isBlank()) "empty" else addText(text, null)
        }

        @JavascriptInterface fun setClass(id: String, cls: Int) = store.setClass(id, cls)
        @JavascriptInterface fun deleteItem(id: String) = store.delete(id)
        @JavascriptInterface fun wipe() = store.clear()
        @JavascriptInterface fun hasKey(): Boolean = store.key.isNotBlank()

        @JavascriptInterface fun setKey(k: String) {
            store.key = k.trim()
            // a new key gives every earlier failed item another try
            val a = store.all()
            for (i in 0 until a.length()) {
                val x = a.getJSONObject(i)
                if (x.optInt("aiErr") == 1) store.update(x.getString("id"), JSONObject().put("aiErr", 0))
            }
            enrichAll()
        }

        @JavascriptInterface fun setCfg(goal: String, lang: String, wifi: Boolean) {
            store.goal = goal; store.lang = lang; store.wifiOnly = wifi
        }

        @JavascriptInterface fun setBar(theme: String) { runOnUiThread { applyBar(theme) } }

        /** Folder, tags and favourite of one counted item. */
        @JavascriptInterface fun setMeta(id: String, json: String) {
            try {
                val j = JSONObject(json)
                val f = JSONObject()
                for (k in listOf("folder", "tags", "fav")) if (j.has(k)) f.put(k, j.get(k))
                store.update(id, f)
            } catch (e: Exception) { }
        }

        /** "Write summary again" for one item. */
        @JavascriptInterface fun reanalyze(id: String) {
            store.update(id, JSONObject().put("ai", 0).put("aiErr", 0))
            io.execute { enrich(id) }
        }

        /** Builds PDF / Markdown / HTML / text from the model the page sends, then opens the share sheet. */
        @JavascriptInterface fun exportDoc(fmt: String, json: String) {
            Thread {
                try {
                    val res = Exporter.export(applicationContext, fmt, JSONObject(json))
                    runOnUiThread {
                        try {
                            startActivity(Intent.createChooser(res.share, "LearnVault").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                        } catch (e: Exception) { }
                        js("lvRefresh(" + JSONObject.quote(res.msg) + ")")
                    }
                } catch (e: Exception) {
                    js("lvRefresh(" + JSONObject.quote("Export failed: " + (e.message ?: "error")) + ")")
                }
            }.start()
        }

        @JavascriptInterface fun openUrl(url: String) {
            try {
                val u = Uri.parse(url)
                if (u.scheme == "http" || u.scheme == "https") startActivity(Intent(Intent.ACTION_VIEW, u))
            } catch (e: Exception) { }
        }
    }
}
