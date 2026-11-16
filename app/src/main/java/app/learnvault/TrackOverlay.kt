package app.learnvault

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * The floating tracking panel, modelled on the Oppo Smart Sidebar:
 *  - a thin handle on the screen edge (drag it up / down to move it, tap it or pull it inwards to open),
 *  - a white rounded panel that slides out of the edge,
 *  - "Cut / Hide" slides the panel back into the edge as the handle. Tracking keeps running.
 *
 * Two small windows are used (handle OR panel), each only as big as what it shows, so every touch outside
 * them goes straight to the app underneath. Everything here runs on the main thread.
 * It lives inside CaptureService (the foreground service), so it dies with it: Stop tracking removes it completely.
 */
class TrackOverlay(private val ctx: Context, private val onStop: () -> Unit) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val store = Store(ctx)
    private val density = ctx.resources.displayMetrics.density
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop

    private val right get() = store.ovEdge != "left"
    private var handle: View? = null
    private var handleLp: WindowManager.LayoutParams? = null
    private var panel: View? = null
    private var panelLp: WindowManager.LayoutParams? = null

    /** True while the learner wants the panel open (as opposed to tucked in as the handle). */
    private var wantOpen = true
    /** False while the lock screen or a phone call is on: then no window is attached at all. */
    private var allowed = true
    private var shown = false
    private var busy = false          // a slide animation is running

    // panel parts that change
    private var nowIcon: KindIcon? = null
    private var nowTitle: TextView? = null
    private var nowSub: TextView? = null
    private var nowBar: BarView? = null
    private var nowPct: TextView? = null
    private var cGood: TextView? = null
    private var cMed: TextView? = null
    private var cUse: TextView? = null
    private var btnVideos: TextView? = null
    private var btnReels: TextView? = null
    private val counts = IntArray(3)
    private var countsBusy = false
    private var countsLater = false
    private var lastCountsAt = 0L

    private fun dp(v: Int) = (v * density + 0.5f).toInt()
    private fun dpf(v: Float) = v * density

    // ---------- lifecycle ----------

    fun show() {
        if (shown) return
        shown = true
        wantOpen = true
        Tracker.onOverlay = { main.post { refresh() } }
        val f = IntentFilter().apply { addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) }
        ctx.registerReceiver(screenReceiver, f)
        checkAllowed()
        sync(animate = true)
        scheduleCheck()
    }

    fun remove() {
        if (!shown) return
        shown = false
        Tracker.onOverlay = null
        main.removeCallbacksAndMessages(null)
        try { ctx.unregisterReceiver(screenReceiver) } catch (_: Exception) { }
        detach(handle); detach(panel); handle = null; panel = null
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            checkAllowed(); sync(false)
            if (i?.action == Intent.ACTION_SCREEN_OFF) main.removeCallbacks(checker) else scheduleCheck()
        }
    }

    // ---------- not over the lock screen / phone calls ----------

    /** Screen locked or a call is on => nothing is attached. Checked on screen events plus every 3 s while the screen is on. */
    private val checker = object : Runnable {
        override fun run() {
            if (!shown) return
            val before = allowed
            checkAllowed()
            if (before != allowed) sync(false)
            scheduleCheck()
        }
    }
    private fun scheduleCheck() {
        main.removeCallbacks(checker)
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
        if (pm.isInteractive) main.postDelayed(checker, 3000)
    }
    private fun checkAllowed() {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val locked = km.isKeyguardLocked
        val mode = am.mode
        val inCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_RINGTONE || mode == AudioManager.MODE_IN_COMMUNICATION
        allowed = !locked && !inCall
    }

    // ---------- windows ----------

    private fun type(): Int = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

    private fun baseFlags() = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

    private fun screenH(): Int { val m = android.util.DisplayMetrics(); @Suppress("DEPRECATION") wm.defaultDisplay.getMetrics(m); return m.heightPixels }
    private fun handleH() = dp(76)
    private fun handleW() = dp(22)
    private fun panelW() = dp(236)
    private val edgeGravity get() = Gravity.TOP or (if (right) Gravity.END else Gravity.START)
    /** +1 moves a view into the edge (off screen), whichever edge it is. */
    private val outSign get() = if (right) 1f else -1f

    private fun clampY(y: Int, h: Int): Int = y.coerceIn(dp(32), maxOf(dp(32), screenH() - h - dp(16)))
    private fun handleY(): Int = clampY((store.ovY * screenH()).toInt(), handleH())

    private fun detach(v: View?) { if (v != null && v.isAttachedToWindow) try { wm.removeViewImmediate(v) } catch (_: Exception) { } }

    /** Puts the right window on screen for the current state. */
    private fun sync(animate: Boolean) {
        if (!shown) return
        if (!allowed) { detach(handle); detach(panel); return }
        if (wantOpen) { if (panel?.isAttachedToWindow != true) attachPanel(animate); detach(handle) }
        else { if (handle?.isAttachedToWindow != true) attachHandle(animate); detach(panel) }
    }

    // ---------- handle ----------

    private fun attachHandle(animate: Boolean) {
        val v = buildHandle()
        val lp = WindowManager.LayoutParams(handleW(), handleH(), type(), baseFlags(), PixelFormat.TRANSLUCENT)
        lp.gravity = edgeGravity; lp.x = 0; lp.y = handleY()
        handleLp = lp; handle = v
        try { wm.addView(v, lp) } catch (e: Exception) { handle = null; return }
        if (animate) { v.translationX = outSign * handleW(); v.animate().translationX(0f).setDuration(220).setInterpolator(DecelerateInterpolator()).start() }
    }

    private fun buildHandle(): View {
        val box = FrameLayout(ctx)
        val pill = View(ctx)
        pill.background = GradientDrawable().apply { setColor(Color.parseColor("#F4F4F4")); cornerRadius = dpf(4f); setStroke(dp(1), Color.parseColor("#33000000")) }
        pill.elevation = dpf(3f)
        val plp = FrameLayout.LayoutParams(dp(7), dp(56), Gravity.CENTER_VERTICAL or (if (right) Gravity.END else Gravity.START))
        plp.setMargins(if (right) 0 else dp(2), 0, if (right) dp(2) else 0, 0)
        box.addView(pill, plp)
        box.setOnTouchListener(object : View.OnTouchListener {
            var downX = 0f; var downY = 0f; var startY = 0; var dragging = false; var done = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                val lp = handleLp ?: return true
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downX = e.rawX; downY = e.rawY; startY = lp.y; dragging = false; done = false }
                    MotionEvent.ACTION_MOVE -> {
                        if (done) return true
                        val dx = e.rawX - downX; val dy = e.rawY - downY
                        val inward = if (right) -dx else dx
                        if (!dragging && abs(dy) > slop && abs(dy) > abs(dx)) dragging = true
                        if (dragging) {
                            lp.y = clampY(startY + dy.toInt(), handleH())
                            try { wm.updateViewLayout(v, lp) } catch (_: Exception) { }
                        } else if (inward > dp(16) && abs(dx) > abs(dy)) {     // pulled inwards: open
                            done = true; openPanel()
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (dragging) store.ovY = lp.y.toFloat() / screenH()
                        else if (!done && abs(e.rawX - downX) < slop && abs(e.rawY - downY) < slop) { done = true; openPanel() }
                    }
                    MotionEvent.ACTION_CANCEL -> if (dragging) store.ovY = lp.y.toFloat() / screenH()
                }
                return true
            }
        })
        return box
    }

    // ---------- panel ----------

    private fun openPanel() { if (busy) return; wantOpen = true; main.post { sync(true) } }

    private fun closePanel() {
        val p = panel ?: return
        if (busy) return
        busy = true; wantOpen = false
        p.animate().translationX(outSign * (panelW() + dp(16))).alpha(0.6f).setDuration(200).setInterpolator(DecelerateInterpolator())
            .setListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(a: Animator) { busy = false; p.animate().setListener(null); detach(p); if (panel === p) panel = null; sync(true) }
                override fun onAnimationCancel(a: Animator) { busy = false }
            }).start()
    }

    private fun attachPanel(animate: Boolean) {
        val v = buildPanel()
        v.measure(View.MeasureSpec.makeMeasureSpec(panelW() + dp(16), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val h = v.measuredHeight
        val lp = WindowManager.LayoutParams(panelW() + dp(16), WindowManager.LayoutParams.WRAP_CONTENT, type(),
            baseFlags() or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH, PixelFormat.TRANSLUCENT)
        lp.gravity = edgeGravity; lp.x = 0
        lp.y = clampY(handleY() + handleH() / 2 - h / 2, h)
        panelLp = lp; panel = v
        try { wm.addView(v, lp) } catch (e: Exception) { panel = null; return }
        if (animate) { v.translationX = outSign * (panelW() + dp(16)); v.alpha = 0.6f; v.animate().translationX(0f).alpha(1f).setDuration(240).setInterpolator(DecelerateInterpolator()).start() }
        lastCountsAt = 0L
        refresh()
    }

    private fun label(t: String, sp: Float, bold: Boolean, color: Int): TextView = TextView(ctx).apply {
        text = t; setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        includeFontPadding = false
    }

    private fun buildPanel(): View {
        val ink = Color.parseColor("#14110F"); val grey = Color.parseColor("#7A746E")
        val outer = FrameLayout(ctx)
        outer.clipToPadding = false; outer.clipChildren = false
        outer.setPadding(dp(8), dp(8), dp(8), dp(8))
        val card = LinearLayout(ctx); card.orientation = LinearLayout.VERTICAL
        card.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dpf(26f) }
        card.elevation = dpf(10f)
        card.setPadding(dp(14), dp(14), dp(14), dp(12))
        outer.addView(card, FrameLayout.LayoutParams(panelW(), FrameLayout.LayoutParams.WRAP_CONTENT, if (right) Gravity.START else Gravity.END))
        // touching outside the panel (in another app) tucks it in, like the Smart Sidebar
        outer.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) { closePanel(); true } else false }

        // a. NOW
        val now = LinearLayout(ctx); now.orientation = LinearLayout.HORIZONTAL; now.gravity = Gravity.CENTER_VERTICAL
        val icon = KindIcon(ctx, density); nowIcon = icon
        now.addView(icon, LinearLayout.LayoutParams(dp(46), dp(46)))
        val col = LinearLayout(ctx); col.orientation = LinearLayout.VERTICAL
        val t = label("Waiting for a video", 13f, true, ink); t.maxLines = 1; t.ellipsize = android.text.TextUtils.TruncateAt.END; nowTitle = t
        val s = label("", 11f, false, grey); s.maxLines = 1; s.ellipsize = android.text.TextUtils.TruncateAt.END; nowSub = s
        col.addView(t); col.addView(s, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(3) })
        val bar = BarView(ctx, density); nowBar = bar
        col.addView(bar, LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(7) })
        now.addView(col, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(10) })
        card.addView(now)

        // counter: today's Good / Medium / Useless
        val cr = LinearLayout(ctx); cr.orientation = LinearLayout.HORIZONTAL
        fun cell(name: String, color: Int): TextView {
            val c = LinearLayout(ctx); c.orientation = LinearLayout.VERTICAL; c.gravity = Gravity.CENTER_HORIZONTAL
            val n = label("0", 17f, true, color)
            c.addView(n); c.addView(label(name, 10f, false, grey), LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(2) })
            cr.addView(c, LinearLayout.LayoutParams(0, -2, 1f)); return n
        }
        cGood = cell("Good", Color.parseColor("#2E9E5B")); cMed = cell("Medium", Color.parseColor("#D99A00")); cUse = cell("Useless", Color.parseColor("#E5484D"))
        card.addView(cr, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })

        // b. Start / Stop
        val stop = label("Stop tracking", 14f, true, Color.WHITE)
        stop.gravity = Gravity.CENTER
        stop.background = GradientDrawable().apply { setColor(Color.parseColor("#14110F")); cornerRadius = dpf(22f) }
        stop.setOnClickListener { main.post { onStop() } }   // not inside the click: stopping removes this very window
        card.addView(stop, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(12) })

        // c. what to track
        val row = LinearLayout(ctx); row.orientation = LinearLayout.HORIZONTAL
        val bv = chip("Videos") { toggle(true) }; btnVideos = bv
        val br = chip("Reels / Shorts") { toggle(false) }; btnReels = br
        row.addView(bv, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(4) })
        row.addView(br, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(4) })
        card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        paintChips()

        // c2. the same shortcuts as the home-screen widget: Ask / Link / Notes
        val row2 = LinearLayout(ctx); row2.orientation = LinearLayout.HORIZONTAL
        fun go(act: String?) {
            main.post {
                try {
                    val i = if (act == null) Intent(ctx, AskStartActivity::class.java)
                        else Intent(ctx, MainActivity::class.java).setAction(act).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Throwable) { }
            }
        }
        row2.addView(chip("Ask") { go(null) }, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = dp(3) })
        row2.addView(chip("Link") { go(LvWidget.ACT_LINK) }, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
        row2.addView(chip("Notes") { go(LvWidget.ACT_NOTES) }, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginStart = dp(3) })
        for (i in 0 until row2.childCount) row2.getChildAt(i).background = GradientDrawable().apply { setColor(Color.parseColor("#14110F0D")); cornerRadius = dpf(18f) }
        card.addView(row2, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        // d. Cut / Hide
        val hide = label("Cut / Hide", 13f, true, ink)
        hide.gravity = Gravity.CENTER
        hide.background = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dpf(20f); setStroke(dp(1), Color.parseColor("#2A14110F")) }
        hide.setOnClickListener { closePanel() }
        card.addView(hide, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(10) })
        return outer
    }

    private fun chip(t: String, click: () -> Unit): TextView = label(t, 12f, true, Color.BLACK).apply { gravity = Gravity.CENTER; setOnClickListener { click() } }

    private fun toggle(videos: Boolean) {
        val v = store.trkVideos; val r = store.trkReels
        // at least one of the two stays on, like in the "What should we track?" sheet
        if (videos) { if (!(v && !r)) store.trkVideos = !v } else { if (!(r && !v)) store.trkReels = !r }
        paintChips()
    }
    private fun paintChips() {
        fun paint(t: TextView?, on: Boolean) {
            t ?: return
            t.setTextColor(if (on) Color.WHITE else Color.parseColor("#14110F"))
            t.background = GradientDrawable().apply { cornerRadius = dpf(18f); if (on) setColor(Color.parseColor("#14110F")) else { setColor(Color.parseColor("#F1EFEC")) } }
        }
        paint(btnVideos, store.trkVideos); paint(btnReels, store.trkReels)
    }

    // ---------- live content (only redrawn when something changed, never on a timer) ----------

    private fun refresh() {
        if (!shown || panel?.isAttachedToWindow != true) return
        val st = NoteProgress.state
        val now = System.currentTimeMillis()
        val lingerOver = (st == NoteProgress.DONE || st == NoteProgress.PROBLEM) && now - NoteProgress.doneAt > 5000
        val idle = st == NoteProgress.IDLE || lingerOver
        if (idle) {
            nowIcon?.kind = -1; nowTitle?.text = "Waiting for a video"; nowSub?.text = if (Tracker.on) "Listening to your phone" else ""
            nowBar?.visible = false
        } else {
            nowIcon?.kind = NoteProgress.kind
            nowTitle?.text = NoteProgress.title.ifBlank { "Phone audio" }
            val kindName = if (NoteProgress.kind == 0) "Video" else "Reel / Short"
            nowSub?.text = if (st == NoteProgress.PROBLEM) NoteProgress.text else kindName + " · " + NoteProgress.seconds + " s · " + NoteProgress.text + (if (st == NoteProgress.WRITING) " " + NoteProgress.pct + "%" else "")
            nowBar?.visible = st != NoteProgress.PROBLEM; nowBar?.pct = NoteProgress.pct
            if (st == NoteProgress.DONE || st == NoteProgress.PROBLEM) main.postDelayed({ refresh() }, 5200)   // go back to "Waiting" once
        }
        nowIcon?.invalidate(); nowBar?.invalidate()
        paintChips()
        cGood?.text = counts[0].toString(); cMed?.text = counts[1].toString(); cUse?.text = counts[2].toString()
        loadCounts()
    }

    /** Counting today's notes reads the saved list, so it is done off the main thread and at most every 2 s. */
    private fun loadCounts() {
        val now = System.currentTimeMillis()
        if (countsBusy) return
        if (now - lastCountsAt < 2000) {      // too soon: look again once, so a late change is never missed
            if (!countsLater) { countsLater = true; main.postDelayed({ countsLater = false; lastCountsAt = 0L; loadCounts() }, 2000 - (now - lastCountsAt)) }
            return
        }
        countsBusy = true; lastCountsAt = now
        Thread {
            val c = try { store.todayCounts() } catch (e: Throwable) { null }
            main.post {
                countsBusy = false
                if (c != null && shown) {
                    val changed = !(c.contentEquals(counts)); System.arraycopy(c, 0, counts, 0, 3)
                    if (changed) { cGood?.text = c[0].toString(); cMed?.text = c[1].toString(); cUse?.text = c[2].toString() }
                }
            }
        }.start()
    }
}

/** Small rounded square with a play triangle (video) or a bolt (reel / short); a dash when nothing is happening. */
internal class KindIcon(ctx: Context, val d: Float) : View(ctx) {
    var kind = -1
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        p.style = Paint.Style.FILL
        p.color = when (kind) { 0 -> Color.parseColor("#E8F1FF"); 1 -> Color.parseColor("#FFF0DC"); else -> Color.parseColor("#F1EFEC") }
        c.drawRoundRect(RectF(0f, 0f, w, h), 13f * d, 13f * d, p)
        p.color = when (kind) { 0 -> Color.parseColor("#2F6BFF"); 1 -> Color.parseColor("#F08A00"); else -> Color.parseColor("#9A948E") }
        val path = Path()
        when (kind) {
            0 -> { path.moveTo(w * .40f, h * .30f); path.lineTo(w * .72f, h * .50f); path.lineTo(w * .40f, h * .70f); path.close(); c.drawPath(path, p) }
            1 -> { path.moveTo(w * .56f, h * .22f); path.lineTo(w * .34f, h * .54f); path.lineTo(w * .49f, h * .54f); path.lineTo(w * .44f, h * .78f); path.lineTo(w * .68f, h * .44f); path.lineTo(w * .52f, h * .44f); path.close(); c.drawPath(path, p) }
            else -> c.drawRoundRect(RectF(w * .32f, h * .47f, w * .68f, h * .53f), 3f * d, 3f * d, p)
        }
    }
}

/** Thin progress bar. */
internal class BarView(ctx: Context, val d: Float) : View(ctx) {
    var pct = 0
    var visible = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onDraw(c: Canvas) {
        if (!visible) return
        val w = width.toFloat(); val h = height.toFloat()
        p.color = Color.parseColor("#ECE9E5"); c.drawRoundRect(RectF(0f, 0f, w, h), h / 2, h / 2, p)
        p.color = if (pct >= 100) Color.parseColor("#2E9E5B") else Color.parseColor("#14110F")
        c.drawRoundRect(RectF(0f, 0f, w * pct.coerceIn(0, 100) / 100f, h), h / 2, h / 2, p)
    }
}
