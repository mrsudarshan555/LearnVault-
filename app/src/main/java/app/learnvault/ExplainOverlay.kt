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
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONObject

/**
 * LearnVault Draw Board overlay (ported from Jarvis ExplainOverlay, re-themed to LearnVault):
 * slides up a 68%-height bottom sheet over any app for interactive diagrams, charts, timelines, flows, and quizzes.
 */
class ExplainOverlay(
    private val ctx: Context,
    private val onEvent: (String) -> Unit,
    private val onClosed: () -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private var frame: FrameLayout? = null
    private var web: WebView? = null
    private var ready = false
    private var pending: String? = null
    private var sheetHeight = 0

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

    /** [payloadJson] is {"mode":"draw","payload":{...}}. A second call while open replaces the drawing. */
    @SuppressLint("SetJavaScriptEnabled")
    fun show(payloadJson: String): Boolean {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { show(payloadJson) }
            return canOverlay()
        }
        if (frame != null) {
            deliver(payloadJson)
            return true
        }
        if (!canOverlay()) return false
        val dm = ctx.resources.displayMetrics
        sheetHeight = (dm.heightPixels * 0.68f).toInt().coerceAtLeast((320 * dm.density).toInt())

        val f = FrameLayout(ctx)
        f.setBackgroundColor(Color.TRANSPARENT)

        val w = try { WebView(ctx) } catch (_: Exception) { return false }
        w.setBackgroundColor(Color.TRANSPARENT)
        w.setLayerType(View.LAYER_TYPE_HARDWARE, null)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.allowFileAccess = true
        w.settings.cacheMode = WebSettings.LOAD_DEFAULT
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
            sheetHeight,
            windowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL }

        try {
            wm.addView(f, lp)
        } catch (_: Throwable) {
            try { w.destroy() } catch (_: Exception) {}
            return false
        }
        frame = f
        web = w
        ready = false
        pending = payloadJson

        f.translationY = sheetHeight.toFloat()
        f.animate().translationY(0f).setDuration(220).start()
        w.loadUrl("file:///android_asset/draw/board.html")
        return true
    }

    fun hide() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { hide() }
            return
        }
        val f = frame ?: return
        val w = web
        frame = null
        web = null
        ready = false
        pending = null
        try {
            f.animate().translationY(sheetHeight.toFloat()).setDuration(180).withEndAction {
                try { wm.removeView(f) } catch (_: Exception) {}
                try { f.removeAllViews(); w?.destroy() } catch (_: Exception) {}
            }.start()
        } catch (_: Exception) {
            try { wm.removeView(f) } catch (_: Exception) {}
            try { f.removeAllViews(); w?.destroy() } catch (_: Exception) {}
        }
        onClosed()
    }

    fun showLookResult(payload: JSONObject) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { showLookResult(payload) }
            return
        }
        if (frame == null) return
        deliver(JSONObject()
            .put("mode", "lookResult")
            .put("payload", payload)
            .toString())
    }

    private fun deliver(payloadJson: String) {
        val w = web ?: return
        if (!ready) {
            pending = payloadJson
            return
        }
        val js = "try{window.postMessage({__stonicx:1,board:" + payloadJson + "},'*')}catch(e){}"
        try { w.evaluateJavascript(js, null) } catch (_: Exception) {}
    }

    private fun handle(json: String) {
        val type = try { JSONObject(json).optString("type") } catch (_: Exception) { return }
        when (type) {
            "ready" -> {
                ready = true
                val p = pending
                pending = null
                if (p != null) deliver(p)
            }
            "close" -> hide()
            else -> try { onEvent(json) } catch (_: Exception) {}
        }
    }

    inner class HostBridge {
        @JavascriptInterface
        fun post(json: String) {
            main.post { handle(json) }
        }
    }
}
