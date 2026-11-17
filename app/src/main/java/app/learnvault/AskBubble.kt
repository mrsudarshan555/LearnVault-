package app.learnvault

import android.animation.ValueAnimator
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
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
import android.view.WindowManager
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
        private const val CH = "lv_ask"
        private const val NID = 4412
    }

    private val main = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var density = 1f
    private var screenW = 0
    private var screenH = 0
    private var bubble: FrameLayout? = null
    private var bubbleLp: WindowManager.LayoutParams? = null
    private var ring: View? = null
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
            var n = 0
            for (i in a.length() - 1 downTo 0) {
                val x = a.optJSONObject(i) ?: continue
                val t = x.optString("title")
                if (t.isBlank()) continue
                sb.append("- ").append(t.take(80)).append(" | ").append(x.optString("topic")).append(" | ").append(x.optString("summary").replace('\n', ' ').take(220)).append('\n')
                if (++n >= 30) break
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
        override fun onUser(text: String) { }
        override fun onModel(text: String) { }
        override fun onTurnEnd() { }
        override fun onTool(id: String, name: String, args: JSONObject) { }
        override fun onLevel(level: Float, speaking: Boolean) { main.post { pulse(level, speaking) } }
    }

    private fun startLive(store: Store) {
        val s = LiveSession(applicationContext, store.key, Ai.bubblePrompt(store.goal, digest(store)), store.voice, JSONArray(), ev)
        live = s
        greeted = false
        state = "connecting"
        paint("#FFB020")
        s.start()
    }

    /** Colour of the ring and the edge of the icon: amber = connecting, orange = listening, grey = muted, red = could not connect. */
    private fun paint(hex: String) {
        val c = Color.parseColor(hex)
        (ring?.background as? GradientDrawable)?.setColor((c and 0x00FFFFFF) or 0x55000000)
        (disc?.background as? GradientDrawable)?.setStroke(dp(2), c)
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
        val r = ring ?: return
        val l = level.coerceIn(0f, 1f)
        val sc = 0.72f + (if (speaking) 0.28f * l.coerceAtLeast(0.35f) else 0.22f * l)
        r.animate().scaleX(sc).scaleY(sc).setDuration(90).start()
    }

    // ---------- the flower on the side ----------

    private fun attachBubble() {
        val w = dp(84)
        val box = FrameLayout(this)
        val rg = View(this)
        rg.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.parseColor("#55FF7A1A")) }
        rg.scaleX = 0.72f; rg.scaleY = 0.72f
        box.addView(rg, FrameLayout.LayoutParams(w, w))
        val d = FrameLayout(this)
        d.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE); setStroke(dp(2), Color.parseColor("#FF7A1A")) }
        val img = ImageView(this)
        img.setImageResource(R.drawable.widget_logo)
        img.scaleType = ImageView.ScaleType.FIT_CENTER
        img.setPadding(dp(9), dp(9), dp(9), dp(9))
        d.addView(img, FrameLayout.LayoutParams(-1, -1))
        box.addView(d, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.CENTER))
        ring = rg; disc = d; bubble = box

        val x1 = screenW - w + dp(10)
        val y1 = (screenH * 0.38f).toInt()
        val x0 = (screenW - w) / 2
        val y0 = screenH - dp(190)
        val lp = WindowManager.LayoutParams(w, w, type(), flags(), PixelFormat.TRANSLUCENT)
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
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startX = lp.x; startY = lp.y; moved = false }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX; val dy = e.rawY - downY
                    if (!moved && (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8))) { moved = true; hideOpts() }
                    if (moved) {
                        lp.x = (startX + dx).toInt().coerceIn(-dp(10), screenW - w + dp(10))
                        lp.y = (startY + dy).toInt().coerceIn(dp(24), screenH - w - dp(24))
                        try { wm?.updateViewLayout(box, lp) } catch (_: Exception) { }
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) toggleOpts()
            }
            true
        }
    }

    // ---------- Mute / Close ----------

    private fun chip(t: String, click: () -> Unit): TextView {
        val c = TextView(this)
        c.text = t
        c.setTextColor(Color.WHITE)
        c.textSize = 13f
        c.setTypeface(c.typeface, android.graphics.Typeface.BOLD)
        c.gravity = Gravity.CENTER
        c.setPadding(dp(14), 0, dp(14), 0)
        c.background = GradientDrawable().apply { setColor(Color.parseColor("#E6141210")); cornerRadius = dp(20).toFloat() }
        c.setOnClickListener { click() }
        return c
    }

    private fun toggleOpts() { if (opts != null) hideOpts() else showOpts() }

    private fun showOpts() {
        val lp0 = bubbleLp ?: return
        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        val mute = if (state == "error") chip("Reconnect") { hideOpts(); reconnect() }
        else if (state != "live") chip("Connecting…") { scheduleHide() }
        else chip(if (live?.muted == true) "Unmute" else "Mute") {
            val s = live
            if (s != null) {
                s.muted = !s.muted
                muteBtn?.text = if (s.muted) "Unmute" else "Mute"
                paint(if (s.muted) "#9A9A9A" else "#FF7A1A")
            }
            scheduleHide()
        }
        muteBtn = mute
        row.addView(mute, LinearLayout.LayoutParams(-2, dp(40)).apply { marginEnd = dp(8) })
        row.addView(chip("Close") { shutdown() }, LinearLayout.LayoutParams(-2, dp(40)))
        val lp = WindowManager.LayoutParams(-2, dp(40), type(), flags(), PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.START
        row.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        lp.x = (lp0.x - row.measuredWidth - dp(2)).coerceAtLeast(dp(4))
        lp.y = lp0.y + (dp(84) - dp(40)) / 2
        try { wm?.addView(row, lp); opts = row } catch (e: Exception) { opts = null; return }
        row.alpha = 0f
        row.animate().alpha(1f).setDuration(150).start()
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
        hideOpts()
        val b = bubble
        bubble = null
        try { if (b != null && b.isAttachedToWindow) wm?.removeViewImmediate(b) } catch (_: Exception) { }
        try { live?.stop() } catch (_: Exception) { }
        live = null
        running = false
        try { stopForeground(true) } catch (_: Exception) { }
        stopSelf()
    }

    override fun onDestroy() {
        if (!closing) { closing = true; hideOpts(); try { bubble?.let { if (it.isAttachedToWindow) wm?.removeViewImmediate(it) } } catch (_: Exception) { }; try { live?.stop() } catch (_: Exception) { } }
        running = false
        super.onDestroy()
    }
}
