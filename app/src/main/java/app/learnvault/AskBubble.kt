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
        const val ACTION_TOOL = "app.learnvault.BUBBLE_TOOL"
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
    private var closing = false
    private var state = "connecting"
    private var greeted = false

    private fun dp(v: Int) = (v * density + 0.5f).toInt()
    private fun type(): Int = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
    private fun flags() = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        if (i?.action == ACTION_CLOSE) { shutdown(); return START_NOT_STICKY }
        if (running) return START_NOT_STICKY
        val store = Store(applicationContext)
        try { startFg() } catch (e: Throwable) {
            Toast.makeText(applicationContext, "Android would not start the voice service: " + (e.message ?: "error"), Toast.LENGTH_LONG).show()
            shutdown(); return START_NOT_STICKY
        }
        if (store.key.isBlank() || (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this))) { shutdown(); return START_NOT_STICKY }
        running = true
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

    private fun startFg() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "${Ai.NAME} voice", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 7, Intent(this, AskBubbleService::class.java).setAction(ACTION_CLOSE),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0))
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH) else @Suppress("DEPRECATION") Notification.Builder(this)
        b.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("${Ai.NAME} is listening").setContentText("Tap here to stop").setOngoing(true).setContentIntent(stop)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, b.build(), 128)   // 128 = microphone
        else startForeground(NID, b.build())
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
                        Toast.makeText(applicationContext, "${Ai.NAME} is connected. Speak now.", Toast.LENGTH_SHORT).show()
                        greet()
                    }
                    else -> {
                        paint("#E5484D")
                        Toast.makeText(applicationContext, if (detail.isBlank()) "${Ai.NAME} could not connect. Tap the icon, then Reconnect." else detail, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
        override fun onUser(text: String) { main.post { chatUser(text); if (phase != "speaking") setPhase("thinking") } }
        override fun onModel(text: String) { main.post { chatModel(text); setPhase("speaking") } }
        override fun onTurnEnd() { main.post { chatEnd(); setPhase("listening") } }
        override fun onTool(id: String, name: String, args: JSONObject) { main.post { setPhase("thinking"); forwardTool(id, name, args) } }
        override fun onLevel(level: Float, speaking: Boolean) { main.post { pulse(level, speaking) } }
    }

    private fun startLive(store: Store) {
        val s = LiveSession(applicationContext, store.key, Ai.bubblePrompt(store.goal, digest(store), store.lang), store.voice, Ai.liveTools(), ev)
        live = s
        liveRef = s
        greeted = false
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
            state == "connecting" -> "Connecting"
            state != "live" -> "Offline"
            live?.muted == true -> "Muted"
            phase == "thinking" -> "Thinking…"
            phase == "speaking" -> "Speaking"
            else -> "Listening"
        }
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
        main.postDelayed({ try { live?.sendText("The learner just tapped you. Say hello in one short, warm, casual Hinglish sentence and ask what they want to know or revise.") } catch (_: Exception) { } }, 500)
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
                MotionEvent.ACTION_DOWN -> { snapAnim?.cancel(); downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8))) { moved = true; hideOpts() }
                    if (moved) {
                        lp.x = (startX + dx).toInt().coerceIn(-dp(10), screenW - w + dp(10))
                        lp.y = (startY + dy).toInt().coerceIn(dp(24), screenH - w - dp(24))
                        try { wm?.updateViewLayout(box, lp) } catch (_: Exception) { }
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) toggleOpts() else snapSide(box, lp)
                MotionEvent.ACTION_CANCEL -> if (moved) snapSide(box, lp)
            }
            true
        }
    }

    private var snapAnim: ValueAnimator? = null

    /** When the finger lets go, the orb slides to the nearest side edge: it never rests in the middle. */
    private fun snapSide(box: View, lp: WindowManager.LayoutParams) {
        val left = -dp(10); val right = screenW - bw + dp(10)
        val from = lp.x
        val to = if (from + bw / 2 < screenW / 2) left else right
        snapAnim?.cancel()
        val an = ValueAnimator.ofFloat(0f, 1f)
        an.duration = 260
        an.interpolator = OvershootInterpolator(0.8f)
        an.addUpdateListener { a ->
            lp.x = (from + (to - from) * (a.animatedValue as Float)).toInt()
            try { if (box.isAttachedToWindow) wm?.updateViewLayout(box, lp) } catch (_: Exception) { }
        }
        snapAnim = an
        an.start()
    }

    // ---------- Mute / Close ----------

    /** A pill button in the same style as the in-app AI sheet: orange gradient (main) or soft cream (second). */
    private fun chip(t: String, main: Boolean = true, click: () -> Unit): TextView {
        val c = TextView(this)
        c.text = t
        c.setTextColor(if (main) Color.WHITE else Color.parseColor("#2B1B10"))
        c.textSize = 14f
        c.setTypeface(c.typeface, android.graphics.Typeface.BOLD)
        c.gravity = Gravity.CENTER
        c.setPadding(dp(16), 0, dp(16), 0)
        c.background = if (main)
            GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(acc()[0], acc()[1])).apply { cornerRadius = dp(22).toFloat() }
        else GradientDrawable().apply { setColor(acc()[3]); cornerRadius = dp(22).toFloat(); setStroke(dp(1), acc()[2]) }
        c.setOnClickListener { click() }
        return c
    }

    /** Card colours follow the orb: [button 1, button 2, border, soft pill, card tint]. Connecting keeps the app's own orange. */
    private fun acc(): IntArray {
        val c = when (orbMode()) {
            "listening" -> arrayOf("#19C6D9", "#5B8CFF", "#BDEBF3", "#E9F9FC", "#F5FDFF")
            "thinking" -> arrayOf("#C471F5", "#8E5CF0", "#E3CBF8", "#F6EBFD", "#FBF5FF")
            "speaking" -> arrayOf("#F5A800", "#E8830C", "#F6DDA2", "#FFF4D6", "#FFFAEC")
            "muted" -> arrayOf("#A9BAD6", "#7F97C2", "#D3DCEB", "#EEF2F9", "#F6F8FC")
            "error" -> arrayOf("#FF5A6E", "#D90429", "#F7C5CC", "#FDECEE", "#FFF3F4")
            else -> arrayOf("#FF9A3D", "#FF6A00", "#F3DFCD", "#FFF1E6", "#FFF6EE")
        }
        return IntArray(5) { Color.parseColor(c[it]) }
    }

    private fun toggleOpts() { if (opts != null) hideOpts() else showOpts() }

    /** The card that opens beside the flower: the same look as the in-app AI sheet (white rounded card, flower, title, soft pills). */
    private fun showOpts() {
        val lp0 = bubbleLp ?: return
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(16), dp(14), dp(16), dp(16))
        card.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#FFFFFF"), acc()[4])).apply {
            cornerRadius = dp(28).toFloat(); setStroke(dp(1), acc()[2])
        }
        // top: flower + name + what it is doing
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val fl = FrameLayout(this)
        val im = ImageView(this)
        im.setImageResource(R.drawable.ai_assistant_icon)
        im.scaleType = ImageView.ScaleType.FIT_CENTER
        im.setPadding(dp(2), dp(2), dp(2), dp(2))
        fl.addView(im, FrameLayout.LayoutParams(-1, -1))
        top.addView(fl, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(11) })
        val tx = LinearLayout(this)
        tx.orientation = LinearLayout.VERTICAL
        val nm = TextView(this)
        nm.text = Ai.NAME
        nm.setTextColor(Color.parseColor("#2B1B10"))
        nm.textSize = 17f
        nm.typeface = android.graphics.Typeface.create(android.graphics.Typeface.SERIF, android.graphics.Typeface.NORMAL)
        tx.addView(nm)
        val st = TextView(this)
        st.text = when {
            state == "error" -> "Lost the connection"
            state != "live" -> "Connecting…"
            live?.muted == true -> "Muted"
            phase == "speaking" -> "Speaking"
            phase == "listening" -> "Listening"
            else -> "Ready, just talk"
        }
        st.setTextColor(Color.parseColor("#8A7A6C"))
        st.textSize = 12f
        tx.addView(st)
        top.addView(tx, LinearLayout.LayoutParams(0, -2, 1f))
        card.addView(top, LinearLayout.LayoutParams(-1, -2))
        // pills
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val mute = if (state == "error") chip("Reconnect") { hideOpts(); reconnect() }
        else if (state != "live") chip("Connecting…") { scheduleHide() }
        else chip(if (live?.muted == true) "Unmute" else "Mute") {
            val s = live
            if (s != null) {
                s.muted = !s.muted
                muteBtn?.text = if (s.muted) "Unmute" else "Mute"
                st.text = if (s.muted) "Muted" else "Listening"
                paint(if (s.muted) "#9A9A9A" else "#FF7A1A")
                refreshLabel()
            }
            scheduleHide()
        }
        muteBtn = mute
        row.addView(mute, LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginEnd = dp(8) })
        row.addView(chip("Close", false) { shutdown() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        val cw = dp(236)
        val lp = WindowManager.LayoutParams(cw, -2, type(), flags(), PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        card.measure(View.MeasureSpec.makeMeasureSpec(cw, View.MeasureSpec.EXACTLY), View.MeasureSpec.UNSPECIFIED)
        val onRight = lp0.x + bw / 2 > screenW / 2
        lp.x = if (onRight) (lp0.x - cw - dp(2)).coerceAtLeast(dp(6)) else (lp0.x + bw + dp(2)).coerceAtMost(screenW - cw - dp(6))
        lp.y = (lp0.y + (bw - card.measuredHeight) / 2).coerceIn(dp(24), screenH - card.measuredHeight - dp(24))
        try { wm?.addView(card, lp); opts = card } catch (e: Exception) { opts = null; return }
        card.alpha = 0f
        card.scaleX = 0.92f; card.scaleY = 0.92f
        card.pivotX = if (onRight) cw.toFloat() else 0f
        card.pivotY = card.measuredHeight / 2f
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(OvershootInterpolator(1.1f)).start()
        scheduleHide()
    }

    private val hider = Runnable { hideOpts() }
    private fun scheduleHide() { main.removeCallbacks(hider); main.postDelayed(hider, 5000) }

    private fun hideOpts() {
        main.removeCallbacks(hider)
        val o = opts ?: return
        opts = null; muteBtn = null
        try { if (o.isAttachedToWindow) wm?.removeViewImmediate(o) } catch (_: Exception) { }
    }

    // ---------- stop ----------

    private fun shutdown() {
        if (closing) return
        closing = true
        chatClose()
        hideOpts()
        val b = bubble
        bubble = null
        try { if (b != null && b.isAttachedToWindow) wm?.removeViewImmediate(b) } catch (_: Exception) { }
        try { live?.stop() } catch (_: Exception) { }
        live = null
        liveRef = null
        try { frames?.cancel() } catch (_: Exception) { }
        dropWeb()
        running = false
        try { stopForeground(true) } catch (_: Exception) { }
        stopSelf()
    }

    override fun onDestroy() {
        if (!closing) { closing = true; chatClose(); hideOpts(); try { bubble?.let { if (it.isAttachedToWindow) wm?.removeViewImmediate(it) } } catch (_: Exception) { }; try { live?.stop() } catch (_: Exception) { } }
        dropWeb()
        running = false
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
