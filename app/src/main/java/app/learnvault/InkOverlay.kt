package app.learnvault

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONArray
import org.json.JSONObject

/**
 * LearnVault Ink layer (ported from Jarvis InkOverlay, re-themed to LearnVault):
 * one full-screen, see-through, touch-through WebView over whatever app is open.
 * Draws the LearnVault orb, speech bubble, reticle cursor, screen marks, and rich visual cards (assets/ink/ink.js).
 */
class InkOverlay(
    private val ctx: Context,
    private val onClosed: () -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var frame: FrameLayout? = null
    private var web: WebView? = null
    private var ready = false
    private val pending = ArrayList<String>()
    private val hitViews = HashMap<String, View>()
    private var dragX = 0f
    private var dragY = 0f

    val isShowing: Boolean get() = frame != null

    private fun windowType(): Int {
        if (ctx is ReelWatcher) return WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        return if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun canOverlay(): Boolean {
        if (ctx is ReelWatcher) return true
        return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)
    }

    /** [json] is one ink command, e.g. {"op":"explain","title":"...","lines":["..."]}. */
    @SuppressLint("SetJavaScriptEnabled")
    fun run(json: String): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { run(json) }
            return canOverlay()
        }
        if (frame != null) {
            send(json)
            return true
        }
        if (!canOverlay()) return false
        val f = FrameLayout(ctx)
        f.setBackgroundColor(Color.TRANSPARENT)
        val w = try { WebView(ctx) } catch (_: Exception) { return false }
        w.setBackgroundColor(Color.TRANSPARENT)
        w.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        w.settings.javaScriptEnabled = true
        w.settings.allowFileAccess = true
        w.isVerticalScrollBarEnabled = false
        w.overScrollMode = View.OVER_SCROLL_NEVER
        w.addJavascriptInterface(HostBridge(), "StonicHost")
        w.webViewClient = object : WebViewClient() {
            @android.annotation.TargetApi(26)
            override fun onRenderProcessGone(view: WebView?, detail: RenderProcessGoneDetail?): Boolean {
                main.post { hide() }
                return true
            }
        }
        f.addView(w, FrameLayout.LayoutParams(-1, -1))

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            windowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        try {
            wm.addView(f, lp)
        } catch (_: Throwable) {
            try { w.destroy() } catch (_: Exception) {}
            return false
        }
        frame = f
        web = w
        ready = false
        pending.clear()
        val dm = ctx.resources.displayMetrics
        val sbId = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        val navId = ctx.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        val top = if (sbId > 0) ctx.resources.getDimensionPixelSize(sbId) / dm.density else 28f
        val bottom = if (navId > 0) ctx.resources.getDimensionPixelSize(navId) / dm.density else 20f
        pending.add("{\"op\":\"insets\",\"top\":${top.toInt()},\"bottom\":${(bottom + 8f).toInt()}}")
        pending.add(json)
        w.loadUrl("file:///android_asset/ink/ink.html")
        return true
    }

    fun marksOff() {
        if (frame != null) main.post { send("{\"op\":\"marks_off\"}") }
    }

    private fun clearHits() {
        for (v in hitViews.values) try { wm.removeView(v) } catch (_: Exception) {}
        hitViews.clear()
    }

    private fun hitParams(r: IntArray): WindowManager.LayoutParams {
        val lp = WindowManager.LayoutParams(
            maxOf(1, r[2]), maxOf(1, r[3]),
            windowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        lp.x = r[0]
        lp.y = r[1]
        return lp
    }

    private fun dragListener(id: String): View.OnTouchListener = View.OnTouchListener { _, ev ->
        val d = ctx.resources.displayMetrics.density
        val q = JSONObject.quote(id)
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragX = ev.rawX
                dragY = ev.rawY
                send("{\"op\":\"dragstart\",\"id\":$q}")
                true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = Math.round((ev.rawX - dragX) / d * 10f) / 10.0
                val dy = Math.round((ev.rawY - dragY) / d * 10f) / 10.0
                send("{\"op\":\"drag\",\"id\":$q,\"dx\":$dx,\"dy\":$dy}")
                true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                send("{\"op\":\"dragend\"}")
                true
            }
            else -> false
        }
    }

    private fun setHits(arr: JSONArray?) {
        if (frame == null) return
        val d = ctx.resources.displayMetrics.density
        val want = HashMap<String, IntArray>()
        if (arr != null) for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id")
            if (id.isEmpty()) continue
            want[id] = intArrayOf(
                (o.optDouble("x") * d).toInt(),
                (o.optDouble("y") * d).toInt(),
                (o.optDouble("w") * d).toInt(),
                (o.optDouble("h") * d).toInt()
            )
        }
        val it = hitViews.entries.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (!want.containsKey(e.key)) {
                try { wm.removeView(e.value) } catch (_: Exception) {}
                it.remove()
            }
        }
        for ((id, r) in want) {
            val lp = hitParams(r)
            val v = hitViews[id]
            if (v == null) {
                val nv = View(ctx)
                nv.setBackgroundColor(Color.TRANSPARENT)
                if (id.startsWith("d:")) nv.setOnTouchListener(dragListener(id))
                else nv.setOnClickListener { send("{\"op\":\"tap\",\"id\":" + JSONObject.quote(id) + "}") }
                try {
                    wm.addView(nv, lp)
                    hitViews[id] = nv
                } catch (_: Throwable) {}
            } else {
                try { wm.updateViewLayout(v, lp) } catch (_: Throwable) {}
            }
        }
    }

    fun hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { hide() }
            return
        }
        val f = frame ?: return
        clearHits()
        val w = web
        frame = null
        web = null
        ready = false
        pending.clear()
        try { wm.removeView(f) } catch (_: Exception) {}
        try { f.removeAllViews(); w?.destroy() } catch (_: Exception) {}
        onClosed()
    }

    private fun send(json: String) {
        val w = web ?: return
        if (!ready) {
            pending.add(json)
            return
        }
        val js = "try{StonicInk.cmd(" + JSONObject.quote(json) + ")}catch(e){}"
        try { w.evaluateJavascript(js, null) } catch (_: Exception) {}
    }

    private fun handle(json: String) {
        val type = try { JSONObject(json).optString("type") } catch (_: Exception) { return }
        when (type) {
            "ready" -> {
                ready = true
                val list = ArrayList(pending)
                pending.clear()
                for (p in list) send(p)
            }
            "hits" -> setHits(try { JSONObject(json).optJSONArray("rects") } catch (_: Exception) { null })
            "empty" -> { ScreenExplain.setActive(false); hide() }
        }
    }

    inner class HostBridge {
        @JavascriptInterface
        fun post(json: String) {
            main.post { handle(json) }
        }
    }
}
