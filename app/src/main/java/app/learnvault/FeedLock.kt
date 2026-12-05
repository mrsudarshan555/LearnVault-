package app.learnvault

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Study Mode, YouTube feed: every video thumbnail that is not for the goal gets a brown tile with a padlock on top of it.
 * The tile takes the tap, so the video cannot be opened. One small overlay window per locked thumbnail.
 * A tile that disappears from one scan (half-scrolled card, tree not ready) stays 350 ms before it goes, so the lock never flickers.
 * The real safety net is the block screen when a video still opens (see ReelWatcher.blockNow / holdStart).
 */
object FeedLock {
    class Item(val key: String, val channel: String, val title: String, val thumb: Rect)

    private val h = Handler(Looper.getMainLooper())
    private val views = ArrayList<View>()
    private var wm: WindowManager? = null
    private val DUR = Regex("^\\d+\\s*(second|minute|hour|day)s?(,.*)?$", RegexOption.IGNORE_CASE)

    fun any(): Boolean = views.isNotEmpty() || checks.isNotEmpty()

    /** Finds the video cards on screen ("Title - 5 minutes - Channel - 1M views - 2 days ago - play video"). */
    fun scan(root: AccessibilityNodeInfo, screenW: Int): List<Item> {
        val out = ArrayList<Item>()
        val budget = intArrayOf(900)
        walk(root, screenW, out, budget, 0)
        return out
    }

    private fun walk(n: AccessibilityNodeInfo?, w: Int, out: ArrayList<Item>, budget: IntArray, depth: Int) {
        if (n == null || budget[0] <= 0 || depth > 40) return
        budget[0]--
        val d = n.contentDescription?.toString() ?: ""
        if (d.length > 12 && d.contains(" - ") && n.isVisibleToUser) {
            val l = d.lowercase()
            if (l.endsWith("play video") || l.contains(" views") || l.contains(" watching")) {
                val r = Rect(); n.getBoundsInScreen(r)
                if (r.width() >= w * 0.4f && r.height() > 80) {
                    val parts = d.split(" - ")
                    var di = -1
                    for (i in 1 until parts.size) if (DUR.matches(parts[i].trim())) { di = i; break }
                    val title = (if (di > 0) parts.subList(0, di).joinToString(" - ") else parts[0]).trim()
                    val channel = (if (di > 0) parts.getOrNull(di + 1) else parts.getOrNull(1))?.trim() ?: ""
                    val thumb = Rect(r.left, r.top, r.right, minOf(r.bottom, r.top + r.width() * 9 / 16))
                    out.add(Item(title.lowercase().filter { it.isLetterOrDigit() }.take(100) + "|" + channel.lowercase().take(30), channel, title, thumb))
                    return      // everything inside this card is the same video
                }
            }
        }
        for (i in 0 until n.childCount) walk(n.getChild(i), w, out, budget, depth + 1)
    }

    private class Tile(c: Context) : View(c) {
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2B1600") }
        private val gold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5A623") }
        private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5A623"); style = Paint.Style.STROKE }
        private val hole = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2B1600") }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat(); val hh = height.toFloat()
            cv.drawRoundRect(RectF(0f, 0f, w, hh), 14f, 14f, bg)
            val u = Math.min(w, hh) / 9f
            val cx = w / 2f; val cy = hh / 2f - u * 1.2f
            ring.strokeWidth = u * 0.5f
            cv.drawArc(RectF(cx - u * 1.1f, cy - u * 1.9f, cx + u * 1.1f, cy + u * 0.3f), 180f, 180f, false, ring)
            cv.drawLine(cx - u * 1.1f, cy - u * 0.8f, cx - u * 1.1f, cy, ring)
            cv.drawLine(cx + u * 1.1f, cy - u * 0.8f, cx + u * 1.1f, cy, ring)
            cv.drawRoundRect(RectF(cx - u * 1.8f, cy - u * 0.1f, cx + u * 1.8f, cy + u * 2.6f), u * 0.4f, u * 0.4f, gold)
            cv.drawCircle(cx, cy + u, u * 0.34f, hole)
            cv.drawRect(cx - u * 0.14f, cy + u, cx + u * 0.14f, cy + u * 1.75f, hole)
        }
    }

    private class Check(c: Context) : View(c) {
        private val disc = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#2E9E4F") }
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE }
        private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(cv: Canvas) {
            val w = width.toFloat()
            val c = w / 2f
            val r = w / 2f - w * 0.06f
            edge.strokeWidth = w * 0.06f
            cv.drawCircle(c, c, r, disc)
            cv.drawCircle(c, c, r, edge)
            tick.strokeWidth = w * 0.11f
            val path = android.graphics.Path()
            path.moveTo(w * 0.27f, w * 0.52f)
            path.lineTo(w * 0.43f, w * 0.68f)
            path.lineTo(w * 0.74f, w * 0.34f)
            cv.drawPath(path, tick)
        }
    }

    private val checks = ArrayList<View>()
    private var shrinkSince = 0L
    private var lastRects: List<Rect> = emptyList()
    private var lastCtx: Context? = null
    private val again = Runnable {
        val c = lastCtx ?: return@Runnable
        try { sync(c, views, lastRects, true, true) { Tile(c) } } catch (e: Throwable) { }
        if (views.size > lastRects.size) scheduleAgain()
    }
    private fun scheduleAgain() { h.removeCallbacks(again); h.postDelayed(again, 380L) }

    private fun sync(ctx: Context, pool: ArrayList<View>, rects: List<Rect>, touchable: Boolean, opaque: Boolean, make: () -> View) {
        val m = wm ?: (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).also { wm = it }
        var drop = pool.size > rects.size
        if (pool === views) {
            if (drop) {
                val n = System.currentTimeMillis()
                if (shrinkSince == 0L) shrinkSince = n
                drop = n - shrinkSince >= 350L          // keep the extra tiles a moment: a card missing from one scan is not gone
            } else shrinkSince = 0L
        }
        if (drop) {
            while (pool.size > rects.size) { try { m.removeView(pool.removeAt(pool.size - 1)) } catch (e: Throwable) { } }
            if (pool === views) shrinkSince = 0L
        }
        for ((i, r) in rects.withIndex()) {
            var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            if (!touchable) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            val lp = WindowManager.LayoutParams(r.width(), r.height(), WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, flags,
                if (opaque) PixelFormat.OPAQUE else PixelFormat.TRANSLUCENT)
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = r.left; lp.y = r.top
            if (i < pool.size) m.updateViewLayout(pool[i], lp)
            else { val v = make(); m.addView(v, lp); pool.add(v) }
        }
    }

    /** Puts one tile on each rect (reusing windows, so scrolling just moves them). */
    fun show(ctx: Context, rects: List<Rect>) {
        h.post {
            try { lastCtx = ctx.applicationContext; lastRects = rects; sync(ctx, views, rects, true, true) { Tile(ctx) } } catch (e: Throwable) { }
            if (views.size > rects.size) scheduleAgain() else h.removeCallbacks(again)
        }
    }

    /** A green tick in the middle of each thumbnail that IS for the goal (it never takes a tap). */
    fun showChecks(ctx: Context, thumbs: List<Rect>) {
        val boxes = thumbs.map { t ->
            val d = Math.max(48, Math.min(t.width(), t.height()) * 22 / 100)
            Rect(t.centerX() - d / 2, t.centerY() - d / 2, t.centerX() + d / 2, t.centerY() + d / 2)
        }
        h.post { try { sync(ctx, checks, boxes, false, false) { Check(ctx) } } catch (e: Throwable) { } }
    }

    fun clear() {
        h.post {
            h.removeCallbacks(again); shrinkSince = 0L; lastRects = emptyList()
            val m = wm
            for (v in views) { try { m?.removeView(v) } catch (e: Throwable) { } }
            views.clear()
            for (v in checks) { try { m?.removeView(v) } catch (e: Throwable) { } }
            checks.clear()
        }
    }
}
