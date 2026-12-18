package app.learnvault

import android.annotation.SuppressLint
import android.Manifest
import android.app.KeyguardManager
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Base64
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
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
    companion object {
        /** Extra carried by the floating Saathi's tool intent; only the app itself can create a valid token. */
        const val EXTRA_TOOL_TOKEN = "app.learnvault.TOOL_TOKEN"
        @Volatile private var toolToken = ""

        /** A one-time, unguessable token for the next tool call coming from AskBubbleService. */
        fun newToolToken(): String {
            val t = java.util.UUID.randomUUID().toString() + java.util.UUID.randomUUID().toString()
            toolToken = t
            return t
        }

        private fun takeToolToken(t: String?): Boolean {
            val ok = t != null && t.isNotEmpty() && t == toolToken
            if (ok) toolToken = ""
            return ok
        }

        private const val MAX_BACKUP_BYTES = 20L * 1024 * 1024
        private const val MAX_BACKUP_ITEMS = 5000
        private const val MAX_BACKUP_SHOTS = 250
        private const val MAX_SHOT_BYTES = 2L * 1024 * 1024
        private const val MAX_PDF_BYTES = 18L * 1024 * 1024
        private const val MAX_COMMUNITY_FILE_BYTES = 5 * 1024 * 1024
    }

    private lateinit var web: WebView
    private lateinit var store: Store
    private var pageReady = false
    private var pending: Intent? = null
    /** Id of the tool call that came from the floating Saathi; its answer goes back to that talk. */
    @Volatile private var bubbleToolId = ""
    private val io = Executors.newFixedThreadPool(2)
    private val watchLock = java.util.concurrent.Semaphore(1)   // Gemini watches one video at a time: four at once go over the free limit and all but one fail
    private val inFlight = java.util.Collections.synchronizedSet(HashSet<String>())

    /** The phone's own voice-typing screen (needs no permission from us). */
    private val speech = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!t.isNullOrBlank()) js("window.lvVoice&&lvVoice(" + JSONObject.quote(t) + ")")
    }
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    /** Microphone asked from the Permissions page: just ask, do not start listening. */
    private val micPermOnly = registerForActivityResult(ActivityResultContracts.RequestPermission()) { js("window.lvRefresh&&lvRefresh()") }
    /** Phone lock: the AI on the lock screen may place calls (CALL_PHONE) and look names up in the contacts (READ_CONTACTS). */
    private val callPerms = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { js("window.lvLockRefresh&&lvLockRefresh()") }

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
    /** "Display over other apps" (needed for the floating panel). Always true before Android 6. */
    private fun canOverlay(): Boolean = Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(this)
    private var waitingOverlay = false
    /** Sends the learner to this app's own "Display over other apps" page; falls back to the general list, then to App info. */
    private fun openOverlaySettings() {
        val tries = listOf(
            Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
            Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
            Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        for (i in tries) { try { startActivity(i); return } catch (e: Exception) { } }
        js("window.lvToast&&lvToast('Open Settings, then Apps, then LearnVault, then Display over other apps')")
    }
    private fun askProjection() {
        try { projection.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
        catch (e: Exception) { js("window.lvTrackState&&lvTrackState(false,'Could not start tracking on this phone')") }
    }

    // ---------- PDF reader ----------
    private var pdfB64: String = ""
    private var pdfFile: File? = null
    private val pdfPicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) loadPdf(uri) }
    private val restorePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) restoreFrom(uri) else js("toast('No file chosen')") }
    /** Phase 8 app lock: Android's own confirm-credential screen (fingerprint, face or phone PIN). */
    private val keyguardAuth = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        js("window.p8BioResult&&p8BioResult(" + (r.resultCode == android.app.Activity.RESULT_OK) + ")")
    }

    /** Reads at most [max] bytes; throws instead of filling memory with an unexpected huge file. */
    private fun readAtMost(input: InputStream, max: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw java.io.IOException("too big")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** Puts a LearnVault backup file back: the counted items and their small pictures here, everything else through the page (lvRestore). */
    private fun restoreFrom(uri: Uri) {
        io.execute {
            try {
                val txt = contentResolver.openInputStream(uri)!!.use { readAtMost(it, MAX_BACKUP_BYTES).toString(Charsets.UTF_8) }
                val o = JSONObject(txt)
                if (o.optString("app") != "learnvault") throw Exception("not a backup")
                val have = HashSet<String>(); val cur = store.all()
                for (i in 0 until cur.length()) have.add(cur.getJSONObject(i).optString("id"))
                val items = o.optJSONArray("items") ?: org.json.JSONArray()
                if (items.length() > MAX_BACKUP_ITEMS) throw Exception("too many items")
                var n = 0
                for (i in 0 until items.length()) { val x = items.getJSONObject(i); if (x.optString("id") !in have) { cur.put(x); n++ } }
                if (n > 0) store.replaceAll(cur)
                val sh = o.optJSONObject("shots")
                if (sh != null) {
                    if (sh.length() > MAX_BACKUP_SHOTS) throw Exception("too many pictures")
                    val d = Shots.dir(applicationContext); val ks = sh.keys()
                    while (ks.hasNext()) {
                        val k = ks.next()
                        if (!k.matches(Regex("[A-Za-z0-9_-]{1,64}"))) continue
                        val s = sh.optString(k, "")
                        if (s.length.toLong() > (MAX_SHOT_BYTES * 4 / 3 + 8)) throw Exception("picture too big")
                        val b = android.util.Base64.decode(s, android.util.Base64.DEFAULT)
                        if (b.size > MAX_SHOT_BYTES) throw Exception("picture too big")
                        File(d, "$k.jpg").writeBytes(b)
                    }
                }
                val st = o.optJSONObject("settings")
                if (st != null) { if (store.goal.isBlank()) store.goal = st.optString("goal"); if (store.lang == "Auto") store.lang = st.optString("lang", "Auto"); store.mode = st.optString("mode", store.mode); store.voice = st.optString("voice", store.voice) }
                val page = o.optJSONObject("page") ?: JSONObject()
                js("window.lvRestore&&lvRestore(" + JSONObject.quote(page.toString()) + ")")
            } catch (e: Exception) { js("toast(" + JSONObject.quote("This file is not a LearnVault backup") + ")") }
        }
    }

    @Suppress("DEPRECATION")
    private fun streamUri(i: Intent): Uri? = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)

    private fun loadPdf(uri: Uri) {
        io.execute {
            try {
                val f = File(cacheDir, "open.pdf")
                val ins = contentResolver.openInputStream(uri) ?: throw Exception("no stream")
                val bytes = ins.use { readAtMost(it, MAX_PDF_BYTES) }
                f.writeBytes(bytes)
                var name = "PDF"
                try {
                    contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val ix = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (ix >= 0 && c.moveToFirst()) name = c.getString(ix) ?: name
                    }
                } catch (e: Exception) { }
                pdfFile = f
                pdfB64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                js("window.lvPdfIn&&lvPdfIn(" + JSONObject.quote(name.removeSuffix(".pdf").removeSuffix(".PDF")) + ")")
            } catch (e: Exception) {
                try { File(cacheDir, "open.pdf").delete() } catch (_: Exception) { }
                val msg = if (e.message == "too big") "This PDF is too big (limit 18 MB)" else "Could not open this PDF"
                js("window.lvPdfFail&&lvPdfFail(" + JSONObject.quote(msg) + ")")
            }
        }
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


    // ---------- live voice talk + photos ----------
    private var live: LiveSession? = null
    private var handedToBubble = false
    private var liveCtx = ""
    private var imgMode = "live"          // live = send to the talk, note = turn into a note
    private var camUri: Uri? = null
    @Volatile private var pickingImage = false
    /** A photo that must reach the AI helper once its talk is connected (set by "Photo > note"). */
    @Volatile private var pendingLiveImage: ByteArray? = null
    /** Saathi talk now lives in the floating service, so it keeps listening in every screen and after the app is closed, until Stop. */
    private val bubbleMicPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startBubble() else js("window.lvLiveState&&lvLiveState('error','Microphone permission is needed to talk')")
    }
    private fun startBubble() {
        if (AskBubbleService.running) { js("window.lvBubbleOn&&lvBubbleOn()"); return }
        try {
            ContextCompat.startForegroundService(applicationContext, Intent(applicationContext, AskBubbleService::class.java))
            js("window.lvBubbleOn&&lvBubbleOn()")
        } catch (e: Throwable) { js("window.lvLiveState&&lvLiveState('error','Android would not start the voice service')") }
    }

    /** Files for the AI chat: any type, several at once. The page gets a short description of each (see FileStash). */
    private val filePicker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNullOrEmpty()) { js("window.lvFilesPicked&&lvFilesPicked('[]')"); return@registerForActivityResult }
        io.execute {
            val arr = JSONArray()
            for (u in uris.take(5)) { try { arr.put(FileStash.load(applicationContext, u)) } catch (e: Throwable) { arr.put(JSONObject().put("err", "Could not read a file")) } }
            js("window.lvFilesPicked&&lvFilesPicked(" + JSONObject.quote(arr.toString()) + ")")
        }
    }

    private val liveMicPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) beginLive() else js("window.lvLiveState&&lvLiveState('error','Microphone permission is needed to talk')")
    }
    private val imgPick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) handlePickedImage(uri) else { pickingImage = false; js("window.lvImgFail&&lvImgFail('')") }
    }
    private val camShot = registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri
        if (ok && u != null) handlePickedImage(u) else { pickingImage = false; js("window.lvImgFail&&lvImgFail('')") }
    }

    private fun q(s: String): String = JSONObject.quote(s)

    private val liveEvents = object : LiveSession.Events {
        override fun onState(state: String, detail: String) {
            if (state == "live") { val p = pendingLiveImage; if (p != null) { pendingLiveImage = null; live?.sendImage(p) } }
            js("window.lvLiveState&&lvLiveState(" + q(state) + "," + q(detail) + ")")
        }
        override fun onUser(text: String) { js("window.lvLiveUser&&lvLiveUser(" + q(text) + ")") }
        override fun onModel(text: String) { js("window.lvLiveModel&&lvLiveModel(" + q(text) + ")") }
        override fun onTurnEnd() { js("window.lvLiveTurn&&lvLiveTurn()") }
        override fun onTool(id: String, name: String, args: JSONObject) {
            if (Connectors.handles(name)) { io.execute { val r = Connectors.run(applicationContext, name, args); try { live?.sendToolResult(id, name, r) } catch (_: Exception) { } }; return }
            if (P8Tools.handles(name)) { io.execute { val r = P8Tools.run(applicationContext, store.key, name, args); try { live?.sendToolResult(id, name, r) } catch (_: Exception) { } }; return }
            js("window.lvLiveTool&&lvLiveTool(" + q(id) + "," + q(name) + "," + q(args.toString()) + ")")
        }
        override fun onLevel(level: Float, speaking: Boolean) { js("window.lvLiveLevel&&lvLiveLevel(" + level + "," + speaking + ")") }
    }

    private fun beginLive() {
        stopLive()
        val j = try { JSONObject(liveCtx) } catch (e: Exception) { JSONObject() }
        val prompt = Ai.livePrompt(store.goal, j.optString("digest"), j.optString("current"), store.lang, Ai.MEM)
        val s = LiveSession(applicationContext, store.key, prompt, store.voice, Connectors.tools(applicationContext), liveEvents)
        live = s
        s.start()
    }

    private fun stopLive() {
        val s = live
        live = null
        s?.stop()
    }

    // v4.145: this old HTML screen is no longer the face of the app. A plain "open the app" tap (notification, alarm, widget body,
    // daily summary) goes to the native app; only the jobs the native shell cannot do yet (widget actions, share, PDF, tools) stay here.
    private var redirected = false
    private fun plainOpen(i: Intent?): Boolean {
        if (i == null) return true
        val a = i.action
        return a == null || a == Intent.ACTION_MAIN || a == DailySummary.ACT_OPEN || a == LvWidget.ACT_ASK || a == LvWidget.ACT_LINK ||
            a == LvWidget.ACT_NOTES || a == LvWidget.ACT_FOCUS || a == LvWidget.ACT_FOCUSGO
    }
    private fun openNative(src: Intent?) {
        try {
            val n = Intent(this, NativeShellActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            if (src != null && src.action != null && src.action != Intent.ACTION_MAIN) {
                n.setAction(src.action)
                src.getStringExtra(LvWidget.EXTRA_ACTION_TOKEN)?.let { n.putExtra(LvWidget.EXTRA_ACTION_TOKEN, it) }
            }
            startActivity(n)
        } catch (_: Throwable) { }
    }

    override fun onStart() {
        super.onStart()
        if (redirected) return
        AskBubbleService.setFront(true)      // v4.118: inside the app the floating circle is hidden
    }

    override fun onStop() {
        super.onStop()
        if (redirected) return
        if (!isChangingConfigurations) AskBubbleService.setFront(false)      // v4.118: app left, the floating circle shows by itself
        // leaving the app (or locking the phone) ends the talk; opening the photo picker does not.
        // The page reconnects by itself in onResume (lvResume) or when the person taps the circle
        if (!pickingImage && live != null) {
            stopLive()
            // v4.109: the talk was started inside the app and the learner now leaves: carry on as the floating circle
            if (canOverlay() && store.key.isNotBlank() && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED && !isChangingConfigurations) { handedToBubble = true; startBubble() }
        }
    }

    /** Photo -> small JPEG (right way up). */
    private fun jpegFromUri(uri: Uri, maxSide: Int): ByteArray? {
        return try {
            val b = BitmapFactory.Options()
            b.inJustDecodeBounds = true
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
            var sample = 1
            while (Math.max(b.outWidth, b.outHeight) / sample > maxSide * 2) sample *= 2
            val o = BitmapFactory.Options()
            o.inSampleSize = sample
            var bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) } ?: return null
            var deg = 0
            try {
                contentResolver.openInputStream(uri)?.use { st ->
                    val ori = ExifInterface(st).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)
                    if (ori == 6) deg = 90 else if (ori == 3) deg = 180 else if (ori == 8) deg = 270
                }
            } catch (e: Exception) { }
            val scale = Math.min(1f, maxSide.toFloat() / Math.max(bmp.width, bmp.height))
            if (scale < 1f || deg != 0) {
                val m = Matrix()
                m.postScale(scale, scale)
                if (deg != 0) m.postRotate(deg.toFloat())
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            val bos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, bos)
            bos.toByteArray()
        } catch (e: Exception) { null }
    }

    private fun thumbUrl(jpeg: ByteArray): String {
        val b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return ""
        val sc = 220f / Math.max(b.width, b.height)
        val t = Bitmap.createScaledBitmap(b, Math.max(1, (b.width * sc).toInt()), Math.max(1, (b.height * sc).toInt()), true)
        val o = ByteArrayOutputStream()
        t.compress(Bitmap.CompressFormat.JPEG, 70, o)
        return "data:image/jpeg;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP)
    }

    private fun handlePickedImage(uri: Uri) {
        pickingImage = false
        val mode = imgMode
        io.execute {
            val jpeg = jpegFromUri(uri, if (mode == "live") 1024 else 1600)
            if (jpeg == null) {
                js("window.lvImgFail&&lvImgFail('Could not read that photo')")
            } else if (mode == "live") {
                live?.sendImage(jpeg)
                js("window.lvLiveImage&&lvLiveImage(" + q(thumbUrl(jpeg)) + ")")
            } else if (store.key.isBlank()) {
                js("window.lvNoteFromImage&&lvNoteFromImage('','nokey')")
            } else {
                val r = Ai.noteFromImage(store.key, store.goal, store.lang, Base64.encodeToString(jpeg, Base64.NO_WRAP))
                val d = r.data
                if (d != null && d.optString("body").isNotBlank()) {
                    // the photo also goes to the AI helper (Saathi): it is sent as soon as the talk is connected
                    pendingLiveImage = jpegFromUri(uri, 1024) ?: jpeg
                    js("window.lvNoteFromImage&&lvNoteFromImage(" + q(d.toString()) + ",''," + q(thumbUrl(jpeg)) + ")")
                }
                else js("window.lvNoteFromImage&&lvNoteFromImage(''," + q(r.error ?: "format") + ")")
            }
        }
    }

    override fun onDestroy() {
        if (redirected) { super.onDestroy(); return }
        try { netCb?.let { (getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(it) } } catch (e: Throwable) { }
        netCb = null
        try { billingObj?.close() } catch (e: Throwable) { }; stopLive(); LvWidget.onState = null; Tracker.onChange = null; Tracker.onItem = null; Ai.onSignInNeeded = { }; try { recognizer?.destroy() } catch (e: Exception) { }; super.onDestroy() }

    @SuppressLint("SetJavaScriptEnabled")
    @Suppress("DEPRECATION")
    // every Android permission page this app opens gets the direct page and an on-page guide (PermGuide)
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        super.startActivityForResult(PermGuide.prepare(this, intent), requestCode, options)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (plainOpen(intent)) { redirected = true; openNative(intent); finish(); return }
        if (!TamperGuard.ensureOrBlock(this)) return
        if (!TamperGuard.ensureOrBlock(this)) return
        store = Store(applicationContext)
        try { Ai.warmUp() } catch (e: Throwable) { }   // open the connection to the server and Google right away
        try { if (store.key.isNotBlank()) LiveSession.warm(store.key) } catch (e: Throwable) { }   // and the voice (WebSocket) client too
        try { Alarms.scheduleNext(applicationContext); StudyPlan.scheduleNext(applicationContext); AlarmVoice.prepareAsync(applicationContext) } catch (e: Throwable) { }
        // unpack the speech model that came inside the app, quietly, so tracking starts at once
        Thread { try { if (Models.bundled(applicationContext, store.speechLang)) Models.ensure(applicationContext, store.speechLang) { _, _, _ -> } } catch (e: Throwable) { } }.start()
        // Share sheet: a "LearnVault" target that Android can show in the top row
        try {
            val sc = androidx.core.content.pm.ShortcutInfoCompat.Builder(this, "lv_share")
                .setShortLabel("LearnVault").setLongLived(true)
                .setCategories(setOf("app.learnvault.category.SHARE_TEXT"))
                .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(this, R.drawable.ai_assistant_icon))
                .setIntent(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_SEND)).build()
            androidx.core.content.pm.ShortcutManagerCompat.pushDynamicShortcut(this, sc)
        } catch (e: Throwable) { }
        web = WebView(this)
        // Android 15+ draws apps edge to edge: keep the page clear of the status bar, the navigation bar, the camera cut-out and the keyboard.
        root = android.widget.FrameLayout(this)
        root.addView(web, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
        setContentView(root)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom))
            insets
        }
        applyBar(getSharedPreferences("lv_native", MODE_PRIVATE).getString("bar_theme", "system") ?: "system")
        // native cover (same colour + logo as the splash) until the page has drawn its first frame, so no web page loading is ever visible
        try {
            val night0 = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            val saved = getSharedPreferences("lv_native", MODE_PRIVATE).getString("bar_theme", "system")
            val dk = if (saved == "dark") true else if (saved == "light") false else night0
            val cv = android.widget.FrameLayout(this)
            cv.setBackgroundColor(if (dk) Color.parseColor("#12110F") else Color.parseColor("#F7F6F4"))
            val lg = android.widget.ImageView(this)
            lg.setImageResource(R.drawable.splash_logo)
            val sz = (96 * resources.displayMetrics.density).toInt()
            cv.addView(lg, android.widget.FrameLayout.LayoutParams(sz, sz, android.view.Gravity.CENTER))
            cv.isClickable = true
            root.addView(cv, android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT))
            cover = cv
            cv.postDelayed({ hideCover() }, 4000)
        } catch (e: Throwable) { }

        web.overScrollMode = android.view.View.OVER_SCROLL_NEVER
        web.isVerticalScrollBarEnabled = false
        web.isHorizontalScrollBarEnabled = false
        web.isHapticFeedbackEnabled = false
        val s = web.settings
        s.textZoom = 100
        s.setSupportZoom(false)
        s.builtInZoomControls = false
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
            .addPathHandler("/shots/", WebViewAssetLoader.InternalStoragePathHandler(this, Shots.dir(this)))
            .addPathHandler("/icons/", WebViewAssetLoader.InternalStoragePathHandler(this, IconCache.dir(this)))
            .build()
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.url.host == "appassets.androidplatform.net") {
                    SecureAssets.response(this@MainActivity, request.url.path ?: "")?.let { return it }
                }
                return loader.shouldInterceptRequest(request.url)
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.host == "appassets.androidplatform.net") return false
                // only ordinary web and mail links leave the app; intent:, javascript:, file:, market: and the rest are dropped
                val sch = (u.scheme ?: "").lowercase()
                if (sch == "https" || sch == "http" || sch == "mailto") {
                    try { startActivity(Intent(Intent.ACTION_VIEW, u)) } catch (e: Exception) { }
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { pageReady = false }

            /** v4.76: if the phone kills the page's renderer (low memory), the app used to crash. Now the screen is simply made again. */
            @androidx.annotation.RequiresApi(26)
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                try { (view.parent as? android.view.ViewGroup)?.removeView(view); view.destroy() } catch (e: Throwable) { }
                runOnUiThread { try { recreate() } catch (e: Throwable) { finish() } }
                return true
            }

            override fun onPageFinished(view: WebView, url: String?) {
                pageReady = true
                handleIntent(pending ?: intent)
                pending = null
                web.postDelayed({ askAllPermissions() }, 1200)   // only notifications at start; other permissions are asked when the learner uses that feature (Accessibility is asked on the Get started screen, never auto-clicked)
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(w: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                val acc = try { p.acceptTypes?.joinToString(",") ?: "" } catch (e: Exception) { "" }
                val mime = if (acc.contains("pdf") || acc.contains(".txt")) "*/*" else "image/*"   // Community "attach file" also takes PDF and text
                return try { picker.launch(mime); true } catch (e: Exception) { fileCb = null; cb.onReceiveValue(null); false }
            }
            override fun onJsConfirm(view: WebView, url: String, message: String, result: android.webkit.JsResult): Boolean {
                if (isFinishing || isDestroyed) { result.cancel(); return true }   // no screen to ask on: the answer is "no" (never leave the page waiting)
                try {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("LearnVault").setMessage(message)
                        .setPositiveButton("OK") { _, _ -> result.confirm() }
                        .setNegativeButton("Cancel") { _, _ -> result.cancel() }
                        .setOnCancelListener { result.cancel() }
                        .show()
                } catch (e: Exception) { result.cancel() }   // cannot show the question: the answer is "no"
                return true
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
        Tracker.onWidget = { LvWidget.refresh(applicationContext) }
        Tracker.onChange = { js("window.lvTrackState&&lvTrackState(" + Tracker.on + "," + JSONObject.quote(Tracker.msg) + ")"); if (pageReady) js("window.lvRefresh&&lvRefresh()") }
        Tracker.onItem = { id -> io.execute { enrich(id) } }
        Ai.onSignInNeeded = { store.session = ""; store.uid = ""; js("window.lvSessionEnded&&lvSessionEnded()") }
        web.addJavascriptInterface(Bridge(), "Android")
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                web.evaluateJavascript("(window.lvBack&&lvBack())") { r -> if (r != "true") finish() }
            }
        })
    }

    private var permAskedThisRun = false

    /** The phone's own one-tap box "Allow LearnVault to run without battery limits" (needed so alarms and locks are not killed). Asked once. */
    private fun askBatteryOnce() {
        try {
            val sp = getSharedPreferences("lv_native", MODE_PRIVATE)
            if (sp.getBoolean("batt_asked", false)) return
            val pm = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            if (pm.isIgnoringBatteryOptimizations(packageName)) return
            sp.edit().putBoolean("batt_asked", true).apply()
            // No direct exemption request (Google Play allows it only when the core function breaks without it). The person opens the battery list from Settings if they want.
        } catch (e: Throwable) { }
    }

    /** The phone's Accessibility page with the LearnVault row lit up (the other rows dim). Phones that do not know the hint just open the page. */
    private fun accessIntent(): Intent {
        val cn = packageName + "/" + packageName + ".ReelWatcher"
        val b = android.os.Bundle().apply { putString(":settings:fragment_args_key", cn) }
        return Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key", cn).putExtra(":settings:show_fragment_args", b)
    }

    /** At app start only notifications are asked; microphone, calls, contacts and storage are asked when the learner uses that feature. */
    private fun askAllPermissions() {
        if (permAskedThisRun) return
        permAskedThisRun = true
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    /** The Permissions page can still ask for every normal permission, but only after the learner taps it. */
    private fun requestAllPermissionsFromPage() {
        val need = ArrayList<String>()
        fun add(p: String) { if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) need.add(p) }
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        add(Manifest.permission.RECORD_AUDIO)
        add(Manifest.permission.CALL_PHONE)
        add(Manifest.permission.READ_CONTACTS)
        if (Build.VERSION.SDK_INT <= 28) add("android.permission.WRITE_EXTERNAL_STORAGE")
        if (need.isEmpty()) return
        try { androidx.core.app.ActivityCompat.requestPermissions(this, need.toTypedArray(), 91) } catch (e: Throwable) { }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 91 && pageReady) { js("window.lvRefresh&&lvRefresh()"); askBatteryOnce() }
    }

    private fun pdfPageCount(path: String): Int {
        var pfd: android.os.ParcelFileDescriptor? = null
        return try {
            pfd = android.os.ParcelFileDescriptor.open(File(path), android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            val r = android.graphics.pdf.PdfRenderer(pfd)
            val n = r.pageCount
            r.close()
            n
        } catch (e: Throwable) { 0 } finally { try { pfd?.close() } catch (e: Throwable) { } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (plainOpen(intent)) { openNative(intent); return }
        setIntent(intent)
        if (pageReady) handleIntent(intent) else pending = intent
    }

    override fun onResume() {
        super.onResume()
        if (redirected) return
        // coming back: the floating circle that took over when we left closes, the in-app talk is used again
        if (handedToBubble) { handedToBubble = false; try { startService(Intent(applicationContext, AskBubbleService::class.java).setAction(AskBubbleService.ACTION_CLOSE)) } catch (_: Throwable) { } }
        try { Ai.warmUp(); if (store.key.isNotBlank()) LiveSession.warm(store.key) } catch (e: Throwable) { }   // back in the app: keep the connection warm
        try { BuddyWidget.opened(this) } catch (e: Throwable) { }
        if (!billingSynced && store.session.isNotBlank()) { billingSynced = true; try { billing().restore(true) } catch (e: Throwable) { } }
        LockCover.hide()
        applyEngine()
        watchNet()
        FocusSfx.warm(applicationContext)
        try { FocusGuard.expireIfDue(applicationContext) } catch (e: Throwable) { }
        try { Bedtime.fire(applicationContext) } catch (e: Throwable) { }
        try { DailySummary.fire(applicationContext) } catch (e: Throwable) { }
        try {
            val miss = Alarms.missedTime(applicationContext)
            if (miss != null && pageReady) {
                val t = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date(miss))
                js("window.toast&&toast(" + JSONObject.quote("The " + t + " alarm did not ring: the phone had stopped LearnVault. In phone Settings > Apps > LearnVault: turn Autostart ON and Battery = No restrictions.") + ")")
                Alarms.scheduleNext(applicationContext)
            }
        } catch (e: Throwable) { }
        if (pageReady) js("window.lvFocusSync&&lvFocusSync()")
        if (pageReady) js("window.lvResume&&lvResume()")
        if (waitingOverlay) { waitingOverlay = false; if (pageReady) js("window.lvOverlayBack&&lvOverlayBack(" + canOverlay() + ")") }
        LvWidget.onState = { pushWidgetState() }
        LvWidget.selfTest(this)
        if (pageReady) { pushWidgetState(); js("window.lvRefresh&&lvRefresh()") }
        enrichAll()
    }

    /** {"added","canPin","sdk","ever","dismissed","back"} for the widget teaching card. */
    private fun widgetJson(): String {
        val added = LvWidget.isAdded(this)
        if (added && !store.widgetAdded) store.widgetAdded = true
        val canPin = Build.VERSION.SDK_INT >= 26 && try {
            android.appwidget.AppWidgetManager.getInstance(this).isRequestPinAppWidgetSupported()
        } catch (e: Throwable) { false }
        return JSONObject().put("added", added).put("canPin", canPin).put("sdk", Build.VERSION.SDK_INT)
            .put("ever", store.widgetAdded).put("dismissed", store.widgetDismissed).put("back", store.widgetBack).toString()
    }

    private fun pushWidgetState() {
        if (pageReady) js("window.lvWidgetState&&lvWidgetState(" + JSONObject.quote(widgetJson()) + ")")
    }

    private var billingObj: Billing? = null
    private var billingSynced = false
    private fun billing(): Billing = billingObj ?: Billing(this, store, { c -> js(c) }, { m -> runOnUiThread { android.widget.Toast.makeText(applicationContext, m, android.widget.Toast.LENGTH_LONG).show() } }).also { billingObj = it }

    private fun js(code: String) { web.post { web.evaluateJavascript(code, null) } }

    @Volatile private var pvToken = 0

    /** Plays raw 24 kHz mono 16-bit sound; stops early when a newer preview (or stopPreview) bumps [pvToken]. */
    private fun playPreview(pcm: ByteArray, tok: Int) {
        val minOut = android.media.AudioTrack.getMinBufferSize(24000, android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT)
        val buf = maxOf(minOut, 4800)
        val t = android.media.AudioTrack.Builder()
            .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(24000).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(buf).setTransferMode(android.media.AudioTrack.MODE_STREAM).build()
        js("window.lvVoicePv&&lvVoicePv('play',0)")
        try {
            t.play()
            var i = 0
            while (i < pcm.size && tok == pvToken) {
                val n = minOf(2400, pcm.size - i)                      // 50 ms of sound
                var sum = 0.0; var k = i
                while (k + 1 < i + n) { val v = ((pcm[k].toInt() and 0xFF) or (pcm[k + 1].toInt() shl 8)).toShort().toInt(); sum += v.toDouble() * v; k += 2 }
                val level = minOf(1.0, Math.sqrt(sum / maxOf(1, n / 2)) / 32768.0 * 4.0)
                js("window.lvVoicePv&&lvVoicePv('level'," + String.format(java.util.Locale.US, "%.3f", level) + ")")
                t.write(pcm, i, n)
                i += n
            }
            if (tok == pvToken) try { Thread.sleep(buf * 1000L / 48000L + 120L) } catch (e: InterruptedException) { }
        } finally {
            try { if (tok != pvToken) { t.pause(); t.flush() } else t.stop() } catch (e: Exception) { }
            t.release()
        }
        if (tok == pvToken) js("window.lvVoicePv&&lvVoicePv('end',0)")
    }

    /** Counts a shared / copied link. Gives {"r":"ok"|"dup"|"bad","id":...}. */
    private fun addLinkJson(text: String, subject: String?, olang: String = ""): JSONObject {
        val all = LinkParser.parseAll(text)
        if (all.size > 1) {
            // several links pasted together: every one is counted and gets its own note
            val ids = JSONArray(); var dup = 0
            for (q in all) { val o = addParsed(q, olang); if (o.optString("r") == "ok") ids.put(o.getString("id")) else dup++ }
            if (ids.length() == 0) return JSONObject().put("r", "dup").put("n", 0)
            return JSONObject().put("r", "ok").put("id", ids.getString(0)).put("ids", ids).put("n", ids.length()).put("dup", dup)
        }
        val p = LinkParser.parse(text, subject) ?: return JSONObject().put("r", "bad")
        return addParsed(p, olang)
    }

    private fun addParsed(p: LinkParser.Parsed, olang: String): JSONObject {
        run {
            val u = p.url.lowercase()
            // shared chats (Claude, ChatGPT, Gemini) are drawn by scripts: the page has no readable text for us, so a note would only be made of the website footer
            if (u.contains("claude.ai/share") || u.contains("chatgpt.com/share") || u.contains("chat.openai.com/share") || u.contains("gemini.google.com/share") || u.contains("g.co/gemini/share"))
                return JSONObject().put("r", "chat")
        }
        store.findToday(p.url)?.let { return JSONObject().put("r", "dup").put("id", it.optString("id")) }
        val now = System.currentTimeMillis()
        val id = "i" + now + "_" + java.util.UUID.randomUUID().toString().take(8)
        val o = JSONObject()
            .put("id", id).put("t", now).put("url", p.url)
            .put("platform", p.platform).put("kind", p.kind)
            .put("title", p.title).put("cls", 1)
        if (p.thumb.isNotBlank()) o.put("thumb", p.thumb)
        if (olang.isNotBlank()) o.put("olang", olang)
        if (!store.add(o)) return JSONObject().put("r", "dup")
        io.execute { thumbFor(id); enrich(id) }
        return JSONObject().put("r", "ok").put("id", id)
    }

    private fun addText(text: String, subject: String?): String {
        val r = addLinkJson(text, subject).optString("r")
        if (r != "bad") return r
        // no link at all: the shared words themselves become a note (a copied chat, an article, a message)
        val body = text.trim()
        if (body.length < 20) return "bad"
        val now = System.currentTimeMillis()
        val id = "i" + now + "_" + java.util.UUID.randomUUID().toString().take(8)
        val ttl = (subject?.trim().orEmpty().ifEmpty { body.lineSequence().first { it.isNotBlank() }.trim() }).take(80)
        val o = JSONObject().put("id", id).put("t", now).put("url", "").put("platform", "Text").put("kind", 0)
            .put("title", ttl).put("cls", 1).put("txt", body.take(30000))
        if (!store.add(o)) return "dup"
        io.execute { enrich(id) }
        return "ok"
    }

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
        // v4.109: an old widget/share intent must never run again. When the phone re-opens the app from Recents, or the screen is
        // made again after the phone stopped it, Android hands back the ORIGINAL launch intent, which used to open the AI by itself.
        if (i != null && (i.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) { i.action = null; return }
        if (i != null && i.getBooleanExtra("lv_done", false)) { i.action = null; return }
        i?.putExtra("lv_done", true)
        // a tool the floating Saathi (opened from the widget) wants run by the page
        if (i != null && i.action == AskBubbleService.ACTION_TOOL) {
            val tid = i.getStringExtra("tid") ?: ""
            val tn = i.getStringExtra("tname") ?: ""
            val ta = i.getStringExtra("targs") ?: "{}"
            val trusted = takeToolToken(i.getStringExtra(EXTRA_TOOL_TOKEN))
            i.action = null
            if (!trusted) return
            bubbleToolId = tid
            if (P8Tools.handles(tn)) {
                val args = try { JSONObject(ta) } catch (e: Exception) { JSONObject() }
                io.execute {
                    val r = P8Tools.run(applicationContext, store.key, tn, args)
                    try { (AskBubbleService.liveRef ?: live)?.sendToolResult(tid, tn, r) } catch (_: Exception) { }
                    if (tid == bubbleToolId) bubbleToolId = ""
                }
                return
            }
            js("window.lvLiveTool&&lvLiveTool(" + JSONObject.quote(tid) + "," + JSONObject.quote(tn) + "," + JSONObject.quote(ta) + ")")
            return
        }
        // tap on the daily summary notification: open the full summary page
        if (i != null && i.action == DailySummary.ACT_OPEN) {
            i.action = null
            js("window.lvOpenSummary&&lvOpenSummary()")
            return
        }
        // taps on the home-screen widget
        val wa = i?.action
        if (i != null && wa != null && (wa == LvWidget.ACT_ASK || wa == LvWidget.ACT_LINK || wa == LvWidget.ACT_NOTES || wa == LvWidget.ACT_PDF || wa == LvWidget.ACT_TRACK || wa == LvWidget.ACT_FOCUS || wa == LvWidget.ACT_FOCUSGO)) {
            val trusted = i.getStringExtra(LvWidget.EXTRA_ACTION_TOKEN) == store.actionToken
            i.action = null
            if (!trusted) return
            if (wa == LvWidget.ACT_TRACK) store.watch = true
            js("window.lvWidget&&lvWidget(" + JSONObject.quote(wa.substringAfterLast('.').lowercase()) + ")")
            return
        }
        if (i != null && (i.action == Intent.ACTION_SEND || i.action == Intent.ACTION_VIEW) && i.type == "application/pdf") {
            val u: Uri? = if (i.action == Intent.ACTION_VIEW) i.data else streamUri(i)
            i.action = null
            if (u != null) loadPdf(u)
            return
        }
        // Share sheet > "LearnVault AI": do not count at once, first ask the learner what to make (notes, PDF, only count)
        if (i != null && i.action == Intent.ACTION_SEND && i.type?.startsWith("text/") == true && i.component?.className?.endsWith(".ShareAi") == true) {
            val txt = i.getStringExtra(Intent.EXTRA_TEXT) ?: ""
            val p = LinkParser.parse(txt, i.getStringExtra(Intent.EXTRA_SUBJECT))
            if (p != null) {
                i.action = null
                val o = JSONObject().put("ok", 1).put("text", txt).put("url", p.url).put("platform", p.platform)
                    .put("kind", p.kind).put("title", p.title).put("thumb", p.thumb)
                    .put("dup", if (store.findToday(p.url) != null) 1 else 0).put("n", LinkParser.parseAll(txt).size)
                js("window.lvShareAi&&lvShareAi(" + JSONObject.quote(o.toString()) + ")")
                return
            }
        }
        val picked = i != null && i.action == Intent.ACTION_PROCESS_TEXT      // text selected anywhere > "LearnVault"
        if (i == null || (!picked && (i.action != Intent.ACTION_SEND || i.type?.startsWith("text/") != true))) return
        val r = if (picked) addText(i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString() ?: "", null)
            else addText(i.getStringExtra(Intent.EXTRA_TEXT) ?: "", i.getStringExtra(Intent.EXTRA_SUBJECT))
        val msg = when (r) {
            "ok" -> if (store.key.isBlank()) "Counted ✓ Add your Gemini key in Settings to get notes" else "Counted ✓ Writing your note"
            "dup" -> "Already counted today"
            else -> "Nothing to save. Share a link or at least a few words"
        }
        i.action = null
        js("lvRefresh(" + JSONObject.quote(msg) + ")")
    }

    /** True when the phone has a working internet connection (the network is "validated" by Android). If this cannot be read, it says true so the bar never lies. */
    private fun netIsOk(): Boolean = try {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val c = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)   // Wi-Fi or mobile, either works; "validated" is not required (it is often false on a Wi-Fi that works)
    } catch (e: Throwable) { true }

    private fun onWifi(): Boolean = try {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetwork
        n != null && cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    } catch (e: Exception) { false }

    /** False when "Wi-Fi only" is on and the phone is not on Wi-Fi. */
    private fun networkOk(): Boolean = !store.wifiOnly || onWifi()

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

    /**
     * Writes the note for one counted item, ONCE (an item with ai=1 is never done again).
     * YouTube: Gemini watches the video itself (topic, summary, key points, rating). If it cannot open the video
     * (private, too long, blocked) we fall back to captions / description. Other apps: only title + preview are public.
     */
    /** Tells the page how far the note is (0..100), or -1 to hide the bar. */
    private fun pct(id: String, p: Int, t: String) { js("window.lvPct&&lvPct(" + JSONObject.quote(id) + "," + p + "," + JSONObject.quote(t) + ")") }

    /** No safe way to write this note: keep the item counted, but no note and it is left out of PDFs. */
    private fun noteSkipped(id: String, why: String) {
        store.update(id, JSONObject().put("ai", 1).put("nopdf", 1).put("summary", why).put("src", "none").put("topic", "").put("points", JSONArray()).put("terms", JSONArray()))
        NoteProgress.problem(id, "No note: could not hear it"); pct(id, -1, "")
        js("window.lvRefresh&&lvRefresh()")
    }

    private fun enrich(id: String) {
        if (!inFlight.add(id)) return        // the same video is never written twice at once
        try { enrichNow(id) } finally { inFlight.remove(id) }
    }

    private fun enrichNow(id: String) {
        val cur = store.get(id) ?: return
        if (cur.optInt("ai") == 1 || cur.optInt("aiErr") == 1) return
        val key = store.key
        if (key.isBlank()) NoteProgress.problem(id, "Add your Gemini key to write notes")
        else if (!networkOk()) NoteProgress.problem(id, "No internet, note will wait"); pct(id, -1, "")
        if (key.isBlank() || !networkOk()) { pct(id, -1, ""); js("window.lvRefresh&&lvRefresh()"); return }
        pct(id, 5, "Starting")

        var title = cur.optString("title")
        var channel = cur.optString("channel")
        var url = cur.optString("url")
        val platform = cur.optString("platform")
        var audio = cur.optInt("aud") == 1
        val lang = cur.optString("olang").ifBlank { store.lang }
        val kind = listOf("video", "reel", "short")[cur.optInt("kind").coerceIn(0, 2)]
        // A reel the phone could not hear: NEVER write a note from its on-screen title alone (that is how wrong notes appear).
        // Find the very same video on YouTube and let Gemini WATCH it. If it cannot be found, say so and make no note.
        if (!audio && cur.optInt("rl") == 1 && url.isBlank()) {
            if (platform != "YouTube") { noteSkipped(id, "This reel could not be heard, so no note was written. Paste its link to get a full note."); return }
            pct(id, 12, "Finding the video")
            val found = Ai.findOnYoutube(title.ifBlank { cur.optString("cap") }, channel)
            if (found == null) { noteSkipped(id, "This short could not be heard or found, so no note was written. Paste its link to get a full note."); return }
            url = found
            store.update(id, JSONObject().put("url", found))
            // now the real length is known: a short watched for less than 60% of it gets no note (and no PDF)
            val len = Ai.youtubeLength(found)
            val seen = cur.optInt("dur")
            if (len > 0 && cur.optDouble("prog", -1.0) < 0.0 && seen < len * 0.6) { store.delete(id); pct(id, -1, ""); js("window.lvRefresh&&lvRefresh()"); return }
        }
        if (!audio && platform == "YouTube" && (channel.isEmpty() || cur.optInt("rl") == 1)) {
            Ai.youtubeInfo(url)?.let { (t, c) ->
                if (t.isNotBlank()) title = t
                channel = c
                store.update(id, JSONObject().put("title", title).put("channel", channel))
                NoteProgress.title(id, title)
            }
        }
        NoteProgress.step(id, 35); pct(id, 35, "Video found")

        var src = "title"
        var extra = ""
        val watch = if (!audio && platform == "YouTube") Ai.ytWatchUrl(url) else null
        var r: Ai.Result
        NoteProgress.step(id, 60); pct(id, 60, "Reading the video")
        // Real captions first: plain text goes down the server's model list (DeepSeek and the other big models). Gemini only WATCHES the video when there are no captions.
        var capDone: Ai.Result? = null
        var capText: String? = null
        if (watch != null) {
            val cap = try { Ai.youtubeText(url) } catch (e: Exception) { null }
            if (cap != null && cap.first == "transcript") {
                val t = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, cap.second, "transcript", recent(id), store.mode)
                if (t.data != null || t.error == "key" || t.error == "rate" || t.error == "network") { capDone = t; capText = cap.second }
            }
        }
        val cd = capDone
        if (cd != null) {
            r = cd
            if (r.data != null) { src = "transcript"; extra = capText ?: "" }
        } else if (watch != null) {
            watchLock.acquireUninterruptibly()
            r = try { Ai.analyze(key, store.goal, lang, title, channel, platform, kind, "", "title", recent(id), store.mode, watch) } finally { watchLock.release() }
            if (r.data != null) src = "video"
            else if (r.error != "key" && r.error != "rate" && r.error != "network") {
                Ai.youtubeText(url)?.let { (k, t) -> src = k; extra = t }
                r = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, extra, src, recent(id), store.mode)
            }
        } else {
            if (audio) { extra = cur.optString("tx"); src = "transcript" }
            else if (platform == "YouTube") Ai.youtubeText(url)?.let { (k, t) -> src = k; extra = t }
            else if (cur.optString("txt").isNotBlank()) { extra = cur.optString("txt"); src = "text" }
            else if (url.isNotBlank() && platform !in listOf("Instagram", "Facebook", "TikTok", "Snapchat")) Ai.pageText(url)?.let { t -> src = "article"; extra = t }
            // a reel's on-screen title is not trusted: with real words the note comes from the words only
            val aiTitle = if (audio && cur.optInt("rl") == 1) "" else title
            r = Ai.analyze(key, store.goal, lang, aiTitle, if (aiTitle.isEmpty()) "" else channel, platform, kind, extra, src, recent(id), store.mode)
        }

        val d = r.data
        if (d != null && d.optString("summary").isNotBlank()) {
            val topic = d.optString("topic").take(40)
            val f = JSONObject().put("ai", 1).put("src", src).put("topic", topic)
                .put("summary", d.optString("summary").take(9000))
                .put("why", d.optString("why").take(200))
            // a clear AI title only replaces a placeholder like "YouTube video"; the real title stays
            val generic = cur.optString("title").let { t -> t.isBlank() || t == platform || t.startsWith("$platform ") && t.length <= platform.length + 7 }
            val chosenLang = lang != "Auto" && lang.isNotBlank()
            if ((generic || chosenLang || (audio && cur.optInt("rl") == 1)) && d.optString("title").isNotBlank()) {
                if (!generic && cur.optString("otitle").isBlank()) f.put("otitle", cur.optString("title"))
                f.put("title", d.optString("title").take(100))
            }
            d.optJSONArray("tags")?.let { tg -> val have = store.get(id)?.optJSONArray("tags"); if (tg.length() > 0 && (have == null || have.length() == 0)) f.put("tags", tg) }
            d.optJSONArray("points")?.let { f.put("points", it) }
            d.optJSONArray("terms")?.let { f.put("terms", cleanTerms(it)) }
            d.optJSONArray("sections")?.let { f.put("sections", it) }
            d.optJSONArray("todo")?.let { f.put("todo", it) }
            if (d.optString("sh").isNotBlank()) f.put("sh", d.optString("sh").take(40))
            if (d.optString("th").isNotBlank()) f.put("th", d.optString("th").take(40))
            val latest = store.get(id)
            if (latest != null && latest.optInt("manual") != 1) f.put("cls", d.optInt("cls", 1).coerceIn(0, 2))
            // the sound was too broken to say anything: no PDF for it, and any PDF already made for it is removed (the picture and the count stay)
            if (d.optBoolean("junk", false)) {
                f.put("nopdf", 1); f.put("junk", 1)
                val names = ArrayList<String>()
                names.add(f.optString("title", "")); if (latest != null) { names.add(latest.optString("title")); names.add(latest.optString("otitle")) }
                try { Exporter.removeFor(applicationContext, names) } catch (e: Throwable) { }
            }
            if (latest != null && latest.optString("folder").isBlank()) f.put("folder", topic)
            // keep the real words (captions from the link) so the learner can read them on the Transcript page
            if (src == "transcript" && !audio && extra.length >= 20 && (latest == null || latest.optString("tx").isBlank())) f.put("tx", extra.take(24000))
            store.update(id, f)
            NoteProgress.done(id, f.optString("title", "")); pct(id, 100, "Note ready")
            js("window.lvRefresh&&lvRefresh()")
        } else if (r.error == "key") {
            NoteProgress.problem(id, "Could not reach the server"); pct(id, -1, "")
            js("window.lvRefresh&&lvRefresh('Could not reach the server. Try again.')")
        } else if (r.error == "rate") {
            NoteProgress.problem(id, "Gemini is busy, will retry"); pct(id, -1, "")
            js("window.lvRefresh&&lvRefresh('Gemini is busy (free limit). It will try again when you open the app.')")
        } else if (r.error == "network") {
            NoteProgress.problem(id, "No internet, note will wait")
            js("window.lvRefresh&&lvRefresh('No internet. AI will try again when you open the app.')")
        } else {
            store.update(id, JSONObject().put("aiErr", 1))
            NoteProgress.problem(id, "Note could not be written"); pct(id, -1, "")
            js("window.lvRefresh&&lvRefresh(" + JSONObject.quote("AI could not finish this one (" + (r.error ?: "format") + "). Use “Write summary again”.") + ")")
        }
    }

    /** Runs AI for any counted item that has no note yet (newest first, max 15). */
    private var netCb: ConnectivityManager.NetworkCallback? = null
    /** Notes are written on the phone only when the learner chose it AND the model is on the phone. */
    private fun applyEngine() {
        val local = getSharedPreferences("lv_native", MODE_PRIVATE).getString("engine", "cloud") == "local" && LocalLlm.ready(applicationContext)
        Ai.localGen = if (local) { s, u -> LocalLlm.generate(applicationContext, s, u) } else null
    }
    /** When the internet comes back, notes that were waiting for it are written without the learner doing anything. */
    private fun watchNet() {
        if (netCb != null) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    runOnUiThread { try { if (pageReady) enrichAll() } catch (e: Throwable) { } }
                }
                // the red / green bar at the top of the app follows the real state of the internet, not just "Wi-Fi is connected"
                override fun onCapabilitiesChanged(network: android.net.Network, caps: NetworkCapabilities) {
                    val ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    js("window.lvNet&&lvNet(" + ok + ")")
                }
                override fun onLost(network: android.net.Network) { js("window.lvNet&&lvNet(false)") }
            }
            cm.registerDefaultNetworkCallback(cb)
            netCb = cb
        } catch (e: Throwable) { }
    }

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

    private lateinit var root: android.widget.FrameLayout

    /** Google Play: a separate, plain disclosure and a clear "agree" before the person is sent to Accessibility settings. */
    private fun askAccessibility() {
        try {
            val msg = "LearnVault asks for the Accessibility service. It is optional: notes, quizzes and revision work without it.\n\n" +
                "What it is used for:\n" +
                "• notice reels and Shorts on screen in apps such as YouTube and Instagram, count them, and warn you at your daily limit\n" +
                "• close Shorts, reels or the apps you chose, and send you to the home screen, when you start App lock, Phone lock or a focus session\n" +
                "• in YouTube Study Mode, read the title and channel of the video on screen to check it against your goal\n\n" +
                "What it reads: the name of the open app and on-screen text, labels and ids, only for the jobs above. It skips password and text-entry fields. While tracking reels (Android 11+) it saves a small thumbnail of the reel on your phone only.\n\n" +
                "What leaves your phone: only the video title and channel for Study Mode and Goal guard, sent through LearnVault’s server to Google Gemini. We do not keep them.\n\n" +
                "You can turn it off any time in Android Settings > Accessibility."
            android.app.AlertDialog.Builder(this)
                .setTitle("Accessibility access")
                .setMessage(msg)
                .setPositiveButton("Agree and continue") { _, _ -> try { startActivity(accessIntent()) } catch (e: Exception) { } }
                .setNegativeButton("No thanks", null)
                .show()
        } catch (e: Throwable) { }
    }

    private var cover: android.view.View? = null
    private fun hideCover() {
        val c = cover ?: return
        cover = null
        c.animate().alpha(0f).setDuration(180).withEndAction { try { (c.parent as? android.view.ViewGroup)?.removeView(c) } catch (e: Throwable) { } }.start()
    }

    private fun applyBar(theme: String) {
        if (theme == "dark" || theme == "light") getSharedPreferences("lv_native", MODE_PRIVATE).edit().putString("bar_theme", theme).apply()
        val night = when (theme) {
            "dark" -> true
            "light" -> false
            else -> (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        val c = if (night) Color.parseColor("#12110F") else Color.parseColor("#F7F6F4")
        @Suppress("DEPRECATION") run { window.statusBarColor = c; window.navigationBarColor = c }
        if (this::root.isInitialized) root.setBackgroundColor(c)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        web.setBackgroundColor(c)
    }

    inner class Bridge {
        // ---- Google sign-in and calls that need your server account
        @JavascriptInterface fun googleSignIn() {
            runOnUiThread {
                Account.signIn(this@MainActivity) { j -> js("window.lvSignDone&&lvSignDone(" + org.json.JSONObject.quote(j) + ")") }
            }
        }
        @JavascriptInterface fun hasSession(): Boolean = store.session.isNotBlank()
        @JavascriptInterface fun myUid(): String = store.uid
        @JavascriptInterface fun clearSession() { store.session = ""; store.uid = "" }
        @JavascriptInterface fun apiCall(id: Int, method: String, path: String, body: String) {
            // ".." or an encoded dot could walk out of /community/ to any other server route
            val low = path.substringBefore('?').lowercase()   // only the route part; a query string may hold anything
            if (low.contains("..") || low.contains("%2e") || low.contains("%2f") || low.contains("\\") || low.contains("//") || low.contains("@") ||
                !(path.startsWith("/community/") || path == "/account" || path.startsWith("/account/")) || method !in listOf("GET", "POST", "DELETE")) {
                js("window.lvApiDone&&lvApiDone($id,400,\"\")"); return
            }
            if (body.length > 2 * 1024 * 1024) { js("window.lvApiDone&&lvApiDone($id,413,\"\")"); return }
            val sess = store.session
            Thread {
                val r = Account.call(sess, method, path, body)
                js("window.lvApiDone&&lvApiDone($id,${r.first}," + org.json.JSONObject.quote(r.second) + ")")
            }.start()
        }
        /** Community: a downloaded file (base64) is written to a private cache folder; returns its path ("" = failed). */
        @JavascriptInterface fun saveCommunityFile(name: String, b64: String): String {
            return try {
                if (b64.length.toLong() > (MAX_COMMUNITY_FILE_BYTES.toLong() * 4 / 3 + 8)) ""
                else {
                    val data = Base64.decode(b64, Base64.DEFAULT)
                    if (data.size > MAX_COMMUNITY_FILE_BYTES) ""
                    else {
                        val dir = File(applicationContext.cacheDir, "community"); dir.mkdirs()
                        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3600000L) it.delete() }
                        val safe = name.replace(Regex("[^\\p{L}\\p{M}\\p{N}._ -]"), "").trim().replace(Regex("\\s+"), "_").take(60).ifEmpty { "file" }
                        val f = File(dir, safe)
                        f.writeBytes(data)
                        f.absolutePath
                    }
                }
            } catch (e: Throwable) { "" }
        }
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

        @JavascriptInterface fun peek(): String {
            val t = clipText()
            val p = LinkParser.parse(t, null)
            // the same copied link was already shown once: do not pop it up again (the link box with Paste is still there)
            if (p != null && p.url == store.lastClip) return JSONObject().put("ok", 0).put("err", "empty").toString()
            if (p != null) store.lastClip = p.url
            return describe(t)
        }

        private fun describe(text: String): String {
            if (text.isBlank()) return JSONObject().put("ok", 0).put("err", "empty").toString()
            val p = LinkParser.parse(text, null) ?: return JSONObject().put("ok", 0).put("err", "bad").toString()
            return JSONObject().put("ok", 1).put("text", text).put("url", p.url).put("platform", p.platform)
                .put("kind", p.kind).put("title", p.title).put("thumb", p.thumb)
                .put("dup", if (store.findToday(p.url) != null) 1 else 0).put("n", LinkParser.parseAll(text).size).toString()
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

        /** Same, with the language chosen for this one video's note / PDF. */
        @JavascriptInterface fun addLinkL(text: String, lang: String): String = addLinkJson(text, null, lang).toString()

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
        @JavascriptInterface fun askMemory(qid: String, question: String, context: String, history: String, memory: String = ""): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            Thread {
                try {
                    val r = Ai.ask(store.key, store.goal, store.mode, question, context, history, memory)
                    val d = r.data
                    if (d != null) js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + "," + JSONObject.quote(d.toString()) + ",'')")
                    else js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + ",''," + JSONObject.quote(r.error ?: "error") + ")")
                } catch (e: Throwable) {
                    // never leave the Ask button stuck on "Thinking…"
                    js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + ",''," + JSONObject.quote("error") + ")")
                }
            }.start()
            return "ok"
        }

        /** Phase 1: the page sends the learner's "always with you" memory here whenever it changes, so notes, quizzes, files and the floating Saathi use it too. */
        /** Settings > Abilities: the page sends the names of the tools that are off (JSON array). */
        /** The page asks this when it opens and when the app comes back to the front. */
        @JavascriptInterface fun netOk(): Boolean = netIsOk()
        @JavascriptInterface fun setToolsOff(json: String) { store.toolsOff = json.take(4000) }
        @JavascriptInterface fun setMemoryCard(card: String) { val c = card.take(4000); Ai.MEM = c; store.memCard = c }

        /**
         * Phase 1: the background memory writer. Returns at once; the facts come back through lvMemExtracted(json, src).
         * One quiet second try on failure. It runs on its own thread, so a failure can never slow or stop the chat.
         */
        @JavascriptInterface fun extractMemory(src: String, text: String, known: String): String {
            if (store.key.isBlank() || !networkOk()) return "skip"
            Thread {
                try {
                    var r = Ai.extractMemory(store.key, text, known)
                    if (r.data == null && r.error != "key") { Thread.sleep(2500); r = Ai.extractMemory(store.key, text, known) }
                    val d = r.data
                    if (d != null) js("window.lvMemExtracted&&lvMemExtracted(" + JSONObject.quote(d.toString()) + "," + JSONObject.quote(src) + ")")
                } catch (e: Throwable) { }
            }.start()
            return "ok"
        }

        /** Accuracy checker: compares a saved note with its transcript, or with the real YouTube video. Result comes through lvChkDone(id, json, error). */
        @JavascriptInterface fun checkNote(id: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            val x = store.get(id) ?: return "none"
            val tx = x.optString("tx"); val vurl = Ai.ytWatchUrl(x.optString("url"))
            if (tx.length < 40 && vurl == null) return "nosrc"
            val sb = StringBuilder(x.optString("title")).append("\n\n").append(x.optString("summary")).append("\n")
            x.optJSONArray("points")?.let { for (i in 0 until it.length()) sb.append("- ").append(it.optString(i)).append("\n") }
            x.optJSONArray("sections")?.let { for (i in 0 until it.length()) { val z = it.optJSONObject(i) ?: continue; sb.append("\n").append(z.optString("h")).append("\n").append(z.optString("p")).append("\n") } }
            Thread {
                val r = Ai.check(store.key, store.lang, sb.toString(), tx, if (tx.length >= 40) null else vurl)
                val d = r.data
                if (d != null) {
                    d.put("t", System.currentTimeMillis())
                    store.update(id, JSONObject().put("acc", d))
                    js("window.lvChkDone&&lvChkDone(" + JSONObject.quote(id) + "," + JSONObject.quote(d.toString()) + ",'')")
                } else js("window.lvChkDone&&lvChkDone(" + JSONObject.quote(id) + ",''," + JSONObject.quote(r.error ?: "error") + ")")
            }.start()
            return "ok"
        }

        /** Memory trick for a saved note. Result comes through lvTrickDone(id, json, error). ask = optional question like "MCQ ke liye trick". */
        @JavascriptInterface fun trickNote(id: String, ask: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            val x = store.get(id) ?: return "none"
            val sb = StringBuilder(x.optString("title")).append("\n\n").append(x.optString("summary")).append("\n").append(x.optString("body")).append("\n")
            x.optJSONArray("points")?.let { for (i in 0 until it.length()) sb.append("- ").append(it.optString(i)).append("\n") }
            x.optJSONArray("terms")?.let { for (i in 0 until it.length()) { val z = it.optJSONObject(i) ?: continue; sb.append(z.optString("w")).append(": ").append(z.optString("m")).append("\n") } }
            x.optJSONArray("sections")?.let { for (i in 0 until it.length()) { val z = it.optJSONObject(i) ?: continue; sb.append("\n").append(z.optString("h")).append("\n").append(z.optString("p")).append("\n") } }
            if (sb.length < 60) return "empty"
            Thread {
                val r = Ai.trick(store.key, store.lang, store.goal, store.mode, sb.toString(), ask)
                val d = r.data
                if (d != null) {
                    d.put("t", System.currentTimeMillis())
                    store.update(id, JSONObject().put("trk", d))
                    js("window.lvTrickDone&&lvTrickDone(" + JSONObject.quote(id) + "," + JSONObject.quote(d.toString()) + ",'')")
                } else js("window.lvTrickDone&&lvTrickDone(" + JSONObject.quote(id) + ",''," + JSONObject.quote(r.error ?: "error") + ")")
            }.start()
            return "ok"
        }

        /** Backup: the page's data plus every counted item, thumbnails and settings (never the Gemini key) in one JSON file, shared through the share sheet. */
        @JavascriptInterface fun backupNow(state: String) {
            io.execute {
                try {
                    val o = JSONObject().put("app", "learnvault").put("v", 1).put("at", System.currentTimeMillis())
                    o.put("page", JSONObject(state)); o.put("items", store.all())
                    o.put("settings", JSONObject().put("goal", store.goal).put("lang", store.lang).put("mode", store.mode).put("voice", store.voice).put("rtime", store.rtime))
                    val sh = JSONObject()
                    Shots.dir(applicationContext).listFiles()?.forEach { f -> if (f.length() < 60000 && sh.length() < 400) sh.put(f.nameWithoutExtension, android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)) }
                    o.put("shots", sh)
                    val dir = File(cacheDir, "exports").apply { mkdirs() }
                    val f = File(dir, "LearnVault-backup-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()) + ".json")
                    f.writeText(o.toString())
                    fileAction(f.absolutePath, "application/json", "share")
                } catch (e: Exception) { js("toast('Backup failed')") }
            }
        }
        @JavascriptInterface fun restoreBackup() { runOnUiThread { try { restorePicker.launch("*/*") } catch (e: Exception) { js("toast('No file picker found')") } } }
        /** The version the app shows: always the same text as versionName in build.gradle.kts. */
        /** Chats had with the floating Saathi (widget Ask). The page copies them into its saved chats, then acknowledges the finished ones. */
        @JavascriptInterface fun cacheIcon(slug: String, domain: String) { try { IconCache.save(applicationContext, slug, domain) } catch (e: Exception) { } }
        @JavascriptInterface fun bubbleChats(): String = try { BubbleChats.json(applicationContext) } catch (e: Exception) { "[]" }
        @JavascriptInterface fun bubbleChatsAck(ids: String) { try { BubbleChats.drop(applicationContext, ids) } catch (e: Exception) { } }
        // Google Play Billing: see Billing.kt for the three product ids to create in Play Console.
        @JavascriptInterface fun buyPlan(plan: String) { runOnUiThread { try { billing().buy(plan) } catch (e: Throwable) { android.widget.Toast.makeText(applicationContext, "Google Play is not available", android.widget.Toast.LENGTH_SHORT).show() } } }
        @JavascriptInterface fun restorePurchases() { runOnUiThread { try { billing().restore() } catch (e: Throwable) { } } }
        @JavascriptInterface fun manageSubs() { runOnUiThread { try { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/account/subscriptions")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } } }
        @JavascriptInterface fun appVersion(): String = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        @JavascriptInterface fun reelLog(): String = RLog.text()
        /** Study routine. savePlan returns "ok" or a short error text. */
        @JavascriptInterface fun savePlan(json: String): String = try { StudyPlan.save(applicationContext, JSONObject(json)) ?: "ok" } catch (e: Exception) { "bad json" }
        @JavascriptInterface fun getPlan(): String = StudyPlan.describe(applicationContext).toString()
        @JavascriptInterface fun cancelPlan() { StudyPlan.cancel(applicationContext) }

        /** Single alarms ("tomorrow 6 am, Bharat is on"). setAlarm returns {"ok":true,"id":..,"rings_at":..} or {"ok":false,"error":..}. */
        @JavascriptInterface fun setAlarm(json: String): String = try { Alarms.set(applicationContext, JSONObject(json)).toString() } catch (e: Exception) { "{\"ok\":false,\"error\":\"bad json\"}" }
        @JavascriptInterface fun setAlarmSeries(json: String): String = try { Alarms.series(applicationContext, JSONObject(json)).toString() } catch (e: Exception) { "{\"ok\":false,\"error\":\"could not set the alarms\"}" }
        @JavascriptInterface fun updateAlarm(json: String): String = try { Alarms.update(applicationContext, JSONObject(json)).toString() } catch (e: Exception) { "{\"ok\":false,\"error\":\"could not change the alarm\"}" }
        @JavascriptInterface fun listAlarms(): String = Alarms.describe(applicationContext).toString()
        /** id of one alarm, or "all". Returns how many were removed. */
        @JavascriptInterface fun cancelAlarm(id: String): Int = Alarms.cancel(applicationContext, id)
        /** Settings: "AI voice" / "Phone voice" / "Ring only", and the name the alarm says. */
        /** The quiz questions the ringing alarm asks, and how many must be right (0 = off). */
        @JavascriptInterface fun setAlarmQs(json: String) { store.alarmQs = json.take(120000) }
        @JavascriptInterface fun setAlarmQuiz(n: Int) { store.alarmQuizN = n.coerceIn(0, 50) }
        @JavascriptInterface fun setAlarmCfg(mode: String, name: String) { if (AlarmVoice.setCfg(applicationContext, mode, name)) AlarmVoice.prepareAsync(applicationContext) }
        /** What the alarm needs from the phone: exact alarms, battery, the lock-screen screen, notifications. */
        @JavascriptInterface fun alarmStatus(): String {
            val c = applicationContext
            val pm = c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val full = if (Build.VERSION.SDK_INT >= 34) nm.canUseFullScreenIntent() else true
            return JSONObject().put("exact", Alarms.canExact(c)).put("battery", pm.isIgnoringBatteryOptimizations(c.packageName))
                .put("fullscreen", full).put("notifications", androidx.core.app.NotificationManagerCompat.from(c).areNotificationsEnabled())
                .put("access", StudyLock.isAccessibilityOn(c)).put("overlay", this@MainActivity.canOverlay())
                .put("mic", ContextCompat.checkSelfPermission(c, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                .put("sdk", Build.VERSION.SDK_INT).toString()
        }
        /** Opens the phone's own page: "exact", "battery", "fullscreen" or "app" (the app's settings). */
        @JavascriptInterface fun openAlarmSetting(which: String) {
            runOnUiThread {
                val pkg = android.net.Uri.parse("package:" + packageName)
                val tries = ArrayList<Intent>()
                if (which == "exact" && Build.VERSION.SDK_INT >= 31) tries.add(Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg))
                if (which == "access") { askAccessibility(); return@runOnUiThread }
                if (which == "overlay") { waitingOverlay = true; tries.add(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)) }
                if (which == "mic") { if (android.os.Build.VERSION.SDK_INT >= 23) { micPermOnly.launch(Manifest.permission.RECORD_AUDIO); return@runOnUiThread } }
                if (which == "notif" && android.os.Build.VERSION.SDK_INT >= 33) { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS); return@runOnUiThread }
                if (which == "battery") { tries.add(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                if (which == "fullscreen" && Build.VERSION.SDK_INT >= 34) tries.add(Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg))
                tries.add(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg))
                for (i in tries) { try { startActivity(i); return@runOnUiThread } catch (e: Exception) { } }
            }
        }

        /** Phone lock. Every setter returns "ok" or a short error text for the page to show. */
        @JavascriptInterface fun getLock(): String { LockService.sync(applicationContext); return StudyLock.status(applicationContext).toString() }
        @JavascriptInterface fun setLockDuration(minutes: Int): String {
            val e = StudyLock.setDuration(applicationContext, minutes)
            if (e == null) askLockNotification()
            return e ?: "ok"
        }
        @JavascriptInterface fun setLockDaily(from: String, to: String, daysCsv: String): String {
            val e = StudyLock.setDaily(applicationContext, from, to, daysCsv)
            if (e == null) askLockNotification()
            return e ?: "ok"
        }
        @JavascriptInterface fun setLockReels(limit: Int, minutes: Int): String {
            val e = StudyLock.setReels(applicationContext, limit, minutes)
            if (e == null) askLockNotification()
            return e ?: "ok"
        }
        /** Goal guard: 0 off, 1 count only what is not for the goal, 2 also close it. */
        /** "Keep calls open": the Phone and Contacts apps are not locked in strict mode. */
        @JavascriptInterface fun setLockAllowCalls(on: Boolean): String = StudyLock.setAllowCalls(applicationContext, on) ?: "ok"
        /** Asks for the two permissions the lock-screen AI needs to place a call. */
        @JavascriptInterface fun requestCallPerms(): String {
            runOnUiThread { try { callPerms.launch(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS)) } catch (e: Throwable) { } }
            return "ok"
        }
        /** "Display over other apps": Android only lets LearnVault put the AI screen over the lock screen with it. */
        @JavascriptInterface fun openLockOverlay(): String { runOnUiThread { openOverlaySettings() }; return "ok" }
        /** A test: opens the lock-screen AI screen now. */
        @JavascriptInterface fun openLockHelper(): String {
            runOnUiThread { try { startActivity(Intent(this@MainActivity, LockAskActivity::class.java)) } catch (e: Throwable) { } }
            return "ok"
        }
        /** Opens Android's "Activate device admin?" screen for LearnVault (the lock power only). */
        @JavascriptInterface fun openAdminSetup(): String {
            runOnUiThread {
                try {
                    startActivity(Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                        .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, android.content.ComponentName(applicationContext, LvAdmin::class.java))
                        .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                            "LearnVault only gets the power to lock the screen. It lets the lock work at once after every unlock. You can turn it off any time in Android Settings."))
                } catch (e: Throwable) { }
            }
            return "ok"
        }
        // ---- Ultra Focus ----
        /** Which permissions the chosen rules still need: ["accessibility","dnd"]. */
        @JavascriptInterface fun focusNeeds(json: String): String = FocusGuard.needs(applicationContext, json).toString()
        @JavascriptInterface fun focusStart(json: String): String = FocusGuard.start(applicationContext, json) ?: "ok"
        /** A break pauses the rules; until (ms) moves the end of the session, 0 keeps it. */
        @JavascriptInterface fun focusPause(paused: Boolean, until: Double): String { FocusGuard.setPaused(applicationContext, paused, until.toLong()); return "ok" }
        /** Strict focus must never trap the learner: this opens the dialer (the Phone app is never blocked). */
        @JavascriptInterface fun focusDial(): String {
            runOnUiThread { try { startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Throwable) { } }
            return "ok"
        }
        /** The session is over: a strict one that is not really over yet answers "locked" and stays. */
        @JavascriptInterface fun focusStop(): String = FocusGuard.requestStop(applicationContext)
        /** The quiz was passed: end everything now. */
        @JavascriptInterface fun focusUnlock(): String { FocusGuard.stop(applicationContext); return "ok" }
        /** Opens one of the running session's study apps from the timer screen. Any other package is refused. */
        @JavascriptInterface fun openStudyApp(pkg: String): String {
            if (pkg !in FocusGuard.studyApps(applicationContext)) return "not a study app"
            return try {
                val i = packageManager.getLaunchIntentForPackage(pkg) ?: return "not installed"
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); "ok"
            } catch (e: Throwable) { "could not open" }
        }
        /** Count-up focus: the ongoing notification with the running clock (the phone itself counts). */
        @JavascriptInterface fun focusCountNote(on: Boolean, base: Double, text: String, running: Boolean) { FocusGuard.countNote(applicationContext, on, base.toLong(), text, running) }
        /** The page tells the home-screen widget what the Focus session is doing (see FocusWidget). */
        @JavascriptInterface fun focusWidget(json: String) { FocusWidget.set(applicationContext, json) }
        @JavascriptInterface fun focusStatus(): String = FocusGuard.status(applicationContext).toString()
        @JavascriptInterface fun focusSchedSet(json: String): String = FocusSched.set(applicationContext, json) ?: "ok"

        // ---- Read an AI answer aloud, or send it to another app ----
        @JavascriptInterface fun speakText(t: String) { try { Speaker.onStart = { js("window.lvSpeakStart&&lvSpeakStart()") }; Speaker.onEnd = { js("window.lvSpeakEnd&&lvSpeakEnd()") }; Speaker.onFail = { why -> js("window.lvSpeakFail&&lvSpeakFail(" + JSONObject.quote(why) + ")") }; Speaker.speak(applicationContext, t) } catch (e: Throwable) { } }
        @JavascriptInterface fun stopSpeak() { try { Speaker.stop() } catch (e: Throwable) { } }
        @JavascriptInterface fun shareText(t: String) {
            runOnUiThread {
                try {
                    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t)
                    startActivity(Intent.createChooser(i, "Send").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Throwable) { }
            }
        }

        // ---- Phase 8: app lock, phone actions and Do Not Disturb ----
        /** Shows Android's own confirm screen. The page gets true/false through p8BioResult. */
        @JavascriptInterface fun confirmDeviceCredential() {
            runOnUiThread {
                try {
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    if (!km.isDeviceSecure) { js("window.p8BioResult&&p8BioResult(true)"); return@runOnUiThread }
                    val i = km.createConfirmDeviceCredentialIntent("LearnVault is locked", "Confirm it is you to open your notes")
                    if (i != null) keyguardAuth.launch(i) else js("window.p8BioResult&&p8BioResult(true)")
                } catch (e: Throwable) { js("window.p8BioResult&&p8BioResult(true)") }
            }
        }

        /** A contact name or a number becomes one dial target. The page already asked the learner to confirm. */
        private fun phoneTarget(q: String): String? {
            val t = q.trim()
            if (t.isEmpty()) return null
            val digits = t.filter { it.isDigit() }
            if (digits.length >= 3 && t.none { it.isLetter() }) return t
            val hit = try { LockCall.findContacts(applicationContext, t).firstOrNull() } catch (e: Throwable) { null }
            return hit?.number
        }

        @JavascriptInterface fun callNumber(q: String): String {
            val target = phoneTarget(q) ?: return "No saved contact matches that name. Say the full name or the number."
            val err = try { LockCall.dial(applicationContext, target) } catch (e: Throwable) { "The call could not be placed." }
            return err ?: "ok"
        }

        @JavascriptInterface fun sendSms(to: String, text: String): String {
            val target = phoneTarget(to) ?: return "No saved contact matches that name. Say the full name or the number."
            return try {
                runOnUiThread {
                    val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(target)))
                        .putExtra("sms_body", text.take(2000))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(i)
                }
                "ok"
            } catch (e: Throwable) { "The message app could not open." }
        }

        @JavascriptInterface fun setDnd(on: Boolean): String {
            return try {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
                if (!nm.isNotificationPolicyAccessGranted) {
                    runOnUiThread {
                        try { startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Throwable) { }
                        js("toast('Allow notification access once, then ask again')")
                    }
                    return "needs access"
                }
                nm.setInterruptionFilter(if (on) android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY else android.app.NotificationManager.INTERRUPTION_FILTER_ALL)
                "ok"
            } catch (e: Throwable) { "Android did not allow Do Not Disturb." }
        }

        // ---- Daily app limits (AppLimits) ----
        @JavascriptInterface
        fun limitStatus(): String = try { AppLimits.status(applicationContext).toString() } catch (e: Throwable) { "{}" }

        @JavascriptInterface
        fun limitSet(pkg: String, minutes: Int): String =
            try { AppLimits.set(applicationContext, pkg, minutes) ?: "" } catch (e: Throwable) { "Could not save" }

        @JavascriptInterface
        fun limitClear() { try { AppLimits.clear(applicationContext) } catch (e: Throwable) { } }

        /** Opens the phone's "Usage access" page, where the learner allows this app to read daily app time. */
        @JavascriptInterface
        fun limitOpenPermission() {
            runOnUiThread {
                try { startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                catch (e: Throwable) { try { startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e2: Throwable) { } }
            }
        }

        // ---- Focus allowlists (YouTube channels, websites) ----
        @JavascriptInterface
        fun allowStatus(): String = try { StudyAllow.status(applicationContext).toString() } catch (e: Throwable) { "{}" }

        @JavascriptInterface
        fun allowAddChannel(name: String): String =
            try { StudyAllow.addChannel(applicationContext, name) ?: "" } catch (e: Throwable) { "Could not add" }

        @JavascriptInterface
        fun allowDelChannel(key: String): String =
            try { StudyAllow.removeChannel(applicationContext, key) ?: "" } catch (e: Throwable) { "Could not remove" }

        @JavascriptInterface
        fun allowAddBlocked(name: String): String =
            try { StudyAllow.addBlocked(applicationContext, name) ?: "" } catch (e: Throwable) { "Could not add" }

        @JavascriptInterface
        fun allowDelBlocked(key: String): String =
            try { StudyAllow.removeBlocked(applicationContext, key) ?: "" } catch (e: Throwable) { "Could not remove" }

        /** "ok", "stale" (Focus is on but the blocking service stopped) or "off" (no Focus). */
        @JavascriptInterface
        fun focusHealth(): String = try { Heartbeat.health(applicationContext) } catch (e: Throwable) { "off" }

        @JavascriptInterface
        fun allowAddSite(site: String): String =
            try { StudyAllow.addSite(applicationContext, site) ?: "" } catch (e: Throwable) { "Could not add" }

        @JavascriptInterface
        fun allowDelSite(site: String): String =
            try { StudyAllow.removeSite(applicationContext, site) ?: "" } catch (e: Throwable) { "Could not remove" }

        @JavascriptInterface
        fun allowClear(what: String): String =
            try { StudyAllow.clear(applicationContext, what); "" } catch (e: Throwable) { "Could not clear" }
        /** WebView's own wake lock does not work here: keep the screen on with the window flag. */
        @JavascriptInterface fun keepAwake(on: Boolean) {
            runOnUiThread { try { if (on) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) } catch (e: Throwable) { } }
        }
        /** navigator.vibrate is blocked in the WebView without a tap: buzz from here. */
        @JavascriptInterface fun focusSfx(name: String) { FocusSfx.play(applicationContext, name) }
        /** Phase 3: a light tap on a button press (Settings > Chat > Touch feedback switches it off in the page). */
        @JavascriptInterface fun haptic() {
            runOnUiThread { try { window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP) } catch (e: Throwable) { } }
        }
        @JavascriptInterface fun focusBuzz() {
            try {
                val v = getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
                if (android.os.Build.VERSION.SDK_INT >= 26) v.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
                else @Suppress("DEPRECATION") v.vibrate(longArrayOf(0, 300, 150, 300), -1)
            } catch (e: Throwable) { }
        }
        @JavascriptInterface fun focusOpenSetting(which: String): String {
            runOnUiThread {
                try {
                    if (which == "dnd") startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    else if (which == "adm") openAdminSetup()
                    else startActivity(accessIntent())
                } catch (e: Throwable) { }
            }
            return "ok"
        }
        /** Opens the system list of device admin apps (where it is turned off before uninstalling). */
        @JavascriptInterface fun openAdminList(): String {
            runOnUiThread {
                try { startActivity(Intent().setClassName("com.android.settings", "com.android.settings.DeviceAdminSettings")) }
                catch (e: Throwable) { try { startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)) } catch (x: Throwable) { } }
            }
            return "ok"
        }
        @JavascriptInterface fun getGuard(): String = GoalGuard.status(applicationContext).toString()
        @JavascriptInterface fun setGuardMode(m: Int): String = GoalGuard.setMode(applicationContext, m) ?: "ok"
        @JavascriptInterface fun setGuardUnsure(on: Boolean): String { GoalGuard.setUnsureBad(applicationContext, on); return "ok" }
        /** "Useless minutes" lock rule: after [limit] minutes in a day not for the goal, lock for [minutes]. */
        @JavascriptInterface fun setLockWaste(limit: Int, minutes: Int): String {
            val e = StudyLock.setWaste(applicationContext, limit, minutes)
            if (e == null) askLockNotification()
            return e ?: "ok"
        }
        @JavascriptInterface fun getGate(): String = ChannelGate.status(applicationContext).toString()
        @JavascriptInterface fun setGate(on: Boolean): String = ChannelGate.setOn(applicationContext, on) ?: "ok"
        @JavascriptInterface fun gateMark(key: String, verdict: String): String = ChannelGate.mark(applicationContext, key, verdict) ?: "ok"
        @JavascriptInterface fun clearLock(part: String): String = StudyLock.clear(applicationContext, part) ?: "ok"
        @JavascriptInterface fun lockStopAsk(): String = StudyLock.stopAsk(applicationContext) ?: "ok"
        @JavascriptInterface fun lockStopCancel() { StudyLock.stopCancel(applicationContext) }
        @JavascriptInterface fun pauseLock(): String = StudyLock.pause(applicationContext) ?: "ok"
        /** The learner's own pause length, in seconds. */
        @JavascriptInterface fun pauseLockFor(seconds: Int): String = StudyLock.pause(applicationContext, seconds) ?: "ok"
        /** The learner's own "lock now" length, in seconds (days, hours, minutes and seconds added up by the page). */
        @JavascriptInterface fun setLockDurationSec(seconds: Int): String {
            val e = StudyLock.setDurationSeconds(applicationContext, seconds.toLong())
            if (e == null) askLockNotification()
            return e ?: "ok"
        }
        @JavascriptInterface fun setLockStrict(on: Boolean): String = StudyLock.setStrict(applicationContext, on) ?: "ok"
        /** "Lock these apps": the apps that can be picked, the saved rule, and saving it. */
        /** The apps whose sound is turned into notes. Empty list = every app that plays media (the old behaviour). */
        @JavascriptInterface fun getTrkApps(): String = try { store.trkApps } catch (e: Throwable) { "[]" }
        @JavascriptInterface fun setTrkApps(json: String): String = try { val a = JSONArray(json); store.trkApps = a.toString(); "ok" } catch (e: Throwable) { "bad" }
        @JavascriptInterface fun getInstalledApps(): String = try { AppLock.installed(applicationContext).toString() } catch (e: Throwable) { "[]" }
        @JavascriptInterface fun getAppIcons(): String = try { AppLock.icons(applicationContext).toString() } catch (e: Throwable) { "{}" }
        @JavascriptInterface fun getAppLock(): String = AppLock.status(applicationContext).toString()
        @JavascriptInterface fun setAppLock(json: String): String = AppLock.save(applicationContext, json) ?: "ok"
        /** Mindful Launch: the pause before chosen apps open. Counts stay on this phone. */
        @JavascriptInterface fun getMindful(): String = try { Mindful.status(applicationContext).toString() } catch (e: Throwable) { "{}" }
        @JavascriptInterface fun setMindful(json: String): String = Mindful.save(applicationContext, json) ?: "ok"
        /** Bedtime: sleep time, reminder, night lock of the chosen apps, wake alarm. See Bedtime.kt. */
        @JavascriptInterface fun getBedtime(): String = try { Bedtime.status(applicationContext).toString() } catch (e: Throwable) { "{}" }
        @JavascriptInterface fun setBedtime(json: String): String = Bedtime.save(applicationContext, json) ?: "ok"
        @JavascriptInterface fun bedtimeSkip(): String = Bedtime.skipTonight(applicationContext) ?: "ok"
        @JavascriptInterface fun bedtimeUnskip(): String = Bedtime.unskip(applicationContext) ?: "ok"

        /** Daily summary: time, options, the page's counts-only snapshot, and a "preview now" button. See DailySummary.kt. */
        @JavascriptInterface fun getDailySummary(): String = try { DailySummary.status(applicationContext).toString() } catch (e: Throwable) { "{}" }
        @JavascriptInterface fun getSummaryCounts(): String = try { DailySummary.counts(applicationContext).toString() } catch (e: Throwable) { "{}" }
        @JavascriptInterface fun setDailySummary(json: String): String {
            val r = DailySummary.save(applicationContext, json)
            val turnedOn = try { JSONObject(json).optBoolean("on") } catch (e: Throwable) { false }
            if (r == null && turnedOn && android.os.Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) runOnUiThread { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) }
            return r ?: "ok"
        }
        @JavascriptInterface fun setSummaryData(json: String) { DailySummary.setData(applicationContext, json); try { LvWidget.refresh(applicationContext) } catch (e: Throwable) { } }   // the widget shows today's focus minutes
        @JavascriptInterface fun dailySummaryNow(): String = DailySummary.preview(applicationContext) ?: "ok"
        @JavascriptInterface fun appLockStopAsk(): String = AppLock.requestStop(applicationContext) ?: "ok"
        @JavascriptInterface fun appLockStopConfirm(): String = AppLock.confirmStop(applicationContext) ?: "ok"
        @JavascriptInterface fun appLockStopCancel() { AppLock.cancelStop(applicationContext) }
        private fun askLockNotification() {
            if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread { try { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) } catch (e: Exception) { } }
            }
        }
        @JavascriptInterface fun clearReelLog() = RLog.clear()
        @JavascriptInterface fun copyText(t: String) { runOnUiThread { (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("LearnVault", t)) } }

        /** Audio tracking. Gives "ok" (consent screen is coming), "old" (needs Android 10+), "model" (speech model missing). */
        @JavascriptInterface fun startTracking(): String {
            if (Build.VERSION.SDK_INT < 29) return "old"
            if (Models.existing(applicationContext, store.speechLang) == null) {
                if (Models.bundled(applicationContext, store.speechLang)) { try { Models.ensure(applicationContext, store.speechLang) { _, _, _ -> } } catch (e: Throwable) { return "model" } }
                else return "model"
            }
            if (!canOverlay() && !store.ovSkip) return "overlay"      // the page shows the "Display over other apps" screen
            runOnUiThread {
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) askProjection()
                else micPermTrack.launch(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            return "ok"
        }
        /** Floating panel: permission, settings page, and the videos / reels choice shared with the home sheet. */
        @JavascriptInterface fun canOverlay(): Boolean = this@MainActivity.canOverlay()
        @JavascriptInterface fun openOverlaySettings() { runOnUiThread { waitingOverlay = true; this@MainActivity.openOverlaySettings() } }
        @JavascriptInterface fun skipOverlay() { store.ovSkip = true }
        @JavascriptInterface fun trackChoice(): String = JSONObject().put("v", if (store.trkVideos) 1 else 0).put("r", if (store.trkReels) 1 else 0).toString()
        @JavascriptInterface fun setTrackChoice(v: Boolean, r: Boolean) { if (v || r) { store.trkVideos = v; store.trkReels = r } }
        @JavascriptInterface fun stopTracking() { startService(Intent(applicationContext, CaptureService::class.java).setAction("STOP")) }
        // ---------- home-screen widget teaching ----------
        @JavascriptInterface fun widgetState(): String = widgetJson()

        /** Asks the system to show its own "Add widget?" box. Gives false at once when this phone cannot do that (Android 7, 8 without launcher support). */
        @JavascriptInterface fun addWidget(): Boolean {
            if (Build.VERSION.SDK_INT < 26) return false
            runOnUiThread {
                try {
                    val am = android.appwidget.AppWidgetManager.getInstance(this@MainActivity)
                    if (am.isRequestPinAppWidgetSupported()) {
                        am.requestPinAppWidget(android.content.ComponentName(this@MainActivity, LvWidget::class.java), null, null)
                    }
                } catch (e: Throwable) { }
            }
            return try { android.appwidget.AppWidgetManager.getInstance(this@MainActivity).isRequestPinAppWidgetSupported() } catch (e: Throwable) { false }
        }

        /** The learner closed the card with the small x. */
        @JavascriptInterface fun widgetDismiss() { store.widgetDismissed = store.widgetDismissed + 1 }

        @JavascriptInterface fun trackState(): String = Tracker.stateJson()
        /** Reel counter (Accessibility Service): is it switched on in the phone settings, and open that screen. */
        /** Called by "Get started": all the normal permissions at once, the phone's own prompts one after the other. Accessibility is never touched here. */
        @JavascriptInterface fun askPerms() { runOnUiThread { try { requestAllPermissionsFromPage() } catch (e: Throwable) { } } }
        @JavascriptInterface fun reelWatchOn(): Boolean = StudyLock.isAccessibilityOn(applicationContext)
        @JavascriptInterface fun openAccessibility() { runOnUiThread { askAccessibility() } }
        @JavascriptInterface fun hasModel(): Boolean = Models.ready(applicationContext, store.speechLang)
        @JavascriptInterface fun speechLang(): String = store.speechLang
        @JavascriptInterface fun setSpeechLang(l: String) { store.speechLang = Models.code(l) }
        /** The language codes that have an offline speech model, so the page knows which notes languages can get one. */
        @JavascriptInterface fun speechLangs(): String = Models.SPECS.keys.joinToString(",")

        /** Ready or not, how much space it takes, and whether the "Wi-Fi only" setting allows a download right now. */
        @JavascriptInterface fun modelInfo(): String {
            val lang = store.speechLang
            val dir = Models.existing(applicationContext, lang)
            return JSONObject()
                .put("lang", lang)
                .put("label", Models.spec(lang).label)
                .put("ready", dir != null)
                .put("bundled", Models.bundled(applicationContext, lang))
                .put("bytes", if (dir != null) Models.bytes(dir) else 0L)
                .put("part", Models.partBytes(applicationContext, lang))
                .put("expectedMB", Models.expectedMB(lang))
                .put("wifiOnly", store.wifiOnly)
                .put("onWifi", onWifi())
                .toString()
        }

        @JavascriptInterface fun downloadModel() {
            val lang = store.speechLang
            if (!networkOk()) {
                js("window.lvModelDone&&lvModelDone(false,'Wi-Fi only is on. Connect to Wi-Fi or turn it off in Settings.')")
                return
            }
            Thread {
                try {
                    Models.ensure(applicationContext, lang) { p, done, total ->
                        js("window.lvModelProgress&&lvModelProgress($p,$done,$total)")
                    }
                    js("window.lvModelDone&&lvModelDone(true,'')")
                } catch (e: Throwable) {
                    js("window.lvModelDone&&lvModelDone(false," + JSONObject.quote(e.message ?: "download failed") + ")")
                }
            }.start()
        }

        /** Deletes the chosen language's offline model. It can be downloaded again. */
        @JavascriptInterface fun deleteModel(): Boolean =
            try { Models.delete(applicationContext, store.speechLang) } catch (e: Throwable) { false }

        @JavascriptInterface fun setClass(id: String, cls: Int) = store.setClass(id, cls)
        @JavascriptInterface fun deleteItem(id: String) = store.delete(id)
        @JavascriptInterface fun wipe() = store.clear()
        @JavascriptInterface fun clearShots() = store.clearShots()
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
            val changed = store.lang != lang
            store.goal = goal; store.lang = lang; store.wifiOnly = wifi
            if (changed) { try { LvWidget.refresh(applicationContext) } catch (e: Throwable) { } }   // the widget words follow the chosen language at once
        }

        @JavascriptInterface fun pageReady() { runOnUiThread { hideCover() } }
        @JavascriptInterface fun setBar(theme: String) { runOnUiThread { applyBar(theme) } }

        /** Folder, tags and favourite of one counted item. */
        @JavascriptInterface fun setMeta(id: String, json: String) {
            try {
                val j = JSONObject(json)
                val f = JSONObject()
                for (k in listOf("folder", "tags", "fav", "q", "pinned")) if (j.has(k)) f.put(k, j.get(k))
                store.update(id, f)
            } catch (e: Exception) { }
        }


        // ---------- live talk, photos, note editing ----------

        /** Starts the voice talk. page sends {digest, current}. Returns ok | nokey | wifi. */
        @JavascriptInterface fun liveStart(ctxJson: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            liveCtx = ctxJson
            val bubble = false      // v4.109: started inside the app = no floating circle. It appears only when the learner leaves the app (see onStop)
            runOnUiThread {
                val mic = ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (bubble) { if (mic) startBubble() else bubbleMicPerm.launch(Manifest.permission.RECORD_AUDIO) }
                else if (mic) beginLive()
                else liveMicPerm.launch(Manifest.permission.RECORD_AUDIO)
            }
            return if (bubble) "bubble" else "ok"
        }
        @JavascriptInterface fun liveStop() { runOnUiThread { stopLive() } }
        /** Is the floating Saathi talk on right now? */
        @JavascriptInterface fun bubbleRunning(): Boolean = AskBubbleService.running
        /** Stop button in the chat: ends the floating talk (and with it the camera and the screen share). */
        @JavascriptInterface fun bubbleStop() { runOnUiThread { try { startService(Intent(applicationContext, AskBubbleService::class.java).setAction(AskBubbleService.ACTION_CLOSE)) } catch (_: Throwable) { } } }
        /** Gives picked files to the live talk (pictures, PDF pages, text). Returns how many it could hand over. */
        @JavascriptInterface fun bubbleSend(idsJson: String): Int {
            val ids = ArrayList<String>(); try { val a = JSONArray(idsJson); for (i in 0 until a.length()) ids.add(a.optString(i)) } catch (_: Exception) { }
            return FileStash.toLive(applicationContext, AskBubbleService.liveRef ?: live, ids)
        }
        /** The paper-clip: choose any files. Result: lvFilesPicked(json). */
        @JavascriptInterface fun pickFiles() { runOnUiThread { try { filePicker.launch(arrayOf("*/*")) } catch (e: Exception) { js("window.lvFilesPicked&&lvFilesPicked('[]');toast('No file picker found')") } } }
        @JavascriptInterface fun dropFiles(idsJson: String) { try { val a = JSONArray(idsJson); val l = ArrayList<String>(); for (i in 0 until a.length()) l.add(a.optString(i)); FileStash.drop(l) } catch (_: Exception) { } }
        /** Claude connector: save + test the learner's own Anthropic key. Result: lvClaudeChecked(ok, message). */
        @JavascriptInterface fun claudeConnect(key: String) {
            io.execute { val r = Connectors.checkClaude(applicationContext, key); js("window.lvClaudeChecked&&lvClaudeChecked(" + (r == "ok") + "," + JSONObject.quote(r) + ")") }
        }
        @JavascriptInterface fun claudeConnected(): Boolean = Connectors.claudeConnected(applicationContext)
        @JavascriptInterface fun claudeDisconnect() { Connectors.setClaudeKey(applicationContext, "") }
        @JavascriptInterface fun askMemoryF(qid: String, question: String, context: String, history: String, memory: String, idsJson: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            val ids = ArrayList<String>(); try { val a = JSONArray(idsJson); for (i in 0 until a.length()) ids.add(a.optString(i)) } catch (_: Exception) { }
            val (files, why) = FileStash.parts(ids)
            if (files == null) return "toobig"
            io.execute {
                try {
                    val r = Ai.ask(store.key, store.goal, store.mode, question, context, history, memory, files)
                    val d = r.data
                    if (d != null) js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + "," + JSONObject.quote(d.toString()) + ",'')")
                    else js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + ",''," + JSONObject.quote(r.error ?: "error") + ")")
                } catch (e: Throwable) { js("window.lvAskDone&&lvAskDone(" + JSONObject.quote(qid) + ",'','error')") }
            }
            return "ok"
        }
        /** Phase 2: the page calls this when the Talk screen appears, so DNS + TLS are ready before the tap. */
        @JavascriptInterface fun liveWarm() { if (store.key.isNotBlank() && networkOk()) LiveSession.warm(store.key) }
        /** Phase 2: the last 10 connect times in ms, comma separated (Developer page). */
        @JavascriptInterface fun liveTimes(): String = LiveSession.lastTimes(applicationContext)

        // ---------- notes written on the phone ("On my phone") ----------
        @JavascriptInterface fun localInfo(): String = LocalLlm.info(applicationContext).put("engine", getSharedPreferences("lv_native", MODE_PRIVATE).getString("engine", "cloud")).toString()
        @JavascriptInterface fun localDownload(): String {
            if (!LocalLlm.supported(applicationContext)) return "ram"
            if (!networkOk()) return "wifi"
            LocalLlm.download(applicationContext); return "ok"
        }
        @JavascriptInterface fun localRemove(): String { LocalLlm.remove(applicationContext); applyEngine(); return "ok" }
        @JavascriptInterface fun setEngine(e: String): String {
            val v = if (e == "local") "local" else "cloud"
            if (v == "local" && !LocalLlm.ready(applicationContext)) return "nomodel"
            getSharedPreferences("lv_native", MODE_PRIVATE).edit().putString("engine", v).apply(); applyEngine(); return "ok"
        }

        /** A ready-made short lesson becomes the learner's first real note (needs the AI key and internet like any note). */
        @JavascriptInterface fun addSample(title: String, text: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            return addText(text, title)
        }

        /** Gets the real captions of a YouTube link and keeps them as the item's transcript. Result: lvTrDone(id, ok). */
        @JavascriptInterface fun fetchTranscript(id: String): String {
            val x = store.get(id) ?: return "none"
            val u = Ai.ytWatchUrl(x.optString("url")) ?: return "nourl"
            if (!networkOk()) return "wifi"
            Thread {
                val r = try { Ai.youtubeText(x.optString("url")) } catch (e: Exception) { null }
                val ok = r != null && r.first == "transcript" && r.second.length >= 20
                if (ok) store.update(id, JSONObject().put("tx", r!!.second.take(24000)))
                js("window.lvTrDone&&lvTrDone(" + JSONObject.quote(id) + "," + ok + ")")
            }.start()
            return "ok"
        }
        @JavascriptInterface fun liveText(t: String) { val b = AskBubbleService.inst; if (AskBubbleService.running && b != null) b.typed(t) else live?.sendText(t) }
        /** "cam" or "screen": starts the floating talk if needed, then opens the live camera / screen share. */
        @JavascriptInterface fun bubbleFeature(kind: String) {
            runOnUiThread {
                val b = AskBubbleService.inst
                if (AskBubbleService.running && b != null) b.feature(kind)
                else { AskBubbleService.pending = kind; if (this@MainActivity.canOverlay()) { if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startBubble() else bubbleMicPerm.launch(Manifest.permission.RECORD_AUDIO) } else openOverlaySettings() }
            }
        }
        @JavascriptInterface fun liveMute(m: Boolean) { live?.muted = m }
        @JavascriptInterface fun liveInterrupt() { live?.interruptSpeech() }
        @JavascriptInterface fun liveToolResult(id: String, name: String, json: String) {
            val r = try { JSONObject(json) } catch (e: Exception) { JSONObject().put("result", json) }
            val fromBubble = id == bubbleToolId && id.isNotEmpty()
            (if (fromBubble) AskBubbleService.liveRef else live)?.sendToolResult(id, name, r)
            if (fromBubble) {
                bubbleToolId = ""
                // go back to the app the learner was in, unless the result is something to look at (a note or a file)
                if (name != "make_pdf" && name != "open_note") web.postDelayed({ try { moveTaskToBack(true) } catch (_: Exception) { } }, 400)
            }
        }

        // ---------- PDF reader ----------
        @JavascriptInterface fun pickPdf() {
            runOnUiThread { try { pdfPicker.launch("application/pdf") } catch (e: Exception) { js("window.lvPdfFail&&lvPdfFail('No file picker found')") } }
        }

        /** Draws the first pages as pictures. Result comes back through lvPdfPages(json, totalPages). */
        @JavascriptInterface fun pdfReaderPages(max: Int) {
            val f = pdfFile ?: return
            io.execute {
                try {
                    val pfd = android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                    val r = android.graphics.pdf.PdfRenderer(pfd)
                    val arr = JSONArray()
                    val total = r.pageCount
                    for (p in 0 until minOf(total, max.coerceIn(1, 8))) {
                        val page = r.openPage(p)
                        val w = 760
                        val h = (w.toFloat() * page.height / page.width).toInt().coerceAtLeast(1)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        page.close()
                        val bo = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, 66, bo)
                        bmp.recycle()
                        arr.put("data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP))
                    }
                    r.close(); pfd.close()
                    js("window.lvPdfPages&&lvPdfPages(" + JSONObject.quote(arr.toString()) + "," + total + ")")
                } catch (e: Exception) { js("window.lvPdfPages&&lvPdfPages('[]',0)") }
            }
        }

        /** Ask about the open PDF. Gives "ok" now; the answer arrives through lvPdfAnswer(text, error). */
        @JavascriptInterface fun pdfAsk(q: String, history: String): String {
            if (store.key.isBlank()) return "nokey"
            if (pdfB64.isBlank()) return "nopdf"
            if (!networkOk()) return "wifi"
            io.execute {
                val r = Ai.askPdf(store.key, store.goal, store.lang, q.take(1500), history.take(4000), pdfB64)
                val a = r.data?.optString("answer").orEmpty()
                if (a.isNotBlank()) js("window.lvPdfAnswer&&lvPdfAnswer(" + JSONObject.quote(a) + ",'')")
                else js("window.lvPdfAnswer&&lvPdfAnswer(''," + JSONObject.quote(r.error ?: "error") + ")")
            }
            return "ok"
        }

        /** Turns the open PDF into a note. Result arrives through lvPdfNote(json, error). */
        @JavascriptInterface fun pdfNote(): String {
            if (store.key.isBlank()) return "nokey"
            if (pdfB64.isBlank()) return "nopdf"
            if (!networkOk()) return "wifi"
            io.execute {
                val r = Ai.notePdf(store.key, store.goal, store.lang, pdfB64)
                val d = r.data
                if (d != null && d.optString("summary").isNotBlank()) js("window.lvPdfNote&&lvPdfNote(" + JSONObject.quote(d.toString()) + ",'')")
                else js("window.lvPdfNote&&lvPdfNote(''," + JSONObject.quote(r.error ?: "error") + ")")
            }
            return "ok"
        }

        /** mode: "live" (send to the talk) or "note" (turn into a note). */
        @JavascriptInterface fun pickImage(mode: String) {
            runOnUiThread { imgMode = mode; pickingImage = true; imgPick.launch("image/*") }
        }
        @JavascriptInterface fun takePhoto(mode: String) {
            runOnUiThread {
                imgMode = mode
                pickingImage = true
                try {
                    val dir = File(cacheDir, "shots")
                    dir.mkdirs()
                    val f = File.createTempFile("shot", ".jpg", dir)
                    val u = FileProvider.getUriForFile(this@MainActivity, "$packageName.files", f)
                    camUri = u
                    camShot.launch(u)
                } catch (e: Exception) {
                    pickingImage = false
                    js("window.lvImgFail&&lvImgFail('Camera could not open')")
                }
            }
        }

        /** Rewrites a note as the learner asks (shorter, simpler, translate...). The page gets lvEditDone(reqId, json, error). */
        @JavascriptInterface fun editNote(reqId: String, json: String, instruction: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            io.execute {
                val note = try { JSONObject(json) } catch (e: Exception) { JSONObject() }
                val r = Ai.editNote(store.key, store.lang, note, instruction)
                val d = r.data
                if (d != null) js("window.lvEditDone&&lvEditDone(" + q(reqId) + "," + q(d.toString()) + ",'')")
                else js("window.lvEditDone&&lvEditDone(" + q(reqId) + ",''," + q(r.error ?: "format") + ")")
            }
            return "ok"
        }

        /** "Ask this note": the answer comes back as lvAskNoteDone(reqId, answer, error). */
        @JavascriptInterface fun askNote(reqId: String, id: String, question: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            io.execute {
                val x = store.get(id)
                if (x == null) { js("window.lvAskNoteDone&&lvAskNoteDone(" + q(reqId) + ",''," + q("missing") + ")"); return@execute }
                val r = Ai.askNote(store.key, store.lang, x.optString("title"), x.optString("summary"), x.optString("tx"), question)
                val d = r.data
                if (d != null && d.optString("answer").isNotBlank()) js("window.lvAskNoteDone&&lvAskNoteDone(" + q(reqId) + "," + q(d.optString("answer")) + ",'')")
                else js("window.lvAskNoteDone&&lvAskNoteDone(" + q(reqId) + ",''," + q(r.error ?: "format") + ")")
            }
            return "ok"
        }

        /** "Make a skill" from a note: the result comes back as lvSkillDone(reqId, name, description, body, error). */
        @JavascriptInterface fun makeSkill(reqId: String, id: String): String {
            if (store.key.isBlank()) return "nokey"
            if (!networkOk()) return "wifi"
            io.execute {
                val x = store.get(id)
                if (x == null) { js("window.lvSkillDone&&lvSkillDone(" + q(reqId) + ",'','','',"  + q("missing") + ")"); return@execute }
                val pts = x.optJSONArray("points")
                val ptxt = if (pts == null) "" else (0 until pts.length()).joinToString("\n") { "- " + pts.optString(it) }
                val r = Ai.makeSkill(store.key, store.lang, x.optString("title"), x.optString("summary"), ptxt, x.optString("tx"))
                val d = r.data
                if (d != null && d.optString("body").isNotBlank())
                    js("window.lvSkillDone&&lvSkillDone(" + q(reqId) + "," + q(d.optString("name")) + "," + q(d.optString("description")) + "," + q(d.optString("body")) + ",'')")
                else js("window.lvSkillDone&&lvSkillDone(" + q(reqId) + ",'','','',"  + q(r.error ?: "format") + ")")
            }
            return "ok"
        }

        @JavascriptInterface fun setReelLimit(n: Int) { store.reelLimit = n.coerceIn(0, 500) }

        /** The learner's (or the voice helper's) own edits of a video note. */
        @JavascriptInterface fun setFields(id: String, json: String) {
            try {
                val j = JSONObject(json)
                val f = JSONObject()
                for (k in listOf("title", "summary", "points", "terms", "why", "tags", "pinned")) if (j.has(k)) f.put(k, if (k == "terms" && j.optJSONArray(k) != null) cleanTerms(j.optJSONArray(k)!!) else j.get(k))
                f.put("ai", 1).put("aiErr", 0).put("edited", 1)
                store.update(id, f)
            } catch (e: Exception) { }
        }

        @JavascriptInterface fun setVoice(v: String) { if (v.isNotBlank()) store.voice = v }

        /** Settings -> Saathi voice: say [text] in [voice], tell the page how loud it is every 50 ms (it draws the moving bars). */
        @JavascriptInterface fun previewVoice(voice: String, text: String) {
            val tok = ++pvToken
            Thread {
                try {
                    val dir = File(cacheDir, "voices"); dir.mkdirs()
                    val f = File(dir, voice.filter { it.isLetterOrDigit() } + "_" + Integer.toHexString(text.hashCode()) + ".pcm")
                    var pcm: ByteArray? = if (f.exists() && f.length() > 4000) f.readBytes() else null    // heard once = works offline next time
                    if (pcm == null) {
                        val key = store.key
                        if (key.isBlank()) { js("window.lvVoicePv&&lvVoicePv('err','key0')"); return@Thread }
                        pcm = Ai.tts(key, voice, text)
                        if (pcm == null || pcm.size < 4000) { js("window.lvVoicePv&&lvVoicePv('err'," + JSONObject.quote(Ai.ttsError) + ")"); return@Thread }
                        f.writeBytes(pcm)
                    }
                    if (tok == pvToken) playPreview(pcm, tok)
                } catch (e: Exception) { js("window.lvVoicePv&&lvVoicePv('err','x')") }
            }.start()
        }
        @JavascriptInterface fun stopPreview() { pvToken++ }

        /** "Write summary again" for one item. */
        @JavascriptInterface fun reanalyze(id: String, lang: String) {
            store.update(id, JSONObject().put("ai", 0).put("aiErr", 0).put("olang", lang))
            io.execute { enrich(id) }
        }

        /** Builds PDF / Markdown / HTML / text from the model the page sends, then opens the share sheet. */
        @JavascriptInterface fun pdfPages(path: String): Int = pdfPageCount(path)

        /** One page of a PDF as a JPEG data URL (white background), [w] pixels wide. Empty text if it cannot be drawn. */
        @JavascriptInterface fun pdfPage(path: String, i: Int, w: Int): String {
            var pfd: android.os.ParcelFileDescriptor? = null
            var r: android.graphics.pdf.PdfRenderer? = null
            try {
                pfd = android.os.ParcelFileDescriptor.open(File(path), android.os.ParcelFileDescriptor.MODE_READ_ONLY)
                r = android.graphics.pdf.PdfRenderer(pfd)
                if (i < 0 || i >= r.pageCount) return ""
                val pg = r.openPage(i)
                try {
                    val ww = w.coerceIn(300, 2400)
                    val hh = (ww.toFloat() * pg.height / pg.width).toInt()
                    val bmp = Bitmap.createBitmap(ww, hh, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    pg.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val bo = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 88, bo)
                    bmp.recycle()
                    return "data:image/jpeg;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP)
                } finally { pg.close() }
            } catch (e: Throwable) { return "" }
            finally { try { r?.close() } catch (e: Throwable) { }; try { pfd?.close() } catch (e: Throwable) { } }
        }

        /** mode "share" = share sheet, "view" = open in another app. */
        @JavascriptInterface fun fileAction(path: String, mime: String, mode: String): Boolean {
            return try {
                val f = File(path)
                if (!f.exists()) return false
                val uri = FileProvider.getUriForFile(applicationContext, applicationContext.packageName + ".files", f)
                val i = if (mode == "view") Intent(Intent.ACTION_VIEW).apply { setDataAndType(uri, mime); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                        else Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = mime; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }, "LearnVault").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runOnUiThread { try { startActivity(i) } catch (e: Exception) { js("toast(" + JSONObject.quote("No app found to open this file") + ")") } }
                true
            } catch (e: Exception) { false }
        }

        /** Daily automatic save: makes the file quietly (no viewer) and puts it in Downloads/LearnVault. Returns ok, perm (asked for storage permission, try again next time) or fail. */
        @JavascriptInterface fun exportAuto(fmt: String, json: String): String {
            if (Build.VERSION.SDK_INT < 29 && ContextCompat.checkSelfPermission(applicationContext, "android.permission.WRITE_EXTERNAL_STORAGE") != PackageManager.PERMISSION_GRANTED) {
                runOnUiThread { try { androidx.core.app.ActivityCompat.requestPermissions(this@MainActivity, arrayOf("android.permission.WRITE_EXTERNAL_STORAGE"), 77) } catch (e: Exception) { } }
                return "perm"
            }
            Thread {
                try {
                    val res = Exporter.export(applicationContext, fmt, JSONObject(json), true)
                    js("window.lvAutoSaved&&lvAutoSaved(" + JSONObject.quote(res.file.name) + ")")
                } catch (e: Throwable) { }
            }.start()
            return "ok"
        }

        /** Saves edited text (Markdown / HTML / text file made by LearnVault) back to the same file. */
        @JavascriptInterface fun saveText(path: String, text: String): Boolean {
            return try {
                val f = File(path).canonicalFile
                val okDir = listOf(applicationContext.cacheDir, applicationContext.filesDir).any { f.path.startsWith(it.canonicalPath + File.separator) }
                if (!okDir || !f.exists()) false else { f.writeText(text); true }
            } catch (e: Throwable) { false }
        }

        @JavascriptInterface fun exportDoc(fmt: String, json: String) {
            Thread {
                try {
                    val res = Exporter.export(applicationContext, fmt, JSONObject(json))
                    runOnUiThread {
                        if (res.file.name.endsWith(".pdf")) {
                            // a PDF opens inside LearnVault (viewer page); sharing is a button there
                            js("lvPdfOpen(" + JSONObject.quote(res.file.absolutePath) + "," + JSONObject.quote(res.file.name) + "," + JSONObject.quote(res.mime) + "," + JSONObject.quote(res.msg) + ")")
                        } else {
                            // Markdown / HTML / text also open inside LearnVault; sharing is a button there
                            val txt = try { res.file.readText().take(400000) } catch (e: Exception) { "" }
                            if (txt.isNotBlank()) {
                                js("lvTextOpen(" + q(res.file.absolutePath) + "," + q(res.file.name) + "," + q(res.mime) + "," + q(txt) + "," + q(res.msg) + ")")
                            } else {
                                try {
                                    startActivity(Intent.createChooser(res.share, "LearnVault").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                } catch (e: Exception) { }
                                js("lvRefresh(" + JSONObject.quote(res.msg) + ")")
                            }
                        }
                    }
                } catch (e: Exception) {
                    js("lvRefresh(" + JSONObject.quote("Export failed: " + (e.message ?: "error")) + ")")
                }
            }.start()
        }

        /** "Remind me": a notification about this note at [at] (milliseconds, sent as text). */
        @JavascriptInterface fun remindNote(id: String, title: String, at: String) {
            try { NoteRemind.set(applicationContext, id, title, at.toLong()) } catch (e: Exception) { }
        }

        @JavascriptInterface fun openUrl(url: String) {
            try {
                val u = Uri.parse(url)
                if (u.scheme == "http" || u.scheme == "https") startActivity(Intent(Intent.ACTION_VIEW, u))
            } catch (e: Exception) { }
        }
    }
}

/** Every word in a note's "terms" list must have a word and a meaning, so the PDF never prints "undefined". */
fun cleanTerms(src: org.json.JSONArray): org.json.JSONArray {
    val out = org.json.JSONArray()
    for (i in 0 until src.length()) {
        val x = src.opt(i)
        var w = ""; var m = ""
        if (x is JSONObject) {
            w = x.optString("w").ifBlank { x.optString("term").ifBlank { x.optString("word") } }.trim()
            m = x.optString("m").ifBlank { x.optString("meaning").ifBlank { x.optString("definition") } }.trim()
        } else if (x is String) w = x.trim()
        if (w.isEmpty() || w == "null" || w == "undefined") continue
        if (m == "null" || m == "undefined") m = ""
        out.put(JSONObject().put("w", w).put("m", m))
    }
    return out
}
