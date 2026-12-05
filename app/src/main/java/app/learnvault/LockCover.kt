package app.learnvault

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * The "locked" cover: a dark brown screen with a padlock, drawn at once by the accessibility service so a blocked video / app / home screen
 * is hidden the moment it appears (no waiting for Back / Home / the focus screen to arrive). By default it never takes touches;
 * with touchable = true (YouTube Study Mode) it swallows taps like Regain's block screen, so the video behind it cannot be opened.
 */
object LockCover {
    private val h = Handler(Looper.getMainLooper())
    private var view: View? = null
    private var wm: WindowManager? = null
    private val hideRun = Runnable { hide() }

    private class V(c: Context, val line1: String, val line2: String) : View(c) {
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2B1600") }
        private val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5A623") }
        private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2B1600") }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5A623"); style = Paint.Style.STROKE }
        private val t1 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
        private val t2 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#C9B79C"); textAlign = Paint.Align.CENTER }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val hh = height.toFloat()
            cv.drawRect(0f, 0f, w, hh, bg)
            val u = Math.min(w, hh) / 10f               // padlock unit
            val cx = w / 2f; val cy = hh / 2f - u
            ring.strokeWidth = u * 0.55f
            cv.drawArc(RectF(cx - u * 1.3f, cy - u * 2.3f, cx + u * 1.3f, cy + u * 0.3f), 180f, 180f, false, ring)   // shackle
            cv.drawLine(cx - u * 1.3f, cy - u, cx - u * 1.3f, cy, ring)
            cv.drawLine(cx + u * 1.3f, cy - u, cx + u * 1.3f, cy, ring)
            cv.drawRoundRect(RectF(cx - u * 2.1f, cy - u * 0.1f, cx + u * 2.1f, cy + u * 3.1f), u * 0.5f, u * 0.5f, gold)  // body
            cv.drawCircle(cx, cy + u * 1.2f, u * 0.4f, hole)
            cv.drawRect(cx - u * 0.17f, cy + u * 1.2f, cx + u * 0.17f, cy + u * 2.1f, hole)
            t1.textSize = u * 0.62f; t2.textSize = u * 0.42f
            cv.drawText(line1, cx, cy + u * 4.6f, t1)
            if (line2.isNotEmpty()) cv.drawText(line2, cx, cy + u * 5.5f, t2)
        }
    }

    /** Shows the cover now and removes it by itself after [ms]. Safe to call again while it is up. */
    fun show(ctx: Context, line1: String, line2: String = "", ms: Long = 1200L, sound: Boolean = true, touchable: Boolean = false) {
        h.post {
            try {
                h.removeCallbacks(hideRun)
                if (view == null) {
                    val m = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    val v = V(ctx, line1, line2)
                    val lp = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            (if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                        PixelFormat.OPAQUE
                    )
                    lp.gravity = Gravity.TOP or Gravity.START
                    m.addView(v, lp)
                    wm = m; view = v
                    if (sound) FocusSfx.play(ctx, "snap")
                }
                h.postDelayed(hideRun, ms)
            } catch (e: Throwable) { view = null }
        }
    }

    fun hide() {
        h.post {
            h.removeCallbacks(hideRun)
            val v = view
            view = null
            if (v != null) { try { wm?.removeView(v) } catch (e: Throwable) { } }
        }
    }
}
