package app.learnvault

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.view.animation.LinearInterpolator
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Outline
import android.media.projection.MediaProjectionManager
import android.text.InputType
import android.view.ViewOutlineProvider
import android.view.TextureView
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/**
 * "Saathi" floating on the side of the screen: talk with Gemini Live while another app is open.
 * Started from the widget's Ask button (through AskStartActivity). The flower icon rises from the bottom of the screen to the
 * right edge. Tap it: Mute / Close appear. Drag it up or down. It stops only when the learner closes it.
 */
class AskBubbleService : Service() {
    companion object {
        const val ACTION_CLOSE = "app.learnvault.ASK_CLOSE"
        @Volatile var running = false
        /** The open talk, so the app page can hand a tool result back to it. */
        @Volatile var liveRef: LiveSession? = null
        /** The running service, so the app page can type to it or switch the camera / screen share on. */
        @Volatile var inst: AskBubbleService? = null
        /** True once this talk has opened the screen-share popup (the gate in P8Tools asks once, then lets drawing through). */
        @Volatile var shareAsked = false
        /** True once the AI was told to ask the learner for permission to see the screen (it asks once per talk). */
        @Volatile var consentAsked = false
        fun isSharing(): Boolean = inst?.screenFeed != null
        /** For the start_screen_share tool: opens Android's own permission popup. Nothing is seen until the learner allows it. */
        fun askScreenShare(): org.json.JSONObject {
            val s = inst ?: return org.json.JSONObject().put("ok", false).put("error", "Screen share works from the floating orb. Ask the learner to tap plus, then Share screen.")
            if (s.screenFeed != null) return org.json.JSONObject().put("ok", true).put("state", "already sharing")
            shareAsked = true
            s.feature("screen")
            return org.json.JSONObject().put("ok", true).put("state", "popup opened, not sharing yet").put("next", "Say one short line: tap Start now. Then wait for the message that sharing has started.")
        }
        /** A feature the learner asked for before the talk was connected: "cam" or "screen". Started as soon as it is live. */
        @Volatile var pending = ""
        /** v4.118: true while the learner is inside the LearnVault app. The floating circle and its bars stay hidden then and appear by themselves the moment the app is left. */
        @Volatile var appFront = false
        fun setFront(front: Boolean) { appFront = front; try { inst?.let { s -> s.main.post { s.applyFront() } } } catch (_: Throwable) { } }
        const val ACTION_TOOL = "app.learnvault.BUBBLE_TOOL"
        /** Sent by AskStartActivity after the learner allowed the camera / the screen capture. */
        const val ACTION_CAM = "app.learnvault.ASK_CAM"
        const val ACTION_SCREEN = "app.learnvault.ASK_SCREEN"
        private const val CH = "lv_ask"
        private const val NID = 4412
    }

    private val main = Handler(Looper.getMainLooper())

    // ---- saved chat: what is said to the floating Saathi is kept, and the app shows the same chat ----
    private var chatId = ""
    private val chatMsgs = ArrayList<Pair<String, String>>()
    private val userBuf = StringBuilder()
    private val modelBuf = StringBuilder()
    private fun chatSnapshot(): List<Pair<String, String>> {
        val l = ArrayList(chatMsgs)
        if (userBuf.isNotBlank()) l.add("u" to userBuf.toString().trim())
        if (modelBuf.isNotBlank()) l.add("m" to modelBuf.toString().trim())
        return l
    }
    private fun chatPersist(live: Boolean = true) {
        if (chatId.isEmpty()) return
        try { BubbleChats.save(applicationContext, chatId, chatSnapshot(), live) } catch (_: Throwable) { }
    }
    private fun chatUser(t: String) {
        if (modelBuf.isNotBlank()) { chatMsgs.add("m" to modelBuf.toString().trim()); modelBuf.setLength(0) }
        userBuf.append(t); chatPersist()
    }
    private fun chatModel(t: String) {
        if (userBuf.isNotBlank()) { chatMsgs.add("u" to userBuf.toString().trim()); userBuf.setLength(0) }
        modelBuf.append(t); chatPersist()
    }
    private fun chatEnd() {
        if (userBuf.isNotBlank()) chatMsgs.add("u" to userBuf.toString().trim())
        if (modelBuf.isNotBlank()) chatMsgs.add("m" to modelBuf.toString().trim())
        userBuf.setLength(0); modelBuf.setLength(0); chatPersist()
    }
    private fun chatClose() {
        if (chatId.isEmpty()) return
        chatEnd()
        try { BubbleChats.finish(applicationContext, chatId) } catch (_: Throwable) { }
        chatId = ""
    }

    private var wm: WindowManager? = null
    private var density = 1f
    private var screenW = 0
    private var screenH = 0
    private var bubble: FrameLayout? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var glow: GlowView? = null
    private var orb: OrbView? = null
    private var rim: RingView? = null
    private var ripple: RippleView? = null
    private var front: GlowView? = null
    private var tm = 0f
    private var br = 0f
    private var lastNs = 0L
    private var label: TextView? = null
    private var frames: ValueAnimator? = null
    private var phase = "listening"      // listening | thinking | speaking
    private var lvl = 0f
    private val bw get() = dp(100)
    private var web: WebView? = null
    private var webOk = false
    private var lastLvlPush = 0L
    private var disc: FrameLayout? = null
    private var opts: LinearLayout? = null
    private var muteBtn: TextView? = null
    private var live: LiveSession? = null
    // v4.159: what the learner said while asking, and the timer that hands it to SceneDirector once they pause
    private val sceneBuf = StringBuilder()
    private val sceneRun = Runnable {
        val q = sceneBuf.toString().trim(); sceneBuf.setLength(0)
        if (q.isNotBlank() && !closing) { val st = Store(applicationContext); SceneDirector.start(applicationContext, st.key, st.lang, st.voice, q, live) }
    }
    private var closing = false
    private var state = "connecting"
    private var greeted = false
    private var explainBtn: View? = null
    private var explainLp: WindowManager.LayoutParams? = null

    private fun dp(v: Int) = (v * density + 0.5f).toInt()
    private fun type(): Int = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
    private fun flags() = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == ACTION_CLOSE) { shutdown(); return START_NOT_STICKY }
        if (i?.action == ACTION_CAM || i?.action == ACTION_SCREEN) {
            // these arrive through startForegroundService: Android wants startForeground at once, so the notification is shown again first
            try { startFg() } catch (_: Throwable) { }
            if (!running) { shutdown(); return START_NOT_STICKY }
            if (i.action == ACTION_CAM) startCamera(true)
            else { val d: Intent? = if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra("data", Intent::class.java) else @Suppress("DEPRECATION") i.getParcelableExtra("data"); startScreen(i.getIntExtra("code", 0), d) }
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        val store = Store(applicationContext)
        try { startFg() } catch (e: Throwable) {
            Toast.makeText(applicationContext, "Android would not start the voice service: " + (e.message ?: "error"), Toast.LENGTH_LONG).show()
            shutdown(); return START_NOT_STICKY
        }
        if (store.key.isBlank() || (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this))) { shutdown(); return START_NOT_STICKY }
        running = true
        shareAsked = false
        consentAsked = false
        inst = this
        chatId = BubbleChats.newId(); chatMsgs.clear(); userBuf.setLength(0); modelBuf.setLength(0)
        density = resources.displayMetrics.density
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val m = DisplayMetrics()
        @Suppress("DEPRECATION") wm?.defaultDisplay?.getMetrics(m)
        screenW = m.widthPixels
        screenH = m.heightPixels
        attachBubble()
        startLive(store)
        return START_NOT_STICKY
    }

    /** Text typed in the app chat while the talk is on: goes to Saathi and is kept in the same chat. */
    fun typed(t: String) { main.post { if (state == "live") { chatUser(t); try { live?.sendText(t) } catch (_: Exception) { }; setPhase("thinking") } } }

    /** "cam" or "screen" from the + menu of the chat. */
    fun feature(kind: String) { main.post { if (state != "live") { pending = kind } else if (kind == "cam") { if (camCard == null) startCamera(false) } else if (kind == "screen") { if (screenFeed == null) toggleScreen() } } }

    private fun startFg() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "${Ai.NAME} voice", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 7, Intent(this, AskBubbleService::class.java).setAction(ACTION_CLOSE),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0))
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH) else @Suppress("DEPRECATION") Notification.Builder(this)
        b.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("${Ai.NAME} is on").setContentText(if (screenFeed != null) "Sharing your screen. Tap here to stop" else if (camFeed != null) "Camera is on. Tap here to stop" else "Listening. Tap here to stop").setOngoing(true).setContentIntent(stop)
        if (Build.VERSION.SDK_INT >= 29) {
            // 128 = microphone, 64 = camera (Android 11+), 32 = screen capture: added only while that feature is really on
            var t = 128
            if (Build.VERSION.SDK_INT >= 30 && camFeed != null) t = t or 64
            if (screenFeed != null || screenStarting) t = t or 32
            startForeground(NID, b.build(), t)
        } else startForeground(NID, b.build())
    }

    // ---------- the talk ----------

    private fun digest(store: Store): String {
        val sb = StringBuilder()
        try {
            val a = store.all()
            val df = java.text.SimpleDateFormat("d MMM", java.util.Locale.US)
            var n = 0
            for (i in a.length() - 1 downTo 0) {
                val x = a.optJSONObject(i) ?: continue
                val t = x.optString("title")
                if (t.isBlank()) continue
                sb.append("- ").append(x.optString("id")).append(" | ").append(df.format(java.util.Date(x.optLong("t")))).append(" | ")
                    .append(t.take(80)).append(" | ").append(x.optString("topic")).append('\n')
                if (++n >= 40) break
            }
        } catch (e: Throwable) { }
        return sb.toString()
    }

    private val ev = object : LiveSession.Events {
        override fun onState(state: String, detail: String) {
            if (state == "off") return
            main.post {
                if (closing) return@post
                this@AskBubbleService.state = state
                refreshLabel()
                when (state) {
                    "connecting" -> paint("#FFB020")
                    "live" -> {
                        paint(if (live?.muted == true) "#9A9A9A" else "#FF7A1A")
                        updateExplainButton()
                        greet()
                        if (pending.isNotEmpty()) { val k = pending; pending = ""; main.postDelayed({ feature(k) }, 1500) }
                    }
                    else -> {
                        updateExplainButton()
                        paint("#E5484D")
                        Toast.makeText(applicationContext, if (detail.isBlank()) "${Ai.NAME} could not connect. Tap the orb to reconnect." else detail + " Tap the orb to reconnect.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        override fun onUser(text: String) {
            main.post {
                chatUser(text)
                val t = text.lowercase()
                val hideVisual = t.contains("मत दिखाओ") || t.contains("ऐसा मत") ||
                    t.contains("हटा दो") || t.trim().trimEnd('.', '!', '।') in setOf("बंद करो", "इसे बंद करो", "ये बंद करो") || t.contains("नहीं दिखाना") ||
                    t.contains("दिखना बंद") || t.contains("कोई visual") || t.contains("no visual") ||
                    t.contains("not now") || t.trim().trimEnd('.', '!', '।') in setOf("बस", "रुको", "बस करो", "bas", "ruko") ||
                    t.contains("don't show") || t.contains("do not show") ||
                    t.contains("hide the visual") || t.contains("hide visuals") ||
                    t.contains("clear screen") || t.contains("stop drawing") ||
                    t.contains("stop showing") || t.contains("remove the overlay")
                val wantsVisual = !hideVisual && listOf("dikha", "dikhao", "samjha", "समझा", "दिखा", "explain", "show me", "mark", "draw", "board", "likho", "लिखो", "screen dekho", "स्क्रीन देख", "kya dikh", "क्या दिख", "padhao", "पढ़ा", "what is", "what are", "kya hota", "क्या होता", "क्या है").any { t.contains(it) }
                if (wantsVisual) ScreenExplain.silent = false
                // v4.158: act first. A show/explain/question request: hold the model's first words until its drawing call arrives.
                val asksSomething = listOf("what is", "what are", "how does", "how do", "why ", "who is", "kya hai", "kya hota", "kaise", "kyun", "क्या है", "क्या होता", "कैसे", "क्यों", "कौन").any { t.contains(it) }
                if (!hideVisual && (wantsVisual || asksSomething) && !ScreenExplain.silent) { try { live?.holdSpeechUntilTool() } catch (_: Throwable) { } }
                // v4.159: the learner speaks over the app's scene: it stops at once (drawing, queue and voice), like Esc in Roamies.
                if (SceneDirector.isPlaying()) { ScreenExplain.clearAll(); try { live?.interruptSpeech() } catch (_: Throwable) { } }
                // v4.159: the APP plans the whole lesson with the text model once the learner pauses (about 1.2 s), Roamies style. Not for the learner's own screen.
                val aboutScreen = false   // v4.163: screen questions go to the app scene too (it points at real items with the cursor)
                if (hideVisual) { sceneBuf.setLength(0); main.removeCallbacks(sceneRun) }
                else if (!aboutScreen && !ScreenExplain.silent && (wantsVisual || asksSomething || sceneBuf.isNotEmpty())) {
                    if (sceneBuf.length < 400) sceneBuf.append(' ').append(text)
                    main.removeCallbacks(sceneRun); main.postDelayed(sceneRun, 1200)
                }
                // the task keeps running until the learner says stop; a tap on the screen never stops or pauses it
                val said = t.trim().trimEnd('.', '!', '।', '?')
                val stopWord = said in setOf("बस", "रुको", "बस करो", "बंद करो", "bas", "ruko", "stop") ||
                    (said.split(" ").size <= 4 && listOf("रुको", "रुक जा", "ruk ja", "ruk jao", "stop", "मत करो", "mat karo").any { said.contains(it) })
                if (stopWord) { ScreenExplain.actStopped = true; SceneDirector.cancel(); sceneBuf.setLength(0); main.removeCallbacks(sceneRun) }
                else if (said.split(" ").size >= 3 || listOf("बदलो", "लगाओ", "जाओ", "दबाओ", "करो", "कर दो", "खोलो", "चालू", "आगे", "karo", "kar do", "kholo", "open", "continue", "start").any { said.contains(it) }) ScreenExplain.actStopped = false
                if (hideVisual) {
                    ScreenExplain.silent = true
                    ScreenExplain.clearAll()
                    try { live?.sendText("The learner explicitly asked to stop and hide screen visuals. Clear all marks, cards and overlays now. Do not show another visual unless they ask again.") } catch (_: Throwable) { }
                }
                if (phase != "speaking") setPhase("thinking")
                caption(false)
            }
        }
        override fun onModel(text: String) { main.post { chatModel(text); setPhase("speaking"); caption(true) } }
        override fun onTurnEnd() { main.post { chatEnd(); setPhase("listening"); capsLater() } }
        override fun onTool(id: String, name: String, args: JSONObject) {
            main.post {
                setPhase("thinking")
                if (Connectors.handles(name) || P8Tools.handles(name)) {
                    // Connectors and LearnVault overlay/P8 tools run right here, without opening the app
                    Thread {
                        val r = if (Connectors.handles(name)) Connectors.run(applicationContext, name, args) else P8Tools.run(applicationContext, Store(applicationContext).key, name, args)
                        try { live?.sendToolResult(id, name, r) } catch (_: Exception) { }
                    }.start()
                } else forwardTool(id, name, args)
            }
        }
        override fun onLevel(level: Float, speaking: Boolean) { main.post { pulse(level, speaking) } }
    }

    private fun startLive(store: Store) {
        val s = LiveSession(applicationContext, store.key, Ai.bubblePrompt(store.goal, digest(store), store.lang), store.voice, Connectors.tools(applicationContext), ev)
        live = s
        liveRef = s
        greeted = false
        // v4.156: the learner pressed the item the AI marked -> tell the AI so it shows the next step by itself
        ScreenExplain.onPressed = { label ->
            main.post {
                try { live?.sendText("The learner pressed \"" + label + "\", the item you marked. Read the screen again with read_screen_elements and mark the NEXT step with mark_screen (clearFirst true), with one short spoken sentence. If the task is finished, say so in one short sentence.") } catch (_: Exception) { }
            }
        }
        state = "connecting"
        paint("#FFB020")
        s.start()
    }

    /** The tools live in the app page (same as the in-app talk): hand the call to LearnVault; the page sends the answer back through [liveRef]. */
    private fun forwardTool(id: String, name: String, args: JSONObject) {
        try {
            startActivity(Intent(this, MainActivity::class.java).setAction(ACTION_TOOL)
                .putExtra(MainActivity.EXTRA_TOOL_TOKEN, MainActivity.newToolToken())
                .putExtra("tid", id).putExtra("tname", name).putExtra("targs", args.toString())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        } catch (e: Throwable) {
            try { live?.sendToolResult(id, name, JSONObject().put("ok", false).put("error", "Could not open LearnVault. Ask the learner to open the app.")) } catch (_: Exception) { }
        }
    }

    /** Colour of the ring and the edge of the icon: amber = connecting, orange = listening, grey = muted, red = could not connect. */
    private fun paint(hex: String) {
        val c = Color.parseColor(hex)
        glow?.color = c
        front?.color = c
        ripple?.color = c
        rim?.color = c
        refreshLabel()
    }

    private fun setPhase(p: String) { if (phase != p) { phase = p; refreshLabel() } }

    /** The tiny word under the flower: what Saathi is doing right now. */
    private fun refreshLabel() {
        val l = label ?: return
        l.text = when {
            state == "connecting" -> ""
            state != "live" -> "Tap to reconnect"
            live?.muted == true -> "Muted"
            phase == "thinking" -> "Thinking…"
            phase == "speaking" -> "Speaking"
            else -> "Listening"
        }
        l.visibility = if (l.text.isEmpty()) View.INVISIBLE else View.VISIBLE
        styleDock()
        pushOrb()
    }

    // ---------- the new orb (WebGL page in assets/orb_overlay.html) ----------

    private fun orbMode(): String = when {
        state == "connecting" -> "connecting"
        state != "live" -> "error"
        live?.muted == true -> "muted"
        phase == "thinking" -> "thinking"
        phase == "speaking" -> "speaking"
        else -> "listening"
    }

    private fun pushOrb() {
        val w = web ?: return
        if (!webOk) return
        try { w.evaluateJavascript("window.setOrbState&&setOrbState('" + orbMode() + "')", null) } catch (_: Throwable) { }
    }

    private fun pushLevel() {
        val w = web ?: return
        if (!webOk) return
        val now = System.currentTimeMillis()
        if (now - lastLvlPush < 45) return
        lastLvlPush = now
        val l = if (live?.muted == true || state != "live") 0f else lvl
        try { w.evaluateJavascript("window.setOrbLevel&&setOrbLevel(" + String.format(java.util.Locale.US, "%.2f", l) + ")", null) } catch (_: Throwable) { }
    }

    /** The old drawn orb stays only as a back-up: it shows until the new one is running, and again if the new one cannot run. */
    private fun showOld(on: Boolean) {
        val v = if (on) View.VISIBLE else View.GONE
        orb?.visibility = v; glow?.visibility = v; ripple?.visibility = v; rim?.visibility = v; front?.visibility = v
    }

    inner class OrbBridge {
        @JavascriptInterface fun ready() { main.post { if (closing || web == null) return@post; webOk = true; showOld(false); frames?.cancel(); pushOrb(); pushLevel() } }
        @JavascriptInterface fun fail() { main.post { if (closing) return@post; webOk = false; dropWeb(); showOld(true); startFrames() } }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun makeOrbWeb(): WebView? = try {
        val v = WebView(this)
        v.setBackgroundColor(Color.TRANSPARENT)
        v.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        v.isVerticalScrollBarEnabled = false
        v.isHorizontalScrollBarEnabled = false
        v.overScrollMode = View.OVER_SCROLL_NEVER
        v.isClickable = false
        v.isFocusable = false
        v.isFocusableInTouchMode = false
        v.settings.javaScriptEnabled = true
        v.settings.allowFileAccess = false
        v.settings.allowContentAccess = false
        v.settings.setSupportZoom(false)
        v.addJavascriptInterface(OrbBridge(), "OrbBridge")
        v.loadUrl("file:///android_asset/orb_overlay.html")
        v
    } catch (_: Throwable) { null }

    private fun dropWeb() {
        val v = web ?: return
        web = null
        try { (v.parent as? ViewGroup)?.removeView(v) } catch (_: Throwable) { }
        try { v.stopLoading(); v.removeJavascriptInterface("OrbBridge"); v.destroy() } catch (_: Throwable) { }
    }

    private fun startFrames() {
        frames?.cancel()
        frames = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1300; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
            addUpdateListener { a -> frame(a.animatedFraction) }
            start()
        }
    }

    /** One frame. Listening = calm breathing glow and one slow ripple. Thinking = faster soft breathing and two gentle ripples (nothing spins). Speaking = glow and ripples swell with the voice. */
    private fun frame(@Suppress("UNUSED_PARAMETER") t: Float) {
        if (webOk) return
        val g = glow ?: return
        val r = rim ?: return
        val rp = ripple ?: return
        val f = front ?: return
        val ob = orb
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0f else ((now - lastNs) / 1e9f).coerceAtMost(0.1f)
        lastNs = now
        val quiet = live?.muted == true || state != "live"
        val think = !quiet && phase == "thinking"
        val talk = !quiet && phase == "speaking"
        tm += dt * (if (quiet) 0.2f else if (think) 0.6f else if (talk) 0.8f + 0.9f * lvl else 0.3f)
        br += dt
        val s = Math.sin(br * 2 * Math.PI * (if (think) 0.9 else 0.45)).toFloat()
        rp.update(tm, if (quiet) 0f else if (think) 0.5f else if (talk) 0.35f + 0.5f * lvl else 0.26f, if (think || talk) 2 else 1)
        val k = if (talk) 0.88f + 0.14f * lvl else if (think) 0.9f + 0.05f * s else 0.84f + 0.04f * s
        g.scaleX = k; g.scaleY = k
        ob?.update(br, if (quiet) 0 else if (think) 2 else if (talk) 3 else 1, lvl)
        g.alpha = if (quiet) 0.4f else if (talk) 0.8f + 0.2f * lvl else if (think) 0.72f + 0.18f * s else 0.55f + 0.1f * s
        r.alpha = if (quiet) 0.5f else if (think) 0.75f + 0.25f * s else if (talk) 0.95f else 0.65f
        f.alpha = if (quiet) 0.5f else if (think) 0.8f + 0.2f * s else 0.9f
    }

    /** Saathi speaks first, so the learner hears at once that the connection works. */
    private fun greet() {
        if (greeted) return
        greeted = true
        main.postDelayed({ try { live?.sendText("The learner just tapped you. Greet in at most 6 words, in the language the learner chose (or the phone language). Style for this time: " + listOf("a cheerful two-word hello", "a playful one-liner", "just a calm hi and their goal if known", "a quick energetic hello", "a friendly question about what to explore today").random() + ". Never use the same opening twice and never recite a fixed line. Do not ask what they want to revise. Do not mention the screen yet.") } catch (_: Exception) { } }, 500)
    }

    /** After an error: close the old connection and open a new one. */
    private fun reconnect() {
        try { live?.stop() } catch (_: Exception) { }
        live = null
        startLive(Store(applicationContext))
    }

    private fun pulse(level: Float, speaking: Boolean) {
        lvl = lvl * 0.6f + level.coerceIn(0f, 1f) * 0.4f
        pushLevel()
        if (speaking) setPhase("speaking") else if (phase != "speaking" && level > 0.3f) setPhase("listening")
    }

    // ---------- the flower on the side ----------

    private fun attachBubble() {
        val w = bw
        val box = TouchBox(this)
        val ob = OrbView(this)
        box.addView(ob, FrameLayout.LayoutParams(w, w))
        val gl = GlowView(this)
        box.addView(gl, FrameLayout.LayoutParams(w, w))
        val rp = RippleView(this)
        box.addView(rp, FrameLayout.LayoutParams(w, w))
        val rm = RingView(this)
        box.addView(rm, FrameLayout.LayoutParams(dp(78), dp(78), Gravity.CENTER))
        val wv = makeOrbWeb()
        if (wv != null) box.addView(wv, FrameLayout.LayoutParams(w, w))
        web = wv
        val d = FrameLayout(this)
        d.setBackgroundResource(R.drawable.ai_core_glow)
        val img = ImageView(this)
        img.setImageResource(R.drawable.ai_assistant_icon)
        img.scaleType = ImageView.ScaleType.FIT_CENTER
        img.setPadding(dp(12), dp(12), dp(12), dp(12))
        d.addView(img, FrameLayout.LayoutParams(-1, -1))
        box.addView(d, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER))
        d.visibility = View.GONE   // the orb page draws the flower itself; the old native flower is never shown
        val fg = GlowView(this, true)
        box.addView(fg, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.CENTER))
        val lb = TextView(this)
        lb.textSize = 8f
        lb.setTextColor(Color.WHITE)
        lb.setTypeface(lb.typeface, android.graphics.Typeface.BOLD)
        lb.setPadding(dp(6), 0, dp(6), 0)
        lb.background = GradientDrawable().apply { setColor(Color.parseColor("#99141210")); cornerRadius = dp(8).toFloat() }
        box.addView(lb, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        orb = ob; glow = gl; ripple = rp; front = fg; rim = rm; label = lb; disc = d; bubble = box
        refreshLabel()
        startFrames()

        val x1 = screenW - w + dp(10)
        val y1 = (screenH * 0.38f).toInt()
        val x0 = x1   // rises up at the side, never passes through the middle
        val y0 = screenH - dp(190)
        val lp = WindowManager.LayoutParams(w, w, type(), flags() or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = x0; lp.y = y0
        bubbleLp = lp
        try { wm?.addView(box, lp) } catch (e: Exception) { Toast.makeText(applicationContext, "Could not show ${Ai.NAME} over other apps", Toast.LENGTH_LONG).show(); shutdown(); return }
        attachExplainButton()
        applyFront()

        d.scaleX = 0.4f; d.scaleY = 0.4f
        val an = ValueAnimator.ofFloat(0f, 1f)
        an.duration = 650
        an.interpolator = OvershootInterpolator(0.9f)
        an.addUpdateListener { a ->
            val t = a.animatedValue as Float
            lp.x = (x0 + (x1 - x0) * t).toInt()
            lp.y = (y0 + (y1 - y0) * t).toInt()
            d.scaleX = 0.4f + 0.6f * t.coerceAtMost(1f); d.scaleY = d.scaleX
            try { if (box.isAttachedToWindow) wm?.updateViewLayout(box, lp) } catch (_: Exception) { }
        }
        an.start()

        var downX = 0f; var downY = 0f; var startX = 0; var startY = 0; var moved = false
        box.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { snapAnim?.cancel(); orbDown = true; box.alpha = 1f; downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8))) { moved = true; dockPos = null; hideOpts() }
                    if (moved) {
                        lp.x = (startX + dx).toInt().coerceIn(-w / 2, screenW - w / 2)
                        lp.y = (startY + dy).toInt().coerceIn(dp(24), screenH - w - dp(24))
                        try { wm?.updateViewLayout(box, lp) } catch (_: Exception) { }
                    }
                }
                MotionEvent.ACTION_UP -> { orbDown = false; if (!moved) { if (SceneDirector.isPlaying()) ScreenExplain.clearAll() else toggleOpts() } else snapSide(box, lp) }
                MotionEvent.ACTION_CANCEL -> { orbDown = false; if (moved) snapSide(box, lp) }
            }
            true
        }
    }

    // v4.148: the pen button is a round icon like the mic. It shows ONLY while the AI has something drawn on the screen; a tap closes
    // the drawing and the AI explains by voice only (until the learner asks to see something again).
    private fun attachExplainButton() {
        val size = dp(44)
        val btn = iconBtn(R.drawable.ov_pen, 44, ORANGE) {
            if (ScreenExplain.visualsActive.value) {
                ScreenExplain.clearAll()
                ScreenExplain.silent = true
                ScreenExplain.actStopped = true
                try { live?.sendText("The learner tapped the pen button and closed the drawing. From now on only explain by voice. Do not call explain_show or mark_screen until they ask to see something again.") } catch (_: Throwable) { }
                updateExplainButton()
            }
        }
        btn.elevation = dp(6).toFloat()
        btn.contentDescription = "Close the drawing and just talk"
        ScreenExplain.onVisuals = { main.post { updateExplainButton() } }
        val lp = WindowManager.LayoutParams(size, size, type(), flags() or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = screenW - size - dp(16)
        lp.y = dp(72)
        explainLp = lp
        if (addWin(btn, lp)) {
            explainBtn = btn
            updateExplainButton()
        } else {
            explainBtn = null
        }
    }

    private fun updateExplainButton() {
        val b = explainBtn ?: return
        val show = state == "live" && !appFront && !closing && ScreenExplain.visualsActive.value
        b.visibility = if (show) View.VISIBLE else View.GONE
    }

    private var snapAnim: ValueAnimator? = null

    /** When the finger lets go, the orb slips into the strip on the nearest side edge: it never rests in the middle. */
    private fun snapSide(box: View, lp: WindowManager.LayoutParams) {
        dockPos = lp.x to lp.y
        dockOrb()
    }

    // ---------- the compact control bar, live captions, typing, camera and screen share (modelled on Gemini Live) ----------

    private var bar: LinearLayout? = null
    private var barMic: ImageView? = null
    private var barCam: ImageView? = null
    private var barScr: ImageView? = null
    private var capsWin: FrameLayout? = null
    private var capsTv: TextView? = null
    private var capsLp: WindowManager.LayoutParams? = null
    private var typeWin: LinearLayout? = null
    private var typeEt: EditText? = null
    private var camCard: FrameLayout? = null
    private var camFeed: CameraFeed? = null
    private var screenFeed: ScreenFeed? = null
    private var screenStarting = false
    private val capsHider = Runnable { hideCaps() }

    private val ORANGE = Color.parseColor("#FF7A1A")
    private val RED = Color.parseColor("#E5484D")
    private val GLASS = Color.parseColor("#33FFFFFF")

    private val extraWins = ArrayList<View>()
    /** Hides every floating window while the app is open; shows them when the app is left. */
    private fun applyFront() {
        val vis = if (appFront) View.INVISIBLE else View.VISIBLE
        try { bubble?.visibility = if (dockWin != null) View.INVISIBLE else vis } catch (_: Throwable) { }
        for (w in ArrayList(extraWins)) { try { w.visibility = vis } catch (_: Throwable) { } }
        updateExplainButton()
    }
    private fun addWin(v: View, lp: WindowManager.LayoutParams): Boolean = try { wm?.addView(v, lp); extraWins.add(v); if (appFront) v.visibility = View.INVISIBLE; true } catch (_: Exception) { false }
    private fun removeWin(v: View?) { try { if (v != null) extraWins.remove(v); if (v != null && v.isAttachedToWindow) wm?.removeViewImmediate(v) } catch (_: Exception) { } }

    private fun iconBtn(res: Int, size: Int = 44, bg: Int = GLASS, click: () -> Unit): ImageView {
        val b = ImageView(this)
        b.setImageResource(res)
        b.setColorFilter(Color.WHITE)
        b.scaleType = ImageView.ScaleType.FIT_CENTER
        val pad = dp(size / 4 + 1)
        b.setPadding(pad, pad, pad, pad)
        b.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(bg) }
        b.setOnClickListener { click() }
        return b
    }
    private fun tint(b: ImageView?, color: Int) { (b?.background as? GradientDrawable)?.setColor(color) }

    /** Tap on the orb. Error: reconnect. Otherwise the orb flies down above the white bar; tap again (or touch anywhere else) and it goes back to the edge. */
    private fun toggleOpts() {
        if (state != "live" && state != "connecting") {
            Toast.makeText(applicationContext, "Reconnecting\u2026", Toast.LENGTH_SHORT).show()
            reconnect(); return
        }
        if (bar != null || typeWin != null) { hideOpts(); dockOrb() } else { showBar(); flyToBar() }
    }
    private fun hideOpts() { hidePlus(); hideType(); hideBar() }

    private var orbDown = false
    private var dockPos: Pair<Int, Int>? = null

    private fun moveOrb(toX: Int, toY: Int, dur: Long, alphaTo: Float, end: (() -> Unit)? = null) {
        val lp = bubbleLp ?: return
        val box = bubble ?: return
        snapAnim?.cancel()
        val fx = lp.x; val fy = lp.y; val fa = box.alpha
        val an = ValueAnimator.ofFloat(0f, 1f)
        an.duration = dur
        an.interpolator = android.view.animation.DecelerateInterpolator(1.6f)
        an.addUpdateListener { a ->
            val t = a.animatedValue as Float
            lp.x = (fx + (toX - fx) * t).toInt(); lp.y = (fy + (toY - fy) * t).toInt()
            box.alpha = fa + (alphaTo - fa) * t
            try { if (box.isAttachedToWindow) wm?.updateViewLayout(box, lp) } catch (_: Exception) { }
        }
        an.addListener(object : android.animation.AnimatorListenerAdapter() {
            var cancelled = false
            override fun onAnimationCancel(a: android.animation.Animator) { cancelled = true }
            override fun onAnimationEnd(a: android.animation.Animator) { if (!cancelled) end?.invoke() }
        })
        snapAnim = an
        an.start()
    }

    /** The orb comes out of its corner and parks in the middle, just above the bar. */
    private fun flyToBar() {
        val lp = bubbleLp ?: return
        if (dockPos == null) dockPos = lp.x to lp.y
        moveOrb((screenW - bw) / 2, screenH - dp(24) - dp(64) - bw, 420, 1f)
    }

    private var dockWin: FrameLayout? = null
    private var dockRing: View? = null
    private var dockLp: WindowManager.LayoutParams? = null
    private var dockPulse: android.animation.ObjectAnimator? = null

    /** Back to the side: the orb slips into a black strip on the screen edge (like the phone's edge panel). Tap the strip and the orb comes out again. */
    private fun dockOrb() {
        val lp = bubbleLp ?: return
        val box = bubble ?: return
        val (dx, dy) = dockPos ?: (lp.x to lp.y)
        dockPos = null
        val left = dx + bw / 2 < screenW / 2
        moveOrb(if (left) -bw / 2 + dp(10) else screenW - bw / 2 - dp(10), dy, 260, 0f) {
            box.visibility = View.INVISIBLE      // an invisible view does not take touches, so the strip below gets them
            showDock(left, dy + bw / 2)
        }
    }

    private fun dockColor(): Int = when (orbMode()) {
        "error" -> Color.parseColor("#E5484D")
        "muted" -> Color.parseColor("#9A9A9A")
        else -> ORANGE
    }

    private fun styleDock() {
        (dockRing?.background as? GradientDrawable)?.setStroke(dp(3), dockColor())
    }

    private fun showDock(left: Boolean, cy: Int) {
        hideDock()
        val sw = dp(40); val sh = dp(96)
        val f = FrameLayout(this)
        val r = dp(22).toFloat()
        f.background = GradientDrawable().apply {
            setColor(Color.parseColor("#0A0A0A"))
            cornerRadii = if (left) floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f) else floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
        }
        f.elevation = dp(6).toFloat()
        val ring = View(this)
        ring.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT); setStroke(dp(3), dockColor()) }
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.ai_assistant_icon)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.setPadding(dp(8), dp(8), dp(8), dp(8))
        val off = if (left) dp(-2) else dp(2)
        f.addView(ring, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER).apply { marginStart = off; marginEnd = -off })
        f.addView(logo, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER).apply { marginStart = off; marginEnd = -off })
        dockRing = ring
        val lp = WindowManager.LayoutParams(sw, sh, type(), flags(), PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = if (left) 0 else screenW - sw
        lp.y = (cy - sh / 2).coerceIn(dp(24), screenH - sh - dp(24))
        dockLp = lp
        var downY = 0f; var startY = 0; var moved = false
        f.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { downY = e.rawY; startY = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val d = e.rawY - downY
                    if (!moved && Math.abs(d) > dp(8)) moved = true
                    if (moved) { lp.y = (startY + d).toInt().coerceIn(dp(24), screenH - sh - dp(24)); try { wm?.updateViewLayout(f, lp) } catch (_: Exception) { } }
                }
                MotionEvent.ACTION_UP -> if (!moved) undock(left)
            }
            true
        }
        if (!addWin(f, lp)) { bubble?.visibility = View.VISIBLE; bubble?.alpha = 1f; return }
        dockWin = f
        f.translationX = if (left) -sw.toFloat() else sw.toFloat()
        f.animate().translationX(0f).setDuration(220).setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).start()
        dockPulse = android.animation.ObjectAnimator.ofFloat(ring, "alpha", 1f, 0.45f).apply {
            duration = 1100; repeatCount = android.animation.ValueAnimator.INFINITE; repeatMode = android.animation.ValueAnimator.REVERSE; start()
        }
    }

    private fun hideDock() {
        try { dockPulse?.cancel() } catch (_: Throwable) { }
        dockPulse = null
        val v = dockWin ?: return
        dockWin = null; dockRing = null
        removeWin(v)
    }

    /** The strip was tapped: the orb appears at the edge where the strip was, then goes down to the bar. */
    private fun undock(left: Boolean) {
        val cy = (dockLp?.y ?: 0) + dp(48)
        hideDock()
        val box = bubble ?: return
        val lp = bubbleLp ?: return
        lp.x = if (left) -bw / 2 + dp(10) else screenW - bw / 2 - dp(10)
        lp.y = (cy - bw / 2).coerceIn(dp(24), screenH - bw - dp(24))
        box.alpha = 0f
        box.visibility = if (appFront) View.INVISIBLE else View.VISIBLE
        try { wm?.updateViewLayout(box, lp) } catch (_: Exception) { }
        dockPos = lp.x to lp.y
        toggleOpts()
        if (bar == null && typeWin == null) { box.alpha = 1f; dockPos = null }   // error: it only reconnects, the orb stays at the edge
    }

    private val LIGHTBTN = Color.parseColor("#EFECE8")
    private val INK = Color.parseColor("#141210")
    private var plusWin: View? = null

    private fun styleMic(muted: Boolean) {
        val m = barMic ?: return
        m.setImageResource(if (muted) R.drawable.ov_mic_off else R.drawable.ov_mic)
        m.setColorFilter(if (muted) Color.WHITE else INK)
        tint(m, if (muted) Color.parseColor("#C62828") else LIGHTBTN)
    }

    /** Tap on the orb: a white bar like ChatGPT's live bar: [ + Ask Saathi ] [ mute ] [ end ]. The orb sits just above it. */
    private fun showBar() {
        if (bar != null) return
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(4), dp(4), dp(4), dp(4))
        row.background = GradientDrawable().apply { setColor(Color.TRANSPARENT) }
        val field = LinearLayout(this)
        field.orientation = LinearLayout.HORIZONTAL
        field.gravity = Gravity.CENTER_VERTICAL
        field.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(40).toFloat(); setStroke(dp(1), Color.parseColor("#1F000000")) }
        field.elevation = dp(6).toFloat()
        val plus = TextView(this)
        plus.text = "+"; plus.textSize = 30f; plus.setTextColor(INK); plus.gravity = Gravity.CENTER
        plus.setOnClickListener { if (plusWin != null) hidePlus() else showPlus() }
        val hint = TextView(this)
        hint.text = "Ask ${Ai.NAME}"; hint.textSize = 16f; hint.setTextColor(Color.parseColor("#8A8580")); hint.gravity = Gravity.CENTER_VERTICAL
        hint.setOnClickListener { hidePlus(); showType() }
        field.addView(plus, LinearLayout.LayoutParams(dp(52), dp(52)))
        field.addView(hint, LinearLayout.LayoutParams(0, dp(52), 1f))
        val mic = iconBtn(R.drawable.ov_mic, 52, LIGHTBTN) { toggleMute() }
        val x = iconBtn(R.drawable.ov_close, 52, Color.parseColor("#0A0A0A")) { shutdown() }
        mic.elevation = dp(4).toFloat(); x.elevation = dp(4).toFloat()
        row.addView(field, LinearLayout.LayoutParams(0, dp(52), 1f))
        row.addView(mic, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(10) })
        row.addView(x, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(10) })
        barMic = mic; barCam = null; barScr = null
        styleMic(live?.muted == true)
        val lp = WindowManager.LayoutParams(screenW - dp(24), -2, type(), flags() or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.y = dp(20)
        // touching anywhere else on the screen sends the orb back to the side (a moment later, so the orb's own tap is not mistaken for it)
        row.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_OUTSIDE) main.postDelayed({
                if (!orbDown && bar != null && typeWin == null && plusWin == null) { hideOpts(); dockOrb() }
            }, 90)
            false
        }
        if (!addWin(row, lp)) return
        bar = row
        row.alpha = 0f; row.translationY = dp(40).toFloat()
        row.animate().alpha(1f).translationY(0f).setDuration(260).setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).start()
        moveCaps()
        camCard?.let { moveCam() }
    }

    /** The "+" card (Claude style): rises above the bar, white, rounded, one row per thing. */
    private fun showPlus() {
        if (plusWin != null) return
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(8), dp(8), dp(8), dp(8))
        card.background = GradientDrawable().apply { setColor(Color.parseColor("#FAF9F6")); cornerRadius = dp(24).toFloat(); setStroke(dp(1), Color.parseColor("#1F000000")) }
        card.elevation = dp(12).toFloat()
        fun item(icon: Int, label: String, on: Boolean, go: () -> Unit) {
            val r = LinearLayout(this)
            r.orientation = LinearLayout.HORIZONTAL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(dp(14), 0, dp(20), 0)
            if (on) r.background = GradientDrawable().apply { setColor(Color.parseColor("#24FF8A4C")); cornerRadius = dp(16).toFloat() }
            val im = ImageView(this); im.setImageResource(icon); im.setColorFilter(if (on) ORANGE else INK)
            r.addView(im, LinearLayout.LayoutParams(dp(22), dp(22)).apply { marginEnd = dp(14) })
            val t = TextView(this); t.text = label; t.textSize = 16f; t.setTextColor(INK)
            r.addView(t)
            r.setOnClickListener { hidePlus(); go() }
            card.addView(r, LinearLayout.LayoutParams(-1, dp(52)))
        }
        item(R.drawable.ov_video, if (camFeed != null) "Stop live camera" else "Live camera", camFeed != null) { toggleCamera() }
        item(R.drawable.ov_screen, if (screenFeed != null) "Stop sharing screen" else "Share screen", screenFeed != null) { toggleScreen() }
        val lp = WindowManager.LayoutParams(-2, -2, type(), flags() or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM or Gravity.START
        lp.x = dp(16)
        lp.y = dp(20) + dp(60)
        card.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) hidePlus(); false }
        if (!addWin(card, lp)) return
        plusWin = card
        card.alpha = 0f; card.translationY = dp(12).toFloat(); card.scaleY = 0.9f
        card.pivotY = card.height.toFloat()
        card.animate().alpha(1f).translationY(0f).scaleY(1f).setDuration(160).start()
    }

    private fun hidePlus() {
        val v = plusWin ?: return
        plusWin = null
        removeWin(v)
    }

    private fun hideBar() {
        val b = bar ?: return
        bar = null; barMic = null; barCam = null; barScr = null
        try { b.animate().alpha(0f).translationY(dp(40).toFloat()).setDuration(160).withEndAction { removeWin(b) }.start() } catch (_: Throwable) { removeWin(b) }
        moveCaps()
        camCard?.let { moveCam() }
    }

    private fun toggleMute() {
        val s = live ?: return
        if (state != "live") { Toast.makeText(applicationContext, "Not connected yet", Toast.LENGTH_SHORT).show(); return }
        s.muted = !s.muted
        styleMic(s.muted)
        paint(if (s.muted) "#9A9A9A" else "#FF7A1A")
        refreshLabel()
    }

    // ---------- live captions: what Saathi says, as a dark rounded strip (like Gemini's transcription) ----------

    /** Distance of the captions from the bottom: above the bar (and the camera card) when they are open. */
    private fun capsY(): Int {
        var y = dp(36)
        if (bar != null) y += dp(72) + bw
        val cc = camCard
        if (cc != null) y += cc.height.coerceAtLeast(dp(300)) + dp(10)
        return y + dp(8)
    }

    private fun moveCaps() {
        val v = capsWin ?: return; val lp = capsLp ?: return
        lp.y = capsY()
        try { if (v.isAttachedToWindow) wm?.updateViewLayout(v, lp) } catch (_: Exception) { }
    }

    private fun caption(model: Boolean) {
        if (typeWin != null) return
        if (ScreenExplain.visualsActive.value) { hideCaps(); return }   // while the AI draws, the live transcript at the bottom stays away
        val raw = (if (model) modelBuf else userBuf).toString().trim()
        if (raw.isEmpty()) return
        main.removeCallbacks(capsHider)
        var t = raw
        if (t.length > 230) { t = t.takeLast(230); val sp = t.indexOf(' '); if (sp in 0..40) t = "…" + t.substring(sp) else t = "…$t" }
        if (capsWin == null) {
            val tv = TextView(this)
            tv.setTextColor(Color.WHITE)
            tv.textSize = 17f
            tv.setLineSpacing(0f, 1.18f)
            tv.maxLines = 5
            val box = FrameLayout(this)
            box.setPadding(dp(22), dp(16), dp(22), dp(16))
            box.background = GradientDrawable().apply { setColor(Color.parseColor("#EB2B2B2F")); cornerRadius = dp(28).toFloat() }
            box.addView(tv, FrameLayout.LayoutParams(-1, -2))
            val lp = WindowManager.LayoutParams(screenW - dp(32), -2, type(),
                flags() or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT)
            lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            lp.y = capsY()
            if (!addWin(box, lp)) return
            capsWin = box; capsTv = tv; capsLp = lp
            box.alpha = 0f
            box.animate().alpha(1f).setDuration(160).start()
        }
        capsTv?.setTextColor(if (model) Color.WHITE else Color.parseColor("#BFFFFFFF"))
        capsTv?.text = t
        capsWin?.alpha = 1f
    }

    /** After Saathi finished: the strip stays a little (longer for longer text), then fades away. */
    private fun capsLater() {
        main.removeCallbacks(capsHider)
        val n = capsTv?.text?.length ?: 0
        main.postDelayed(capsHider, (2500L + n * 45L).coerceAtMost(9000L))
    }

    private fun hideCaps() {
        main.removeCallbacks(capsHider)
        val v = capsWin ?: return
        v.animate().alpha(0f).setDuration(220).withEndAction { removeWin(v) }.start()
        capsWin = null; capsTv = null; capsLp = null
    }

    // ---------- typing: the keyboard button turns the bar into a text box ----------

    private fun showType() {
        if (typeWin != null) return
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.setPadding(dp(4), dp(4), dp(4), dp(4))
        val field = LinearLayout(this)
        field.gravity = Gravity.CENTER_VERTICAL
        field.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(40).toFloat(); setStroke(dp(1), Color.parseColor("#1F000000")) }
        field.elevation = dp(6).toFloat()
        val plus = TextView(this)
        plus.text = "+"; plus.textSize = 30f; plus.setTextColor(INK); plus.gravity = Gravity.CENTER
        plus.setOnClickListener { hideType(); showPlus() }
        val et = EditText(this)
        et.hint = "Ask ${Ai.NAME}"
        et.setHintTextColor(Color.parseColor("#8A8580"))
        et.setTextColor(INK)
        et.textSize = 16f
        et.background = null
        et.setPadding(0, 0, dp(12), 0)
        et.setSingleLine(true)
        et.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        et.imeOptions = EditorInfo.IME_ACTION_SEND
        val go = { sendTyped() }
        et.setOnEditorActionListener { _, a, _ -> if (a == EditorInfo.IME_ACTION_SEND) { go(); true } else false }
        field.addView(plus, LinearLayout.LayoutParams(dp(52), dp(52)))
        field.addView(et, LinearLayout.LayoutParams(0, dp(52), 1f))
        val mic = iconBtn(R.drawable.ov_mic, 52, LIGHTBTN) { toggleMute() }
        val x = iconBtn(R.drawable.ov_close, 52, Color.parseColor("#0A0A0A")) { hideType() }
        val send = iconBtn(R.drawable.ov_send, 52, ORANGE) { go() }
        send.visibility = View.GONE
        et.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                val has = !s.isNullOrBlank()
                send.visibility = if (has) View.VISIBLE else View.GONE
                x.visibility = if (has) View.GONE else View.VISIBLE
            }
        })
        row.addView(field, LinearLayout.LayoutParams(0, dp(52), 1f))
        row.addView(mic, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(10) })
        row.addView(x, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(10) })
        row.addView(send, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginStart = dp(10) })
        val lp = WindowManager.LayoutParams(screenW - dp(24), -2, type(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.y = dp(20)
        lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        row.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) hideType(); false }
        if (!addWin(row, lp)) return
        typeWin = row; typeEt = et
        bar?.visibility = View.GONE
        hideCaps()
        et.post { try { et.requestFocus(); (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(et, InputMethodManager.SHOW_IMPLICIT) } catch (_: Exception) { } }
    }

    private fun sendTyped() {
        val t = typeEt?.text?.toString()?.trim() ?: ""
        if (t.isEmpty()) return
        val s = live
        if (s == null || state != "live") { Toast.makeText(applicationContext, "Not connected yet", Toast.LENGTH_SHORT).show(); return }
        chatUser(t)
        s.sendText(t)
        setPhase("thinking")
        hideType()
    }

    private fun hideType() {
        val v = typeWin ?: return
        typeWin = null; typeEt = null
        try { (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(v.windowToken, 0) } catch (_: Exception) { }
        removeWin(v)
        bar?.visibility = View.VISIBLE
    }

    // ---------- live camera: a rounded preview card with back, round shutter and flip ----------

    private fun hasPerm(p: String) = Build.VERSION.SDK_INT < 23 || checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    private fun toggleCamera() { if (camCard != null) stopCamera() else startCamera(false) }

    private fun startCamera(allowed: Boolean) {
        if (camCard != null) return
        if (state != "live") { Toast.makeText(applicationContext, "Wait until ${Ai.NAME} is connected", Toast.LENGTH_SHORT).show(); return }
        if (!hasPerm(Manifest.permission.CAMERA)) {
            if (allowed) { Toast.makeText(applicationContext, "Camera permission is needed", Toast.LENGTH_LONG).show(); return }
            try { startActivity(Intent(this, AskStartActivity::class.java).putExtra("mode", "cam").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
            return
        }
        val w = screenW - dp(24)
        val h = (w * 1.18f).toInt().coerceAtMost((screenH * 0.58f).toInt())
        val card = FrameLayout(this)
        card.setBackgroundColor(Color.BLACK)
        card.clipToOutline = true
        card.outlineProvider = object : ViewOutlineProvider() { override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, dp(28).toFloat()) } }
        val tv = TextureView(this)
        card.addView(tv, FrameLayout.LayoutParams(-1, -1))
        val dark = Color.parseColor("#66000000")
        card.addView(iconBtn(R.drawable.ov_back, 44, dark) { stopCamera() }, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.BOTTOM or Gravity.START).apply { leftMargin = dp(16); bottomMargin = dp(18) })
        card.addView(iconBtn(R.drawable.ov_flip, 44, dark) { camFeed?.flip() }, FrameLayout.LayoutParams(dp(44), dp(44), Gravity.BOTTOM or Gravity.END).apply { rightMargin = dp(16); bottomMargin = dp(18) })
        val ring = FrameLayout(this)
        ring.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT); setStroke(dp(4), Color.WHITE) }
        val dot = View(this)
        dot.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
        ring.addView(dot, FrameLayout.LayoutParams(dp(54), dp(54), Gravity.CENTER))
        ring.setOnClickListener {
            val j = camFeed?.still()
            if (j != null) {
                live?.sendImage(j)
                live?.sendText("The learner pressed the shutter on this picture. Look at it and tell them what you see in one or two short sentences, then ask what they want to know.")
                dot.animate().scaleX(0.8f).scaleY(0.8f).setDuration(90).withEndAction { dot.animate().scaleX(1f).scaleY(1f).setDuration(120).start() }.start()
            }
        }
        card.addView(ring, FrameLayout.LayoutParams(dp(68), dp(68), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(10) })
        val lp = WindowManager.LayoutParams(w, h, type(), flags(), PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        lp.y = dp(36) + (if (bar != null) dp(72) else 0)
        // the camera type must be on the notification BEFORE the camera opens (Android 14)
        camFeed = CameraFeed(applicationContext, tv, { j -> try { live?.sendImage(j) } catch (_: Exception) { } }, { m -> main.post { Toast.makeText(applicationContext, m, Toast.LENGTH_LONG).show(); stopCamera() } })
        try { startFg() } catch (e: Throwable) { camFeed = null; Toast.makeText(applicationContext, "Android would not start the camera here", Toast.LENGTH_LONG).show(); return }
        if (!addWin(card, lp)) { camFeed = null; return }
        camCard = card
        card.alpha = 0f; card.scaleX = 0.94f; card.scaleY = 0.94f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200).start()
        camFeed?.start()
        tint(barCam, ORANGE)
        live?.sendText("The learner turned on the live camera. You now see what it shows, as pictures. Do not describe it unless asked; say one short sentence that you can see.")
        moveCaps()
    }

    private fun moveCam() {
        val c = camCard ?: return
        val lp = c.layoutParams as? WindowManager.LayoutParams ?: return
        lp.y = dp(36) + (if (bar != null) dp(72) else 0)
        try { if (c.isAttachedToWindow) wm?.updateViewLayout(c, lp) } catch (_: Exception) { }
    }

    private fun stopCamera() {
        val c = camCard
        camCard = null
        try { camFeed?.stop() } catch (_: Throwable) { }
        camFeed = null
        removeWin(c)
        tint(barCam, GLASS)
        moveCaps()
        if (!closing) { try { startFg() } catch (_: Throwable) { } }
    }

    // ---------- screen share: Android asks the learner once, then Saathi sees the screen ----------

    private fun toggleScreen() {
        if (screenFeed != null) { stopScreen(); return }
        if (state != "live") { Toast.makeText(applicationContext, "Wait until ${Ai.NAME} is connected", Toast.LENGTH_SHORT).show(); return }
        try { startActivity(Intent(this, AskStartActivity::class.java).putExtra("mode", "screen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { }
    }

    private fun startScreen(code: Int, data: Intent?) {
        if (screenFeed != null || data == null || code == 0) return
        screenStarting = true
        try {
            startFg()   // the screen-capture type must be on the notification before the projection is used
            val proj = getSystemService(Context.MEDIA_PROJECTION_SERVICE).let { (it as MediaProjectionManager).getMediaProjection(code, data) } ?: throw IllegalStateException()
            val f = ScreenFeed(applicationContext, proj, { j -> try { ScreenExplain.frameSeen(j); live?.sendImage(j) } catch (_: Exception) { } }, { main.post { stopScreen() } })
            f.start()
            screenFeed = f
        } catch (e: Throwable) {
            Toast.makeText(applicationContext, "Could not share the screen on this phone", Toast.LENGTH_LONG).show()
        }
        screenStarting = false
        if (screenFeed != null) {
            tint(barScr, RED)
            live?.sendText("The learner is now sharing their screen with you. You see it as pictures that keep updating. Answer questions about what is on the screen and guide them step by step. Do not describe the screen unless asked; say one short sentence that you can see it.")
            Toast.makeText(applicationContext, "Sharing your screen with ${Ai.NAME}. Tap the screen icon to stop.", Toast.LENGTH_LONG).show()
        }
    }

    private fun stopScreen() {
        val f = screenFeed ?: return
        screenFeed = null
        try { f.stop() } catch (_: Throwable) { }
        tint(barScr, GLASS)
        try { live?.sendText("The learner stopped sharing the screen.") } catch (_: Exception) { }
        if (!closing) { try { startFg() } catch (_: Throwable) { } }
    }

    // ---------- stop ----------

    private var leaving = false
    /** v4.109: the orb shrinks and fades away (about a quarter of a second) before the service really stops. */
    private fun shutdown() {
        if (closing || leaving) return
        val b = bubble
        if (b == null || !b.isAttachedToWindow) { shutdownNow(); return }
        leaving = true
        try { hideType(); hideBar(); hideCaps(); live?.stop() } catch (_: Throwable) { }
        try {
            b.animate().alpha(0f).scaleX(0.4f).scaleY(0.4f).translationY(dp(36).toFloat()).setDuration(240)
                .setInterpolator(android.view.animation.AccelerateInterpolator()).withEndAction { shutdownNow() }.start()
        } catch (_: Throwable) { shutdownNow() }
    }

    private fun shutdownNow() {
        if (closing) return
        closing = true
        chatClose()
        hideOpts()
        hideDock()
        hideCaps()
        try { stopCamera() } catch (_: Throwable) { }
        try { screenFeed?.stop() } catch (_: Throwable) { }
        screenFeed = null
        removeWin(explainBtn)
        explainBtn = null
        ScreenExplain.onVisuals = null
        // v4.158: the marks, cards and board belong to ScreenExplain, not to this service, so they stayed up after the AI ended. They go with it now.
        try { ScreenExplain.actStopped = true; ScreenExplain.clearAll() } catch (_: Throwable) { }
        val b = bubble
        bubble = null
        try { if (b != null && b.isAttachedToWindow) wm?.removeViewImmediate(b) } catch (_: Exception) { }
        try { live?.stop() } catch (_: Exception) { }
        live = null
        liveRef = null
        ScreenExplain.onPressed = null
        try { frames?.cancel() } catch (_: Exception) { }
        dropWeb()
        running = false
        if (inst === this) inst = null
        pending = ""
        try { stopForeground(true) } catch (_: Exception) { }
        stopSelf()
    }

    override fun onDestroy() {
        try { ScreenExplain.clearAll() } catch (_: Throwable) { }
        if (!closing) { closing = true; chatClose(); hideOpts(); hideDock(); hideCaps(); try { camFeed?.stop() } catch (_: Throwable) { }; try { screenFeed?.stop() } catch (_: Throwable) { }; removeWin(explainBtn); explainBtn = null; try { bubble?.let { if (it.isAttachedToWindow) wm?.removeViewImmediate(it) } } catch (_: Exception) { }; try { live?.stop() } catch (_: Exception) { } }
        dropWeb()
        running = false
        if (inst === this) inst = null
        super.onDestroy()
    }
}

/** The box that holds the orb: it takes every touch itself, so the web page inside can never swallow a tap or a drag. */
private class TouchBox(c: Context) : FrameLayout(c) {
    override fun onInterceptTouchEvent(e: MotionEvent): Boolean = true
}

/** Soft light behind the flower; with [inner] = true a faint coloured glow along the inside edge of the flower, in front of it. */
private class GlowView(c: Context, private val inner: Boolean = false) : View(c) {
    var color: Int = Color.parseColor("#FF7A1A")
        set(v) { field = v; rebuild(); invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { rebuild() }
    private fun rebuild() {
        val r = minOf(width, height) / 2f
        if (r <= 0f) return
        val rgb = color and 0x00FFFFFF
        p.shader = if (inner) RadialGradient(width / 2f, height / 2f, r,
            intArrayOf(rgb, rgb, rgb or 0x66000000, rgb), floatArrayOf(0f, 0.6f, 0.92f, 1f), Shader.TileMode.CLAMP)
        else RadialGradient(width / 2f, height / 2f, r,
            intArrayOf(rgb or 0xCC000000.toInt(), rgb or 0x77000000, rgb or 0x22000000, rgb),
            floatArrayOf(0.4f, 0.62f, 0.85f, 1f), Shader.TileMode.CLAMP)
    }
    override fun onDraw(cv: Canvas) { cv.drawCircle(width / 2f, height / 2f, minOf(width, height) / 2f, p) }
}

/** The thin rim around the flower. */
private class RingView(c: Context) : View(c) {
    var color: Int = Color.parseColor("#FF7A1A")
        set(v) { field = v; p.color = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = Color.parseColor("#FF7A1A") }
    private val box = RectF()
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { p.strokeWidth = 2f * resources.displayMetrics.density }
    override fun onDraw(cv: Canvas) {
        val i = p.strokeWidth / 2f
        box.set(i, i, width - i, height - i)
        cv.drawOval(box, p)
    }
}

/** Soft rings that leave the flower and fade out, like a calm wave. [update] gives the clock, the strength and how many rings. */
private class RippleView(c: Context) : View(c) {
    var color: Int = Color.parseColor("#FF7A1A")
        set(v) { field = v; invalidate() }
    private var ph = 0f
    private var amp = 0f
    private var n = 1
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f * d }
    fun update(phase: Float, strength: Float, rings: Int) { ph = phase; amp = strength; n = rings; invalidate() }
    override fun onDraw(cv: Canvas) {
        if (amp <= 0.01f) return
        val r0 = 38f * d
        val rMax = width / 2f - 2f * d
        for (k in 0 until n) {
            val f = (ph + k / n.toFloat()) % 1f
            val a = (amp * Math.pow((1f - f).toDouble(), 1.4) * 255).toInt().coerceIn(0, 255)
            p.color = (color and 0x00FFFFFF) or (a shl 24)
            cv.drawCircle(width / 2f, height / 2f, r0 + (rMax - r0) * f, p)
        }
    }
}

/** The live ring around the flower: a soft, wobbling, colour-swirling ring in the app colours. It turns rainbow while Saathi thinks and swells with the voice. */
private class OrbView(c: Context) : View(c) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = android.graphics.Path()
    private val mx = android.graphics.Matrix()
    private var tm = 0f
    private var mode = 1
    private var amp = 0f
    private val base = intArrayOf(Color.parseColor("#FF7A1A"), Color.parseColor("#FFC08A"), Color.parseColor("#FF5A73"),
        Color.parseColor("#FFD36B"), Color.parseColor("#FF7A1A"))
    private val quietC = intArrayOf(Color.parseColor("#B89A86"), Color.parseColor("#D8C2B2"), Color.parseColor("#B89A86"),
        Color.parseColor("#D8C2B2"), Color.parseColor("#B89A86"))
    private val rain = IntArray(5)
    fun update(time: Float, m: Int, level: Float) { tm = time; mode = m; amp = level; invalidate() }
    override fun onDraw(cv: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val ringR = minOf(width, height) / 2f * 0.80f
        val speed = when (mode) { 0 -> 0.1f; 1 -> 0.25f; 2 -> 0.7f; else -> 0.45f }
        val cols = when (mode) {
            0 -> quietC
            2 -> { for (i in 0 until 4) rain[i] = Color.HSVToColor(floatArrayOf(((tm * 70f) + i * 80f) % 360f, 0.7f, 1f)); rain[4] = rain[0]; rain }
            else -> base
        }
        val sw = SweepGradient(cx, cy, cols, null)
        mx.setRotate(tm * speed * 360f, cx, cy); sw.setLocalMatrix(mx)
        p.shader = sw
        val a = if (mode == 0) 0.45f else 1f
        val wob = (0.05f + 0.07f * (if (mode == 3) amp else if (mode == 2) 0.6f else 0.25f)) * ringR
        path.reset()
        val n = 96
        for (i in 0..n) {
            val ang = (i.toFloat() / n) * 6.2831855f
            val rr = ringR + wob * Math.sin((ang * 3f + tm * 2.2f).toDouble()).toFloat() + wob * 0.5f * Math.sin((ang * 5f - tm * 1.7f).toDouble()).toFloat()
            val x = cx + rr * Math.cos(ang.toDouble()).toFloat(); val y = cy + rr * Math.sin(ang.toDouble()).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        val widths = floatArrayOf(16f, 10f, 5f, 2.5f); val alphas = floatArrayOf(0.12f, 0.22f, 0.5f, 1f)
        for (i in 0 until 4) {
            p.strokeWidth = widths[i] * d * (1f + (if (mode == 3) 0.25f * amp else 0f))
            p.alpha = (alphas[i] * a * 255).toInt().coerceIn(0, 255)
            cv.drawPath(path, p)
        }
    }
}
