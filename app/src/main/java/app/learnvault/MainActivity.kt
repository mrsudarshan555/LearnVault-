package app.learnvault

import android.annotation.SuppressLint
import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.webkit.ValueCallback
import android.webkit.WebChromeClient.FileChooserParams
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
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

    /** The phone's own voice-typing screen (needs no permission from us). */
    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!t.isNullOrBlank()) js("window.lvVoice&&lvVoice(" + JSONObject.quote(t) + ")")
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    /** Audio tracking: microphone permission, then the screen-capture consent (this is how Android lets an app hear what the phone plays). */
    private val micPermTrack = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askProjection() else js("window.lvTrackState&&lvTrackState(false,'Microphone permission is needed to listen to the phone audio')")
    }
    private val projection = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == RESULT_OK && d != null) {
            Tracker.set(true, "Starting…")
            ContextCompat.startForegroundService(applicationContext, Intent(applicationContext, CaptureService::class.java).putExtra("code", r.resultCode).putExtra("data", d))
        } else js("window.lvTrackState&&lvTrackState(false,'Tracking was not allowed')")
    }
    private fun askProjection() {
        try { projection.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
        catch (e: Exception) { js("window.lvTrackState&&lvTrackState(false,'Could not start tracking on this phone')") }
    }

    /** Photo picker for the profile picture (the system picker, needs no permission). */
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        fileCb?.onReceiveValue(if (uri != null) arrayOf(uri) else null); fileCb = null
    }

    /** In-app speaking: our own listening screen (in the page) is driven from here. */
    private var recognizer: SpeechRecognizer? = null
    private var micLang = "en"
    private var lastLevel = 0L
    private val micPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startListening(micLang) else js("window.lvVoiceEnd&&lvVoiceEnd('perm')")
    }

    private fun startListening(lang: String) {
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                // some phones have no speech service: fall back to the phone's own voice-typing screen
                js("window.lvVoiceEnd&&lvVoiceEnd('')")
                try {
                    speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang == "hi") "hi-IN" else "en-IN"))
                } catch (e: Exception) { js("window.lvVoiceEnd&&lvVoiceEnd('na')") }
                return
            }
            recognizer?.destroy()
            val r = SpeechRecognizer.createSpeechRecognizer(this)
            recognizer = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) { js("window.lvVoiceState&&lvVoiceState('listening')") }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {
                    val n = System.currentTimeMillis()
                    if (n - lastLevel > 90) { lastLevel = n; js("window.lvVoiceLevel&&lvVoiceLevel(" + ((v + 2f) / 12f).coerceIn(0f, 1f) + ")") }
                }
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(e: Int) {
                    val why = when (e) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "none"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "net"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "perm"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "busy"
                        SpeechRecognizer.ERROR_CLIENT -> ""
                        else -> "na"
                    }
                    js("window.lvVoiceEnd&&lvVoiceEnd('$why')")
                }
                override fun onResults(b: Bundle?) {
                    val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (t.isNullOrBlank()) js("window.lvVoiceEnd&&lvVoiceEnd('none')") else js("window.lvVoice&&lvVoice(" + JSONObject.quote(t) + ")")
                }
                override fun onPartialResults(b: Bundle?) {
                    val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (!t.isNullOrBlank()) js("window.lvVoicePartial&&lvVoicePartial(" + JSONObject.quote(t) + ")")
                }
                override fun onEvent(t: Int, b: Bundle?) {}
            })
            r.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang == "hi") "hi-IN" else "en-IN")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        } catch (e: Exception) { js("window.lvVoiceEnd&&lvVoiceEnd('na')") }
    }

    override fun onDestroy() { Tracker.onChange = null; Tracker.onItem = null; try { recognizer?.destroy() } catch (e: Exception) { }; super.onDestroy() }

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
            override fun onShowFileChooser(w: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                return try { picker.launch("image/*"); true } catch (e: Exception) { fileCb = null; cb.onReceiveValue(null); false }
            }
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
        Reminder.schedule(applicationContext)
        Tracker.onChange = { js("window.lvTrackState&&lvTrackState(" + Tracker.on + "," + JSONObject.quote(Tracker.msg) + ")"); if (pageReady) js("window.lvRefresh&&lvRefresh()") }
        Tracker.onItem = { id -> io.execute { enrich(id) } }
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

    /** Counts a shared / copied link. Gives {"r":"ok"|"dup"|"bad","id":...}. */
    private fun addLinkJson(text: String, subject: String?): JSONObject {
        val p = LinkParser.parse(text, subject) ?: return JSONObject().put("r", "bad")
        store.findToday(p.url)?.let { return JSONObject().put("r", "dup").put("id", it.optString("id")) }
        val now = System.currentTimeMillis()
        val o = JSONObject()
            .put("id", "i$now").put("t", now).put("url", p.url)
            .put("platform", p.platform).put("kind", p.kind)
            .put("title", p.title).put("cls", 1)
        if (p.thumb.isNotBlank()) o.put("thumb", p.thumb)
        if (!store.add(o)) return JSONObject().put("r", "dup")
        val id = o.getString("id")
        io.execute { thumbFor(id); enrich(id) }
        return JSONObject().put("r", "ok").put("id", id)
    }

    private fun addText(text: String, subject: String?): String = addLinkJson(text, subject).optString("r")

    /** Real title / preview picture for a counted link (works without an AI key). */
    private fun thumbFor(id: String) {
        val cur = store.get(id) ?: return
        val url = cur.optString("url")
        val platform = cur.optString("platform")
        val f = JSONObject()
        val generic = cur.optString("title").let { t ->
            t.isBlank() || t == platform || t.startsWith("$platform ") && t.length <= platform.length + 7
        }
        if (platform == "YouTube") {
            Ai.youtubeInfo(url)?.let { (t, c) ->
                if (t.isNotBlank()) f.put("title", t)
                if (c.isNotBlank()) f.put("channel", c)
            }
        } else {
            Ai.ogInfo(url)?.let { (img, t) ->
                if (cur.optString("thumb").isBlank() && img.isNotBlank()) f.put("thumb", img)
                if (generic && t.isNotBlank()) f.put("title", t.take(120))
            }
        }
        if (f.length() > 0) { store.update(id, f); js("window.lvRefresh&&lvRefresh()") }
    }

    /** Share-to-Learn: a link shared from YouTube/Instagram/etc. is counted as one item. */
    private fun handleIntent(i: Intent?) {
        if (i == null || i.action != Intent.ACTION_SEND || i.type?.startsWith("text/") != true) return
        val r = addText(i.getStringExtra(Intent.EXTRA_TEXT) ?: "", i.getStringExtra(Intent.EXTRA_SUBJECT))
        val msg = when (r) {
            "ok" -> if (store.key.isBlank()) "Counted ✓ Add your Gemini key in Settings for AI notes" else "Counted ✓ AI is writing the note"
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

    /** Gets the title and captions/description, then asks Gemini for the detailed note and the Good/Medium/Useless rating. */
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
        if (cur.optInt("aud") == 1) {
            extra = cur.optString("tx"); src = "transcript"
        } else if (cur.optString("platform") == "YouTube") {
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
        val r = Ai.analyze(key, store.goal, cur.optString("olang").ifBlank { store.lang }, title, channel, cur.optString("platform"), kind, extra, src, recent(id), store.mode)
        val d = r.data
        if (d != null) {
            val topic = d.optString("topic").take(40)
            val f = JSONObject().put("ai", 1).put("src", src).put("topic", topic)
            if (cur.optString("title").isBlank() && d.optString("title").isNotBlank()) f.put("title", d.optString("title").take(100))
                .put("summary", d.optString("summary").take(3500)).put("why", d.optString("why").take(200))
            d.optJSONArray("points")?.let { f.put("points", it) }
            d.optJSONArray("terms")?.let { f.put("terms", it) }
            val latest = store.get(id)
            if (latest != null && latest.optInt("manual") != 1) f.put("cls", d.optInt("cls", 1).coerceIn(0, 2))
            if (latest != null && latest.optString("folder").isBlank()) f.put("folder", topic)
            store.update(id, f)
            js("window.lvRefresh&&lvRefresh()")
        } else if (r.error == "key") {
            js("window.lvRefresh&&lvRefresh('Gemini key was rejected. Check it in Settings.')")
        } else if (r.error == "rate") {
            js("window.lvRefresh&&lvRefresh('Gemini is busy (free limit). It will try again when you open the app.')")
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

        /** Reads the copied link and describes it for the preview card (no counting yet). */
        @JavascriptInterface fun clipText(): String {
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
            return text
        }

        /** Describes a link the learner typed or pasted into the box (no counting yet). */
        @JavascriptInterface fun peekText(text: String): String = describe(text)

        @JavascriptInterface fun peek(): String = describe(clipText())

        private fun describe(text: String): String {
            if (text.isBlank()) return JSONObject().put("ok", 0).put("err", "empty").toString()
            val p = LinkParser.parse(text, null) ?: return JSONObject().put("ok", 0).put("err", "bad").toString()
            return JSONObject().put("ok", 1).put("text", text).put("url", p.url).put("platform", p.platform)
                .put("kind", p.kind).put("title", p.title).put("thumb", p.thumb)
                .put("dup", if (store.findToday(p.url) != null) 1 else 0).toString()
        }

        /** Looks up the real title and picture of the copied link, then tells the preview card. */
        @JavascriptInterface fun peekMore(url: String) {
            Thread {
                try {
                    val o = JSONObject().put("url", url)
                    val host = (Uri.parse(url).host ?: "").lowercase()
                    if (host.contains("youtube.com") || host == "youtu.be") {
                        Ai.youtubeInfo(url)?.let { (t, c) -> o.put("title", t).put("channel", c) }
                    } else {
                        Ai.ogInfo(url)?.let { (img, t) -> o.put("thumb", img).put("title", t) }
                    }
                    js("window.lvPeekMore&&lvPeekMore(" + JSONObject.quote(o.toString()) + ")")
                } catch (e: Exception) { }
            }.start()
        }

        /** Counts the link (from the preview card). Gives {"r","id"}. */
        @JavascriptInterface fun addLink(text: String): String = addLinkJson(text, null).toString()

        /** Asks Gemini for quiz questions. Gives "ok" now, and the result later through lvQuizDone(id, json, err). */
        @JavascriptInterface fun makeQuiz(id: String, title: String, text: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            Thread {
                val r = Ai.quiz(store.key, store.goal, store.lang, title, text, store.mode)
                val d = r.data
                if (d != null) js("window.lvQuizDone&&lvQuizDone(" + JSONObject.quote(id) + "," + JSONObject.quote(d.toString()) + ",'')")
                else js("window.lvQuizDone&&lvQuizDone(" + JSONObject.quote(id) + ",'',"+ JSONObject.quote(r.error ?: "error") + ")")
            }.start()
            return "ok"
        }

        /** Profile mode and reminder time. The reminder is (re)scheduled only when its time changes. */
        @JavascriptInterface fun setPrefs(mode: String, rtime: String) {
            store.mode = mode
            if (rtime == store.rtime) return
            store.rtime = rtime
            runOnUiThread {
                Reminder.schedule(applicationContext)
                if (rtime != "Off" && android.os.Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        /** When each quiz question is due, for the reminder. */
        @JavascriptInterface fun setDues(json: String) { store.dues = json.take(20000) }

        /** Opens the phone's voice typing, answer comes back through lvVoice(text). */
        @JavascriptInterface fun listen(lang: String) {
            runOnUiThread {
                micLang = lang
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening(lang)
                else micPerm.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        @JavascriptInterface fun stopListen() { runOnUiThread { try { recognizer?.stopListening() } catch (e: Exception) { } } }
        @JavascriptInterface fun cancelListen() { runOnUiThread { try { recognizer?.cancel() } catch (e: Exception) { } } }

        /** Asks Gemini a question about the learner's saved notes. Gives "ok" now, the answer later through lvAskDone(qid, json, err). */
        @JavascriptInterface fun askMemory(qid: String, question: String, context: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            Thread {
                val r = Ai.ask(store.key, store.goal, store.mode, question, context)
                val d = r.data
                if (d != null) js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + "," + JSONObject.quote(d.toString()) + ",'')")
                else js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + ",''," + JSONObject.quote(r.error ?: "error") + ")")
            }.start()
            return "ok"
        }

        /** Audio tracking. Gives "ok" (consent screen is coming), "old" (needs Android 10+), "model" (speech model missing). */
        @JavascriptInterface fun startTracking(): String {
            if (Build.VERSION.SDK_INT < 29) return "old"
            if (Models.existing(applicationContext, store.speechLang) == null) return "model"
            runOnUiThread {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) askProjection()
                else micPermTrack.launch(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return "ok"
        }
        @JavascriptInterface fun stopTracking() { startService(Intent(applicationContext, CaptureService::class.java).setAction("STOP")) }
        @JavascriptInterface fun trackState(): String = Tracker.stateJson()
        @JavascriptInterface fun hasModel(): Boolean = Models.existing(applicationContext, store.speechLang) != null
        @JavascriptInterface fun speechLang(): String = store.speechLang
        @JavascriptInterface fun setSpeechLang(l: String) { store.speechLang = if (l == "en") "en" else "hi" }
        @JavascriptInterface fun downloadModel() {
            val lang = store.speechLang
            Thread {
                try {
                    Models.ensure(applicationContext, lang) { p -> js("window.lvModelProgress&&lvModelProgress($p)") }
                    js("window.lvModelDone&&lvModelDone(true,'')")
                } catch (e: Throwable) {
                    js("window.lvModelDone&&lvModelDone(false," + JSONObject.quote(e.message ?: "download failed") + ")")
                }
            }.start()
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
        @JavascriptInterface fun reanalyze(id: String, lang: String) {
            store.update(id, JSONObject().put("ai", 0).put("aiErr", 0).put("olang", lang))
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
