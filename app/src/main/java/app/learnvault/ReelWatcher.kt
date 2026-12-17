package app.learnvault

import android.accessibilityservice.AccessibilityService
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.ContextCompat

/**
 * Tells the app when a new reel / short starts and when it ends, by looking at the reel player on screen.
 * It reads only the reel's own caption and name, only in five apps, only on this phone, never passwords or messages.
 */
class ReelWatcher : AccessibilityService() {
    private val h = Handler(Looper.getMainLooper())
    private var pkg = ""
    private var inReel = false
    private var curKey = ""      // title key of the reel that is open now
    private var candKey = ""     // title key that is waiting to prove it is a new reel
    private var candSince = 0L
    private var inAd = false
    private var scrollN = 0
    private var lastScrollAt = 0L
    private var queued = false
    private var scrollAtStart = -1
    private var pollQueued = false
    private val seen = LinkedHashMap<String, Long>()   // reels already counted lately: coming back to one does not make a second note
    private var enabledAt = 0L
    private var enabled = true
    @Volatile private var lastPkg = ""
    @Volatile private var lastPkgAt = 0L
    @Volatile private var screenOn = false
    /** When the phone was last unlocked. For 3 seconds after it, a system-UI or unreadable front window is treated as the home screen, not as "unknown". */
    @Volatile private var unlockAt = 0L
    private var lockQueued = false
    private var rxOn = false
    // ---- goal guard ----
    private var inVideo = false             // a YouTube video page (not a short) is open
    private var vPollQueued = false
    private var curItem = ""                // key of the reel / video the verdict below belongs to
    private var curV: GoalGuard.V? = null   // verdict for it; null = not known yet
    private var lastTickAt = 0L
    private var lastBlockAt = 0L
    private var gMode = 0
    private var gModeAt = 0L
    // ---- focus gate (channel allowlist, websites, feeds) ----
    private var gateSig = ""
    private var gateAt = 0L
    private var gateScanAt = 0L
    private var gateView: View? = null
    // Regain's way: besides the events, the screen is also looked at every 900 ms while a Focus session runs
    // (events are sometimes missed: a page that finishes loading, a tab switch inside the browser). It stops by itself when Focus ends.
    private var gatePolling = false
    private val gatePoll = object : Runnable {
        override fun run() {
            gatePolling = false
            try {
                val me = this@ReelWatcher
                if (!screenOn || !FocusGuard.active(me)) { bubbleClose(); grayHide(); return }
                if (FocusGuard.gray(me)) grayShow() else grayHide()
                Heartbeat.beat(me)
                bubbleShow()
                multiCheck()
                if (!(FocusGuard.webList(me) || FocusGuard.social(me) || FocusGuard.ytList(me) || FocusGuard.yhome(me) ||
                        FocusGuard.adult(me) || StudyAllow.hasBlockedChannels(me) || FocusGuard.groupSites(me))) { gateEnsurePoll(); return }
                val root = rootInActiveWindow
                val pk = root?.packageName?.toString() ?: ""
                if (root != null && (BrowserGuard.isBrowser(pk) || SocialGuard.isSocial(pk))) focusGate(pk, root)
            } catch (e: Throwable) { }
            gateEnsurePoll()
        }
    }
    private fun gateEnsurePoll() { if (!gatePolling) { gatePolling = true; h.postDelayed(gatePoll, 900L) } }
    private val gateHide = Runnable { gateClose() }

    // ---- active-blocks bubble (Regain: ActiveBlocksFloatingButtonService) ----
    // A small floating button while Focus runs. Tap: the list of rules that are on, for a few seconds.
    private var bubbleView: TextView? = null
    private var bubbleOpen = false
    private val bubbleCollapse = Runnable { bubbleSet(false) }

    private fun bubbleRules(): String {
        val o = FocusGuard.status(this)
        val l = ArrayList<String>()
        if (o.optBoolean("strict")) l.add("Strict mode")
        if (FocusGuard.yt(this)) l.add("YouTube Study Mode")
        if (FocusGuard.ytList(this)) l.add("Only my YouTube channels")
        if (StudyAllow.hasBlockedChannels(this)) l.add("Blocked YouTube channels")
        if (FocusGuard.yhome(this)) l.add("YouTube Home closed")
        if (FocusGuard.webList(this)) l.add("Only my websites")
        if (FocusGuard.social(this)) l.add("Close feeds")
        if (FocusGuard.adult(this)) l.add("Adult sites closed")
        if (FocusGuard.multi(this)) l.add("Split screen and popups closed")
        if (FocusGuard.homeOn(this)) l.add("Home screen blocked")
        if (FocusGuard.qsOn(this)) l.add("Quick Settings blocked")
        if (o.optBoolean("study")) l.add("Study apps only")
        val left = (o.optLong("until", 0L) - System.currentTimeMillis()) / 60000L
        val head = "Focus is on" + (if (left > 0) " · $left min left" else "")
        return if (l.isEmpty()) head else head + "\n" + l.joinToString("\n") { "• $it" }
    }

    private fun bubbleSet(open: Boolean) {
        bubbleOpen = open
        val v = bubbleView ?: return
        v.text = if (open) bubbleRules() else "Focus"
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).updateViewLayout(v, v.layoutParams) } catch (e: Throwable) { }
        h.removeCallbacks(bubbleCollapse)
        if (open) h.postDelayed(bubbleCollapse, 5000L)
    }

    private fun bubbleShow() {
        if (bubbleView != null) return
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val tv = TextView(this)
            tv.text = "Focus"
            tv.setTextColor(Color.WHITE)
            tv.textSize = 12f
            tv.typeface = Typeface.DEFAULT_BOLD
            tv.setPadding(26, 14, 26, 14)
            val bg = GradientDrawable()
            bg.setColor(0xE61F6F55.toInt()); bg.cornerRadius = 40f
            tv.background = bg
            tv.setOnClickListener { bubbleSet(!bubbleOpen) }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT)
            lp.gravity = Gravity.TOP or Gravity.END
            lp.y = (resources.displayMetrics.heightPixels * 0.18f).toInt()
            wm.addView(tv, lp)
            bubbleView = tv
        } catch (e: Throwable) { bubbleView = null }
    }

    // ---- grayscale while focusing (Curbox's overlay way: a see-through gray layer fades the colours) ----
    private var grayView: View? = null
    private fun grayShow() {
        if (grayView != null) return
        try {
            val v = View(this).apply { setBackgroundColor(Color.argb(150, 128, 128, 128)) }
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(v, lp)
            grayView = v
        } catch (e: Throwable) { grayView = null }
    }
    private fun grayHide() {
        val v = grayView ?: return
        grayView = null
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Throwable) { }
    }

    private fun bubbleClose() {
        h.removeCallbacks(bubbleCollapse)
        val v = bubbleView ?: return
        bubbleView = null; bubbleOpen = false
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Throwable) { }
    }

    // ---- split screen / floating window / picture-in-picture ----
    private var multiAt = 0L
    private fun multiCheck() {
        if (!FocusGuard.multi(this)) return
        val ws = try { windows } catch (e: Throwable) { null }
        if (ws == null || ws.isEmpty()) return
        // दो अलग ऐप (system के dialog, share sheet, permission और अपनी ऐप गिनती में नहीं) एक साथ दिखें = split screen या तैरती window
        val pk = HashSet<String>()
        var pip = false
        for (w in ws) {
            if (w.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue
            if (android.os.Build.VERSION.SDK_INT >= 26 && w.isInPictureInPictureMode) { pip = true; continue }
            val n = try { w.root?.packageName?.toString() } catch (e: Throwable) { null } ?: continue
            if (n == packageName || n == "android" || n == "com.android.systemui" || n.contains("permissioncontroller") ||
                n.contains("packageinstaller") || n.contains("inputmethod") || n.contains("keyboard")) continue
            pk.add(n)
        }
        if (pk.size < 2 && !pip) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - multiAt < 2500L) return
        multiAt = now
        gateBlock("Split screen and floating windows are closed during focus")
        try { performGlobalAction(GLOBAL_ACTION_HOME) } catch (e: Throwable) { }
    }

    // ---- daily app limits (AppLimits) ----
    // A limited app that has used up today's minutes gets a full-screen cover that takes the taps. Regain: wait 7 s, then "5 more minutes".
    private var limView: View? = null
    private var limPkg = ""
    private var limPolling = false
    private val limPoll = object : Runnable {
        override fun run() {
            limPolling = false
            try {
                if (!screenOn || !AppLimits.any(this@ReelWatcher)) { limitClose(); return }
                val pk = rootInActiveWindow?.packageName?.toString() ?: ""
                if (pk.isNotEmpty() && !limitCheck(pk) && pk != packageName) {
                    val w = AppLimits.preWarn(this@ReelWatcher, pk)
                    if (w != null) Toast.makeText(this@ReelWatcher, w, Toast.LENGTH_LONG).show()
                }
            } catch (e: Throwable) { }
            limitEnsurePoll()
        }
    }
    private fun limitEnsurePoll() { if (!limPolling) { limPolling = true; h.postDelayed(limPoll, 5000L) } }

    /** true = इस ऐप की सीमा पूरी है और cover दिखा दिया गया. */
    private fun limitCheck(p: String): Boolean {
        if (p.isEmpty() || p == packageName || p == "com.android.systemui") return false
        if (AppLimits.limited(this, p) && AppLimits.exceeded(this, p)) { limitShow(p); return true }
        if (limView != null && p != limPkg) limitClose()
        return false
    }

    private fun limitShow(p: String) {
        if (limView != null && limPkg == p) return
        limitClose()
        limPkg = p
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() } catch (e: Throwable) { p }
        RLog.add("app limit reached: $p")
        h.post {
            try {
                val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                val box = LinearLayout(this)
                box.orientation = LinearLayout.VERTICAL
                box.gravity = Gravity.CENTER
                box.setBackgroundColor(0xF2101010.toInt())
                box.setPadding(48, 48, 48, 48)
                val t1 = TextView(this)
                t1.text = "Daily limit reached"
                t1.setTextColor(0xFFF5A623.toInt()); t1.textSize = 20f; t1.typeface = Typeface.DEFAULT_BOLD; t1.gravity = Gravity.CENTER
                val t2 = TextView(this)
                t2.text = "You have used your time for $label today."
                t2.setTextColor(Color.WHITE); t2.textSize = 15f; t2.gravity = Gravity.CENTER; t2.setPadding(0, 18, 0, 28)
                val close = Button(this)
                close.text = "Close $label"
                close.setOnClickListener { limitClose(); try { performGlobalAction(GLOBAL_ACTION_HOME) } catch (e: Throwable) { } }
                val more = Button(this)
                more.isEnabled = false
                more.text = "${AppLimits.EXTRA_MIN} more minutes (${AppLimits.WAIT_SEC})"
                more.setOnClickListener { AppLimits.addExtra(this, p); limitClose() }
                box.addView(t1); box.addView(t2); box.addView(close); box.addView(more)
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT)
                wm.addView(box, lp)
                limView = box
                var left = AppLimits.WAIT_SEC
                val tick = object : Runnable {
                    override fun run() {
                        if (limView !== box) return
                        left--
                        if (left <= 0) { more.isEnabled = true; more.text = "${AppLimits.EXTRA_MIN} more minutes" }
                        else { more.text = "${AppLimits.EXTRA_MIN} more minutes ($left)"; h.postDelayed(this, 1000L) }
                    }
                }
                h.postDelayed(tick, 1000L)
            } catch (e: Throwable) { limView = null }
        }
    }

    private fun limitClose() {
        val v = limView ?: return
        limView = null; limPkg = ""
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Throwable) { }
    }
    // ---- mindful launch ----
    private var mView: View? = null
    private var mPkg = ""
    private var mTick: Runnable? = null
    private var mBreath: BreathView? = null

    /** Screen on / unlocked: the phone lock checks the rules each time the learner comes back to the phone. */
    private val screenRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            when (i?.action) {
                Intent.ACTION_SCREEN_OFF -> { screenOn = false; stopLockTick(); leave(); mindfulClose() }
                Intent.ACTION_SCREEN_ON -> { screenOn = true; startLockTick(); burst(0, 150, 400, 800, 1500, 3000) }
                Intent.ACTION_USER_PRESENT -> { screenOn = true; unlockAt = System.currentTimeMillis(); startLockTick(); burst(0, 25, 50, 75, 100, 125, 150, 180, 210, 250, 300, 400, 500, 650, 900, 1300, 2000, 3000) }
            }
        }
    }

    /** Sent by StudyLock after a rule changes, so "lock now" does not wait for the next 10 second tick. */
    private val lockRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { if (i?.action == StudyLock.ACTION_CHECK) scheduleLock(10) }
    }

    private val lockTick = object : Runnable {
        override fun run() {
            if (!screenOn) return
            tryLock()
            // while a rule is really on, look every 0.3 second; otherwise only now and then
            val wait = if (StudyLock.activeNow(this@ReelWatcher)) 300L else 15_000L
            h.postDelayed(this, wait)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        connected = true
        instance = this
        LockService.sync(this)
        screenOn = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive == true
        if (!rxOn) {
            var ok = false
            try {
                ContextCompat.registerReceiver(this, screenRx, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_ON)
                    addAction(Intent.ACTION_SCREEN_OFF)
                    addAction(Intent.ACTION_USER_PRESENT)
                }, ContextCompat.RECEIVER_NOT_EXPORTED)
                ok = true
            } catch (e: Exception) { }
            try {
                ContextCompat.registerReceiver(this, lockRx, IntentFilter(StudyLock.ACTION_CHECK), ContextCompat.RECEIVER_NOT_EXPORTED)
            } catch (e: Exception) { }
            if (ok) rxOn = true
        }
        if (screenOn) startLockTick()
        burst(900, 2500)
    }

    override fun onInterrupt() { leave(); mindfulClose(); grayHide() }
    override fun onDestroy() {
        grayHide()
        connected = false
        if (instance === this) instance = null
        ScreenExplain.onServiceDown()
        mindfulClose()
        super.onDestroy()
    }
    override fun onUnbind(intent: Intent?): Boolean {
        connected = false
        if (instance === this) instance = null
        ScreenExplain.onServiceDown()
        leave()
        mindfulClose()
        gateClose()
        limitClose(); h.removeCallbacks(limPoll); limPolling = false
        bubbleClose(); h.removeCallbacks(bubbleCollapse)
        if (FocusGuard.active(this)) Heartbeat.warn(this)
        h.removeCallbacks(gatePoll); gatePolling = false
        h.removeCallbacks(lockTick)
        if (rxOn) {
            try { unregisterReceiver(screenRx) } catch (e: Exception) { }
            try { unregisterReceiver(lockRx) } catch (e: Exception) { }
            rxOn = false
        }
        return super.onUnbind(intent)
    }

    private fun startLockTick() {
        h.removeCallbacks(lockTick)
        if (screenOn) h.postDelayed(lockTick, 300)
    }

    private fun stopLockTick() { h.removeCallbacks(lockTick) }

    private fun tryLock() {
        if (!screenOn) return
        val fb = lastPkg   // last app that came to the front; used only when the front app's screen cannot be read
        val fresh = System.currentTimeMillis() - unlockAt < 3000
        try { StudyLock.lockNow(this, fb, fresh) } catch (e: Throwable) { }
    }

    /** After an unlock, try a few times: some phones spend a second on an animation or the keyguard. */
    private fun burst(vararg delays: Long) {
        for (d in delays) if (d >= 0) h.postDelayed({ tryLock() }, d)
    }

    private fun scheduleLock(ms: Long) {
        if (lockQueued || !screenOn) return
        lockQueued = true
        h.postDelayed({
            lockQueued = false
            tryLock()
        }, ms)
    }

    private fun on(): Boolean {
        val n = System.currentTimeMillis()
        if (recheck || n - enabledAt > 3000) { recheck = false; enabledAt = n; val st = Store(this); enabled = st.trkReels && st.watch }
        return enabled
    }

    private fun leave() {
        gateClose(); BrowserGuard.forget()
        holdEnd(false)
        inReel = false; inVideo = false; curKey = ""; candKey = ""; inAd = false
        curItem = ""; curV = null; lastTickAt = 0L
        try { ReelSessions.end(applicationContext) } catch (e: Throwable) { }
    }

    /** 0 = guard off (every reel and short counts), 1 = count only what is not for the goal, 2 = also close it. Re-read every 2 s. */
    private fun guardMode(): Int {
        val n = System.currentTimeMillis()
        if (recheck || n - gModeAt > 2000) { gModeAt = n; gMode = try { guardModeNow() } catch (e: Throwable) { 0 } }
        return gMode
    }

    /** Adds the time since the last look to today's good / useless totals (never more than 4 s at once). */
    private fun tick(now: Long) {
        val v = curV
        val dt = if (lastTickAt == 0L) 0L else now - lastTickAt
        lastTickAt = now
        if (v == null || guardMode() == 0) return
        if (dt in 1..4000L) try { GoalGuard.addTime(this, v, dt) } catch (e: Throwable) { }
    }

    /** Judges the reel / short / video that just came on screen, and counts it when it is not for the goal. */
    private fun judgeItem(key: String, platform: String, author: String, title: String, countIt: Boolean) {
        holdEnd(false)
        curItem = key; curV = null
        if (guardMode() == 0) {
            if (countIt && StudyLock.reelSeen(this)) burst(200, 1200)
            return
        }
        val v = try { GoalGuard.judge(this, platform, author, title) { fin -> h.post { gotVerdict(key, fin, countIt) } } } catch (e: Throwable) { GoalGuard.V.UNKNOWN }
        if (v != null) gotVerdict(key, v, countIt)
        else if (guardMode() >= 2) holdStart(key)      // Gemini is being asked: keep it paused until the answer comes
    }

    private fun gotVerdict(key: String, v: GoalGuard.V, countIt: Boolean) {
        RLog.add("goal check: " + v.name + " | " + key.take(30))
        if (key == heldKey) holdEnd(!(guardMode() >= 2 && GoalGuard.isBlocked(this, v)))
        if (key == curItem) curV = v
        // a reel / short that is not known to be for the goal counts toward the limit (also when Gemini could not be asked)
        if (countIt && v != GoalGuard.V.GOOD && v != GoalGuard.V.MID) { if (StudyLock.reelSeen(this)) burst(200, 1200) }
        if (key == curItem && guardMode() >= 2 && GoalGuard.isBlocked(this, v)) blockNow(key, inVideo)
    }

    // ---- keep the video paused (and covered) until Gemini has answered ----
    private var heldKey = ""
    private var heldPaused = false
    private var holdView: android.view.View? = null
    private val holdTimeout = Runnable { holdEnd(true) }

    private fun mediaKey(code: Int) {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
        } catch (e: Throwable) { }
    }

    /**
     * Focus के कड़े नियम: चुने हुए YouTube channels के अलावा कुछ नहीं, चुनी हुई websites के अलावा कुछ नहीं,
     * Shorts / Reels / feeds बंद. true लौटे तो स्क्रीन रोक दी गई है और आगे की जाँच की ज़रूरत नहीं.
     * हर event पर नहीं चलता: एक ही वजह 900 ms तक दोबारा नहीं गिनी जाती (वरना scroll पर झिलमिलाहट होती है).
     * root को कॉल करने वाली जगह सिर्फ़ तब निकालती है जब Focus session चालू हो (FocusGuard.active).
     */
    private fun focusGate(p: String, root: AccessibilityNodeInfo?): Boolean {
        if (p.isEmpty() || p == packageName || p == "com.android.systemui") return false
        if (!FocusGuard.active(this)) { gateClose(); return false }
        val web = (FocusGuard.webList(this) || FocusGuard.social(this) || FocusGuard.adult(this) || FocusGuard.groupSites(this)) && BrowserGuard.isBrowser(p)
        val soc = FocusGuard.social(this) && SocialGuard.isSocial(p)
        val yt = p == SocialGuard.YT && (FocusGuard.ytList(this) || FocusGuard.yhome(this) || StudyAllow.hasBlockedChannels(this))
        if (!web && !soc && !yt) { gateClose(); return false }

        val tNow = android.os.SystemClock.elapsedRealtime()
        if (tNow - gateScanAt < 250L) return false
        gateScanAt = tNow

        if (root == null) return false
        if (root.packageName?.toString() != p) return false

        var why: String? = null
        try {
            if (web) why = BrowserGuard.blockedReason(this, p, root)
            if (why == null && soc) why = SocialGuard.reason(this, p, root)
            if (why == null && yt) why = ytGate(root)
        } catch (e: Throwable) { return false }

        if (why == null) { gateClose(); return false }

        val sig = "$p|$why"
        val now = android.os.SystemClock.elapsedRealtime()
        if (sig == gateSig && now - gateAt < 900L) return true
        gateSig = sig; gateAt = now
        gateBlock(why, why.startsWith("YouTube Home"))
        return true
    }

    // एक ही channel की बार-बार जाँच नहीं (Regain: lastProcessedChannelName); 15 मिनट बाद (resetPMTime = 900000) फिर से जाँच.
    private var ytOkCh = ""
    private var ytOkAt = 0L
    private var ytOkVer = -1

    /** YouTube: Home ढका (वैकल्पिक), बंद channels, और सूची में न हो तो बंद. खोज खुली रहती है (पढ़ने के लिए खोज चाहिए). */
    private fun ytGate(root: AccessibilityNodeInfo): String? {
        if (FocusGuard.yhome(this) && SocialGuard.ytIsHome(root, resources.displayMetrics.heightPixels))
            return "YouTube Home is closed during focus. Search for what you study."
        val ch = SocialGuard.ytChannel(root)
        if (!ch.isNullOrBlank() && StudyAllow.hasBlockedChannels(this) && StudyAllow.channelBlocked(this, ch))
            return "$ch is blocked during focus"
        if (!FocusGuard.ytList(this) || !StudyAllow.hasChannels(this)) return null
        if (SocialGuard.ytIsSearch(root)) return null
        if (ch.isNullOrBlank()) return "Open one of your study channels"
        val now = android.os.SystemClock.elapsedRealtime()
        if (ytOkVer != StudyAllow.ver) { ytOkVer = StudyAllow.ver; ytOkCh = "" }
        if (ch == ytOkCh && now - ytOkAt < 900000L) return null
        if (StudyAllow.channelAllowed(this, ch)) { ytOkCh = ch; ytOkAt = now; return null }
        return "$ch is not on your study list"
    }

    /** काली परत + वजह, फिर पीछे. परत 1.6 s बाद अपने आप हट जाती है, कभी अटकती नहीं. */
    private var gateSoft = false

    /** soft = Home जैसा cover: ऊपर की खोज-पट्टी और नीचे की tab-पट्टी खुली रहती है, कोई BACK नहीं, अपने आप नहीं हटता (वजह ख़त्म होते ही हटता है). */
    private fun gateBlock(why: String, soft: Boolean = false) {
        RLog.add("focus gate: $why")
        h.post {
            try {
                if (gateView != null && gateSoft != soft) gateClose()
                if (gateView == null) {
                    gateSoft = soft
                    val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
                    val box = LinearLayout(this)
                    box.orientation = LinearLayout.VERTICAL
                    box.gravity = Gravity.CENTER
                    box.setBackgroundColor(0xF2101010.toInt())
                    box.setPadding(48, 48, 48, 48)
                    val t1 = TextView(this)
                    t1.text = "Focus is on"
                    t1.setTextColor(0xFFF5A623.toInt())
                    t1.textSize = 20f
                    t1.typeface = Typeface.DEFAULT_BOLD
                    t1.gravity = Gravity.CENTER
                    val t2 = TextView(this)
                    t2.setTextColor(Color.WHITE)
                    t2.textSize = 15f
                    t2.gravity = Gravity.CENTER
                    t2.setPadding(0, 18, 0, 0)
                    t2.tag = "why"
                    box.addView(t1); box.addView(t2)
                    val dh = resources.displayMetrics.heightPixels
                    val lp = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT, if (soft) (dh * 0.74f).toInt() else WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,       // takes the taps, like Regain's block screen
                        PixelFormat.TRANSLUCENT)
                    if (soft) { lp.gravity = Gravity.TOP; lp.y = (dh * 0.11f).toInt() }
                    wm.addView(box, lp)
                    gateView = box
                }
                (gateView as? LinearLayout)?.findViewWithTag<TextView>("why")?.text = why
            } catch (e: Throwable) { gateView = null }
            h.removeCallbacks(gateHide)
            if (!soft) {
                h.postDelayed(gateHide, 1600L)
                try { performGlobalAction(GLOBAL_ACTION_BACK) } catch (e: Throwable) { }
            }
        }
    }

    private fun gateClose() {
        h.removeCallbacks(gateHide)
        val v = gateView ?: return
        gateView = null
        gateSig = ""
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Throwable) { }
    }

    private fun holdStart(key: String) {
        if (!screenOn || heldKey == key) return
        holdEnd(false)
        heldKey = key
        heldPaused = true
        mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        try {
            val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val tv = TextView(this)
            tv.text = "Checking if this is for your goal…"
            tv.setTextColor(Color.WHITE)
            tv.textSize = 16f
            tv.gravity = Gravity.CENTER
            tv.setBackgroundColor(0xF2101010.toInt())
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    (if (FocusGuard.yt(this)) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE) or      // Study Mode: locked until the verdict, taps do nothing
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            )
            wm.addView(tv, lp)
            holdView = tv
        } catch (e: Throwable) { holdView = null }
        h.removeCallbacks(holdTimeout)
        h.postDelayed(holdTimeout, 8000L)       // never hold longer than 8 s
    }

    /** [play]: send Play again (the video is for the goal, or Gemini could not answer). Not sent when the video is being closed. */
    private fun holdEnd(play: Boolean) {
        h.removeCallbacks(holdTimeout)
        val v = holdView
        if (v != null) { try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v) } catch (e: Throwable) { } }
        holdView = null
        if (heldPaused && play) mediaKey(KeyEvent.KEYCODE_MEDIA_PLAY)
        heldPaused = false
        heldKey = ""
    }

    // ---- Ultra Focus ----
    private var lastFocusAt = 0L
    private var lastYtAt = 0L

    /** While Study Mode is on, YouTube videos are always checked against the goal and closed when they are not for it (needs the Gemini key and a goal). */
    private fun guardModeNow(): Int {
        val m = GoalGuard.mode(this)
        if (m >= 2 || !FocusGuard.yt(this)) return m
        val st = Store(this)
        return if (st.key.isNotBlank() && st.goal.isNotBlank()) 2 else m
    }

    private var lastShadeAt = 0L

    /** "Block Quick Settings": the pull-down panel is shut again at once (never while the phone is locked, so the PIN screen is not disturbed). */
    private fun shadeBlock() {
        try { if ((getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked) return } catch (x: Throwable) { }
        val now = System.currentTimeMillis()
        if (now - lastShadeAt < 700L) return
        lastShadeAt = now
        try { performGlobalAction(GLOBAL_ACTION_BACK) } catch (x: Throwable) { }
        if (android.os.Build.VERSION.SDK_INT >= 31) { try { performGlobalAction(15) } catch (x: Throwable) { } }      // 15 = dismiss notification shade
    }

    /** The app-switcher (Recents) came up while "Block home screen" is on. */
    private fun recentsOn(e: AccessibilityEvent): Boolean =
        FocusGuard.homeOn(this) && (e.className?.toString() ?: "").contains("Recents", true)

    private fun settingsShowsUs(): Boolean = try {
        val r = rootInActiveWindow
        val l = r?.findAccessibilityNodeInfosByText("LearnVault")
        l != null && l.isNotEmpty()
    } catch (e: Throwable) { false }

    /** Sends the learner back to the LearnVault focus screen (home screen, uninstall screen, LearnVault's own Settings page). */
    private fun focusBack(why: String) {
        val now = System.currentTimeMillis()
        if (now - lastFocusAt < 40L) return
        lastFocusAt = now
        RLog.add("focus: sent back ($why)")
        LockCover.show(this, "Focus mode is on", "Finish your session first", 1500L)
        var ok = false
        try {
            val i = packageManager.getLaunchIntentForPackage(packageName)
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT); startActivity(i); ok = true }
        } catch (e: Throwable) { }
        if (!ok) { try { performGlobalAction(GLOBAL_ACTION_HOME) } catch (e: Throwable) { } }
    }

    /** A YouTube Short on screen during Study Mode: Back first, Home if it comes straight back. */
    private fun ytShortBlock() {
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < 1500L) { schedule(1600); return }
        lastBlockAt = now
        val again = now - lastYtAt < 5000L
        lastYtAt = now
        RLog.add("focus: YouTube Short closed (Study Mode)")
        LockCover.show(this, "Locked", "Shorts are closed in Study Mode", 1000L, true, true)
        try { performGlobalAction(if (again) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK) } catch (e: Throwable) { }
        h.postDelayed({ closeYtMini() }, 900)
        schedule(1700)
    }


    // ---- Split-screen / floating / picture-in-picture protection (a locked app opened beside another one is still a locked app) ----
    private var lastWinAt = 0L

    /** Looks at every app window on screen. A locked app in any of them, or a second app beside LearnVault's strict focus screen, sends the learner home. */
    private fun windowsProtect() {
        if (!screenOn) return
        val now = System.currentTimeMillis()
        if (now - lastWinAt < 400L) return
        lastWinAt = now
        val lockOn = AppLock.chosen(this).isNotEmpty() || FocusGuard.active(this)
        if (!lockOn) return
        val ws = try { windows } catch (e: Throwable) { null } ?: return
        val apps = ArrayList<String>()
        for (w in ws) {
            try {
                if (w.type != android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION) continue
                val pk = w.root?.packageName?.toString() ?: continue
                if (pk == "com.android.systemui" || pk == packageName) continue
                if (pk !in apps) apps.add(pk)
            } catch (e: Throwable) { }
        }
        if (apps.isEmpty()) return
        for (pk in apps) {
            if (AppLock.blocked(this, pk) || FocusGuard.check(this, pk) != null) {
                RLog.add("window protection: $pk in split / floating window")
                appBlock(pk)
                return
            }
        }
    }


    /** After a video or Short was closed, YouTube can shrink it into a floating mini player that keeps playing. Taps its close button (same ids Regain uses). */
    private fun closeYtMini() {
        try {
            val r = rootInActiveWindow ?: return
            if (r.packageName?.toString() != "com.google.android.youtube") return
            for (id in arrayOf("com.google.android.youtube:id/floaty_close_button", "com.google.android.youtube:id/modern_miniplayer_close")) {
                val l = r.findAccessibilityNodeInfosByViewId(id)
                if (l != null && l.isNotEmpty()) {
                    var n: AccessibilityNodeInfo? = l[0]
                    var hops = 0
                    while (n != null && !n.isClickable && hops < 4) { n = n.parent; hops++ }
                    if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { RLog.add("focus: YouTube mini player closed"); return }
                }
            }
        } catch (e: Throwable) { }
    }

    // ---- "Lock these apps" ----
    private var lastAppBlockAt = 0L

    private fun appBlock(p: String) {
        val now = System.currentTimeMillis()
        if (now - lastAppBlockAt < 800L) return
        lastAppBlockAt = now
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString() } catch (e: Throwable) { p }
        RLog.add("app lock: closed $label")
        LockCover.show(this, "$label is locked", "Not available right now", 1000L)
        try { performGlobalAction(GLOBAL_ACTION_HOME) } catch (e: Throwable) { }
    }

    // ---- Mindful Launch: a full-screen pause before a chosen app opens ----

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun mindfulShow(p: String) {
        if (mView != null) return
        val st = try { Mindful.status(this) } catch (e: Throwable) { return }
        val wait = st.optInt("delay", 10).let { if (it == 5 || it == 15) it else 10 }
        val passMin = st.optInt("pass", 5)
        val count = try { Mindful.markShown(this, p) } catch (e: Throwable) { 1 }
        val name = NAMES[p] ?: try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(p, 0)).toString()
        } catch (e: Throwable) { p }
        val goal = try { Mindful.goal(this).replace("\n", " ").take(180) } catch (e: Throwable) { "" }

        val root = FrameLayout(this)
        root.setBackgroundColor(0xFFF7F5F1.toInt())
        root.isFocusableInTouchMode = true
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.setPadding(dp(24), dp(28), dp(24), dp(24))
        root.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))

        val breath = BreathView(this)
        col.addView(breath, LinearLayout.LayoutParams(dp(190), dp(190)))

        fun line(t: String, size: Float, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
            text = t
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(0f, 1.2f)
        }

        col.addView(line("$name खोलने से पहले", 13f, 0xFF6B6B6B.toInt()))
        col.addView(line("रुको, एक साँस लो", 24f, 0xFF161616.toInt(), true), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        col.addView(line("साँस लो… छोड़ो…", 13f, 0xFF8A8A8A.toInt()))
        val countTv = line("$wait", 44f, 0xFFE07A3F.toInt(), true)
        col.addView(countTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2) })
        col.addView(line("तुम इसे क्यों खोल रहे हो?", 18f, 0xFF161616.toInt(), true), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        val goalTv = line(if (goal.isNotEmpty()) "तुम्हारा लक्ष्य: $goal" else "लक्ष्य सेट नहीं है — फिर भी सोचो, क्या यह ज़रूरी है?", 13f, 0xFF6B6B6B.toInt())
        goalTv.maxLines = 3
        goalTv.ellipsize = android.text.TextUtils.TruncateAt.END
        col.addView(goalTv, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
        col.addView(line("आज इस ऐप को तुमने $count बार खोला", 12.5f, 0xFF8A8A8A.toInt()), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) })

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER
        val home = Button(this).apply {
            text = "वापस जाओ"
            isAllCaps = false
            textSize = 14f
            setTextColor(0xFF161616.toInt())
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(0xFFFFFFFF.toInt())
                setStroke(dp(1), 0x22000000)
            }
            stateListAnimator = null
            isFocusable = false
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(6), 0, dp(6), 0)
        }
        val open = Button(this).apply {
            text = "फिर भी खोलो"
            isAllCaps = false
            textSize = 14f
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(0xFF161616.toInt())
            }
            stateListAnimator = null
            isFocusable = false
            minHeight = 0
            minimumHeight = 0
            setPadding(dp(6), 0, dp(6), 0)
            isEnabled = false
            alpha = 0.4f
        }
        row.addView(home, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) })
        row.addView(open, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(6) })
        col.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) })
        col.addView(line("दबाने पर $passMin मिनट तक नहीं टोकेगा", 11.5f, 0xFF9A9A9A.toInt()), LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })

        var left = wait
        val tick = object : Runnable {
            override fun run() {
                left--
                if (left <= 0) {
                    countTv.text = "0"
                    open.isEnabled = true
                    open.alpha = 1f
                    mTick = null
                } else {
                    countTv.text = "$left"
                    h.postDelayed(this, 1000L)
                }
            }
        }
        mTick = tick
        h.postDelayed(tick, 1000L)

        home.setOnClickListener {
            mindfulClose()
            try { performGlobalAction(GLOBAL_ACTION_HOME) } catch (e: Throwable) { }
        }
        open.setOnClickListener {
            val m = try { Mindful.allow(this, p) } catch (e: Throwable) { passMin }
            Toast.makeText(this, "$m मिनट के लिए खुला", Toast.LENGTH_SHORT).show()
            mindfulClose()
        }
        root.setOnKeyListener { _, keyCode, event ->
            keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        mView = root
        mPkg = p
        try {
            (getSystemService(Context.WINDOW_SERVICE) as WindowManager).addView(root, lp)
            mBreath = breath
            breath.start()
            root.requestFocus()
        } catch (e: Throwable) {
            h.removeCallbacks(tick)
            mView = null
            mPkg = ""
            mTick = null
            mBreath = null
            try { breath.stop() } catch (x: Throwable) { }
        }
    }

    private fun mindfulClose() {
        mTick?.let { h.removeCallbacks(it) }
        mTick = null
        try { mBreath?.stop() } catch (e: Throwable) { }
        mBreath = null
        val v = mView ?: return
        mView = null
        mPkg = ""
        try { (getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeViewImmediate(v) } catch (e: Throwable) { }
    }

    /** The breathing circle: grows and shrinks slowly, so the pause feels calm rather than like a wall. */
    private inner class BreathView(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var t = 0f
        private var anim: ValueAnimator? = null

        fun start() {
            stop()
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 4000L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = AccelerateDecelerateInterpolator()
                addUpdateListener { t = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        fun stop() {
            try { anim?.cancel() } catch (e: Throwable) { }
            anim = null
        }

        override fun onDetachedFromWindow() {
            stop()
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val hh = height.toFloat()
            if (w <= 0f || hh <= 0f) return
            val cx = w / 2f
            val cy = hh / 2f
            val maxR = Math.min(w, hh) / 2f - dp(6)
            val r = maxR * (0.55f + 0.45f * t)
            p.style = Paint.Style.FILL
            p.color = 0x22E07A3F
            canvas.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = dp(2).toFloat()
            p.color = 0xFFE07A3F.toInt()
            canvas.drawCircle(cx, cy, r, p)
            p.style = Paint.Style.FILL
            p.color = 0xFFE07A3F.toInt()
            canvas.drawCircle(cx, cy, dp(10).toFloat() + dp(4).toFloat() * t, p)
        }
    }

    /** Closes what is on screen. A reel / short: Back first, Home if it is still there. A video: Home at once (Back would keep it playing small). */
    private fun blockNow(key: String, home: Boolean) {
        if (!screenOn) return
        val now = System.currentTimeMillis()
        if (now - lastBlockAt < 1500L) return
        lastBlockAt = now
        RLog.add("CLOSED (not for your goal): " + key.take(30))
        LockCover.show(this, "Locked", "Not for your goal", 1000L, true, FocusGuard.yt(this) || FocusGuard.active(this))
        // Study Mode: stay inside YouTube. Pause, go Back to the feed (where the thumbnail is locked) and close the mini player.
        // Home is used only if the video is still there afterwards.
        val stay = home && inVideo && FocusGuard.yt(this)
        if (stay) mediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE)
        try { performGlobalAction(if (home && !stay) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK) } catch (e: Throwable) { }
        h.postDelayed({ closeYtMini() }, 900)
        if (!home || stay) h.postDelayed({
            if (screenOn && (inReel || inVideo) && curItem == key) { try { performGlobalAction(if (stay) GLOBAL_ACTION_BACK else GLOBAL_ACTION_HOME) } catch (e: Throwable) { } }
        }, 1200)
        if (stay) h.postDelayed({
            if (screenOn && (inReel || inVideo) && curItem == key) { try { performGlobalAction(GLOBAL_ACTION_HOME) } catch (e: Throwable) { } }
        }, 2600)
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        e ?: return
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // v4.156: only the bounds of what was pressed are looked at, and only while an item the AI marked is waiting
            try {
                val src = e.source
                if (src != null) {
                    val rc = Rect()
                    src.getBoundsInScreen(rc)
                    ScreenExplain.clickedAt(this, rc.left.toFloat(), rc.top.toFloat(), rc.right.toFloat(), rc.bottom.toFloat())
                }
            } catch (_: Throwable) { }
            return
        }
        if (e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) { try { windowsProtect() } catch (x: Throwable) { }; return }
        val p = e.packageName?.toString() ?: return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui") { lastPkg = p; lastPkgAt = System.currentTimeMillis() }
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) { try { windowsProtect() } catch (x: Throwable) { } }
        if (screenOn) scheduleLock(10)
        if (screenOn && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui" && AppLock.blocked(this, p)) { appBlock(p); return }
        // Mindful Launch: the pause screen is open only while its own app is in front.
        if (mView != null && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui" && p != packageName && p != mPkg) mindfulClose()
        if (screenOn && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui" && p != packageName && Mindful.shouldShow(this, p)) { mindfulShow(p); return }
        if (screenOn && p == "com.android.systemui" && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && FocusGuard.qsOn(this)) {
            val cn = e.className?.toString() ?: ""
            if (cn.contains("Shade", true) || cn.contains("QuickSettings", true) || cn.contains("QSPanel", true)) { shadeBlock(); return }
        }
        if (screenOn && FocusGuard.active(this) && (p != "com.android.systemui" || recentsOn(e)) &&
            (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || (e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED && (p.contains("settings") || p == "com.android.vending")))) {
            val why = FocusGuard.check(this, p) ?: (if (FocusGuard.uninst(this) && (p.contains("settings") || p == "com.android.vending") && settingsShowsUs()) "settings" else null) ?: (if (recentsOn(e)) "recents" else null)
            if (why != null) { focusBack(why); return }
        }
        if (screenOn) studyGuards(e, p)
        if (screenOn && AppLimits.any(this)) {
            limitEnsurePoll()
            if (limitCheck(p)) return
        }
        if (screenOn && FocusGuard.active(this)) {
            gateEnsurePoll()
            if ((BrowserGuard.isBrowser(p) || SocialGuard.isSocial(p)) && focusGate(p, rootInActiveWindow)) return
            if (gateSoft && gateView != null && p != SocialGuard.YT && p != packageName && p != "com.android.systemui") gateClose()
        }
        if (p !in APPS) {
            // another app came to the front: the reel is over (its screen is never read)
            if ((inReel || inVideo) && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui") leave()
            return
        }
        if (!on() && !(p in APPS && FocusGuard.yt(this))) return
        pkg = p
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            ScreenExplain.onScreenScrolled()
            val n = System.currentTimeMillis()
            if (n - lastScrollAt > 700) scrollN++
            lastScrollAt = n
        }
        schedule(400)
    }

    // ---- Study Mode: locked thumbnails in the YouTube feed, and the same sites closed in browsers ----
    private val feedV = HashMap<String, GoalGuard.V>()
    private val feedPending = HashSet<String>()
    private var lastFeedAt = 0L
    private var lastFeedSig = ""
    private var feedQ = false
    private var lastBrowserAt = 0L
    private var lastBrowserHit = 0L

    private fun studyGuards(e: AccessibilityEvent, p: String) {
        if (!FocusGuard.yt(this)) { if (FeedLock.any()) FeedLock.clear(); return }
        if (p == "com.google.android.youtube") {
            if (e.eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED || e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED ||
                e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) feedScan()
        } else {
            if (FeedLock.any() && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui") FeedLock.clear()
            if (p in BROWSERS) browserGuard()
        }
    }

    private fun feedScan() {
        val now = System.currentTimeMillis()
        if (now - lastFeedAt < 70L) {
            if (!feedQ) { feedQ = true; h.postDelayed({ feedQ = false; feedScan() }, 80) }
            return
        }
        lastFeedAt = now
        try {
            val root = rootInActiveWindow ?: return
            if (root.packageName?.toString() != "com.google.android.youtube") return
            val items = FeedLock.scan(root, resources.displayMetrics.widthPixels)
            if (feedV.size > 400) feedV.clear()
            val locks = ArrayList<android.graphics.Rect>()
            val goods = ArrayList<android.graphics.Rect>()
            for (item in items) {
                var v = feedV[item.key]
                if (v == null && item.key !in feedPending) {
                    feedPending.add(item.key)
                    v = try { GoalGuard.judge(this, "YouTube", item.channel, item.title) { fin -> h.post { feedPending.remove(item.key); feedV[item.key] = fin; feedScan() } } } catch (x: Throwable) { GoalGuard.V.UNKNOWN }
                    if (v != null) { feedPending.remove(item.key); feedV[item.key] = v }
                }
                // locked while Gemini is still being asked, and when the verdict says it is not for the goal
                if (v == null || GoalGuard.isBlocked(this, v)) locks.add(item.thumb)
                else if (v == GoalGuard.V.GOOD) goods.add(item.thumb)      // green tick on what is for the goal
            }
            val sig = items.size.toString() + "/" + locks.size + "/" + goods.size
            if (sig != lastFeedSig) { lastFeedSig = sig; RLog.add("feed: " + items.size + " cards, " + locks.size + " locked, " + goods.size + " ok") }
            if (locks.isEmpty() && goods.isEmpty() && !FeedLock.any()) return
            FeedLock.show(this, locks); FeedLock.showChecks(this, goods)
        } catch (x: Throwable) { }
    }

    /** Study Mode closes YouTube, Instagram, TikTok and Facebook in a browser too (the address bar is read, nothing else). */
    private fun browserGuard() {
        val now = System.currentTimeMillis()
        if (now - lastBrowserAt < 150L) return
        lastBrowserAt = now
        try {
            val root = rootInActiveWindow ?: return
            val host = browserHost(root) ?: return
            if (BAD_HOSTS.none { host == it || host.endsWith(".$it") }) return
            val again = now - lastBrowserHit < 5000L
            lastBrowserHit = now
            RLog.add("focus: browser site closed (Study Mode): $host")
            LockCover.show(this, "Locked", "This site is closed in Study Mode", 1000L)
            performGlobalAction(if (again) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        } catch (x: Throwable) { }
    }

    private fun browserHost(root: AccessibilityNodeInfo): String? {
        val budget = intArrayOf(250)
        fun find(n: AccessibilityNodeInfo?, d: Int): String? {
            if (n == null || budget[0] <= 0 || d > 25) return null
            budget[0]--
            val id = (n.viewIdResourceName ?: "").lowercase()
            if (id.contains("url_bar") || id.contains("url_view") || id.contains("urlbar") || id.contains("url_field") ||
                id.contains("location_bar") || id.contains("omnibar") || id.contains("toolbar_url")) {
                val t = n.text?.toString()?.trim()?.lowercase() ?: ""
                if (t.isNotEmpty()) return t.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').substringBefore(' ').substringBefore('?')
            }
            for (i in 0 until n.childCount) { val r = find(n.getChild(i), d + 1); if (r != null) return r }
            return null
        }
        return find(root, 0)
    }

    private fun shortPkg(): String = pkg.substringAfterLast('.')

    private fun schedule(ms: Long) {
        if (queued) return
        queued = true
        h.postDelayed({ queued = false; try { check() } catch (e: Throwable) { } }, ms)
    }

    /** On the YouTube home feed a video can play inside its own card. That "player" sits exactly on a feed card, a real video page has none there. */
    private fun isFeedPreview(root: AccessibilityNodeInfo, s: Scan): Boolean {
        val vr = s.videoRect ?: return false
        return try {
            val cards = FeedLock.scan(root, resources.displayMetrics.widthPixels)
            val va = Math.max(1, vr.width()) * Math.max(1, vr.height())
            cards.any { c ->
                val i = Rect()
                if (!i.setIntersect(c.thumb, vr)) false
                else {
                    val ia = i.width() * i.height()
                    val ca = Math.max(1, c.thumb.width()) * Math.max(1, c.thumb.height())
                    ia * 2 >= va || ia * 2 >= ca
                }
            }
        } catch (e: Throwable) { false }
    }

    private fun check() {
        // Stop was pressed: finish quietly, read nothing more, schedule nothing more
        val ytf = FocusGuard.yt(this)
        if (!on() && !ytf) { if (inReel || inVideo) leave(); return }
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val s = Scan(pkg, resources.displayMetrics.heightPixels, resources.displayMetrics.widthPixels)
        s.walk(root, 0)
        s.resolve()
        if (s.video && !s.player && pkg == "com.google.android.youtube" && isFeedPreview(root, s)) {
            RLog.add("youtube: playing preview in the feed (" + s.videoId.substringAfter(":id/") + "), not a video page")
            s.video = false
        }
        if (ytf && s.player) { RLog.add("youtube: Short player found (" + s.playerId.substringAfter(":id/") + ")"); ytShortBlock(); return }     // Ultra Focus, YouTube Study Mode: Shorts are closed, never counted
        if (!s.player) {
            if (s.video && pkg == "com.google.android.youtube" && guardMode() > 0) { handleVideo(s); return }
            RLog.add(shortPkg() + ": no reel on screen"); if (inReel || inVideo) leave(); return
        }
        if (inVideo) leave()
        inReel = true
        ReelSessions.touch()
        if (s.progress >= 0f) ReelSessions.progress(s.progress)
        // look again every 1.5 s while a reel is open, so the progress bar of the video can be followed
        if (!pollQueued) { pollQueued = true; h.postDelayed({ pollQueued = false; if (inReel) schedule(0) }, 1500) }
        RLog.add(shortPkg() + ": reel on screen | title=\"" + s.caption.take(40) + "\" | by=\"" + s.author.take(24) + "\" | bar=" + (if (s.progress >= 0f) "yes" else "none") + (if (s.ad) " | AD" else ""))
        if (s.ad) { if (!inAd) { ReelSessions.end(applicationContext); inAd = true; curKey = ""; candKey = "" }; return }
        inAd = false
        val now = System.currentTimeMillis()
        // some app versions give no caption: the like button ("like this video along with 12,345 other people") is different for every short
        val key = titleKey(s.caption).ifEmpty { if (s.likeSig.isNotEmpty()) "l" + titleKey(s.likeSig) else "" }
        tick(now)
        // 1) the title on screen is still this reel's title (or only grew / got cut with "...more"): same reel, nothing to do
        if (key.isNotEmpty() && curKey.isNotEmpty() && sameKey(key, curKey)) { candKey = ""; return }
        // 2) no title found: only a real swipe may start a reel, and a swipe that has not changed the title never does when a title exists
        if (key.isEmpty() && curKey.isNotEmpty() && scrollN == scrollAtStart) { candKey = ""; return }
        val newKey = if (key.isNotEmpty()) key else "#s$scrollN"
        // 3) a different title must stay on screen for a while, so a half-changed screen (swipe in progress, strip of related videos) is not a new reel
        if (!sameKey(newKey, candKey)) { candKey = newKey; candSince = now; schedule(400); return }
        val steady = if (scrollN == scrollAtStart) 1600L else 900L
        if (now - candSince < steady) { schedule(400); return }
        // 4) a reel counted lately comes back (scrolled back up, or the app reloaded it): no second note, no second PDF
        seen.entries.removeAll { now - it.value > 1_800_000L }
        val old = seen.keys.firstOrNull { sameKey(it, newKey) }
        if (old != null) {
            RLog.add("seen before, not counted again: " + newKey.take(30))
            if (!sameKey(newKey, curKey)) ReelSessions.end(applicationContext)
            seen[old] = now; curKey = newKey; candKey = ""; scrollAtStart = scrollN
            if (guardMode() > 0) judgeItem(newKey, NAMES[pkg] ?: "Reel", s.author, s.caption, false)
            return
        }
        curKey = newKey; candKey = ""; scrollAtStart = scrollN; seen[newKey] = now
        val yt = pkg == "com.google.android.youtube"
        RLog.add("COUNTED new reel: " + s.caption.take(40))
        ReelSessions.start(applicationContext, NAMES[pkg] ?: "Reel", if (yt) 2 else 1, s.caption, s.author)
        // goal guard off: every reel and short counts. On: only the ones that are not for the goal count (and, in mode 2, are closed)
        judgeItem(newKey, NAMES[pkg] ?: "Reel", s.author, s.caption, true)
        val shotId = ReelSessions.currentId()
        val shotKey = newKey
        // wait a moment so the new reel is really on screen, then take one small picture of it
        if (shotId != null && Store(this).trkReels) h.postDelayed({ if (inReel && curKey == shotKey) Shots.capture(this, shotId) }, 2500)
    }

    /** A normal YouTube video (not a short): judge it once its title has stayed on screen for a moment, then keep adding the watch time. */
    private fun handleVideo(s: Scan) {
        if (inReel) leave()
        inVideo = true
        val now = System.currentTimeMillis()
        if (!vPollQueued) { vPollQueued = true; h.postDelayed({ vPollQueued = false; if (inVideo) schedule(0) }, 1500) }
        RLog.add("youtube video | title=\"" + s.vTitle.take(40) + "\" | by=\"" + s.author.take(24) + "\"" + (if (s.ad) " | AD" else ""))
        if (s.ad) { lastTickAt = 0L; return }
        val key = titleKey(s.vTitle)
        if (key.isEmpty()) { tick(now); return }                       // title not readable now (full screen?): keep the last verdict
        if (!sameKey(key, curItem)) {
            // a different title must stay a moment, so a half-changed screen is not judged
            if (!sameKey(key, candKey)) { candKey = key; candSince = now; schedule(400); return }
            if (now - candSince < (if (FocusGuard.yt(this)) 600L else 1200L)) { schedule(300); return }
            candKey = ""
            lastTickAt = 0L
            judgeItem(key, "YouTube", s.author, s.vTitle, false)
        }
        tick(now)
    }

    /** Letters and digits only, lower case: "Title!! ...more" and "title more" are the same key. */
    private fun titleKey(t: String): String {
        val sb = StringBuilder()
        for (ch in t.lowercase()) if (ch.isLetterOrDigit()) sb.append(ch)
        return sb.toString().take(120)
    }

    /** Same reel? A title that only got longer or shorter (more / less) is the same; a really different title is not. */
    private fun sameKey(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        if (a.startsWith("#") || b.startsWith("#")) return false
        val n = minOf(a.length, b.length)
        if (n < 12) return false
        val p = minOf(n, 40)
        return a.take(p) == b.take(p)
    }

    /** One pass over the screen: is the reel player there, is it an ad, what is its caption and name. */
    private class Scan(val pkg: String, val screenH: Int, val screenW: Int) {
        var player = pkg == "com.zhiliaoapp.musically" || pkg == "com.ss.android.ugc.trill"
        var ad = false
        /** The reel's title: the text directly BELOW the channel name. Never a related-video strip, never a count or button. */
        var caption = ""
        var author = ""
        /** How far the video's own thin progress bar is (0..1), or -1 when the app does not show / expose one. */
        var progress = -1f
        /** YouTube only: a normal video page (the big watch player is on screen), its title and the like-button text of a short. */
        var video = false
        var videoRect: Rect? = null
        var videoId = ""
        var playerId = ""
        var vTitle = ""
        var likeSig = ""
        private var playerBottom = 0
        private var count = 0
        private var authorR: Rect? = null
        private class Cand(val t: String, val r: Rect, val id: String)
        private val cands = ArrayList<Cand>()

        fun walk(n: AccessibilityNodeInfo?, depth: Int, rel: Boolean = false) {
            if (n == null || count > 450 || depth > 30) return
            count++
            val id = (n.viewIdResourceName ?: "").lowercase()
            val desc = n.contentDescription?.toString() ?: ""
            val text = n.text?.toString() ?: ""
            val relHere = rel || related(id)      // everything inside a related / shop / comment area is skipped
            if (!player && isPlayer(id, desc)) {
                // the real reel player fills most of the screen; small cards (History, related videos) do not count
                val r = Rect(); n.getBoundsInScreen(r)
                if (n.isVisibleToUser && r.height() >= screenH * 0.6) { player = true; playerId = id }
            }
            if (pkg == "com.google.android.youtube") {
                if (!video && (id.contains("watch_player") || id.endsWith(":id/player_view") || id.contains("watch_while_player")) && n.isVisibleToUser) {
                    val r = Rect(); n.getBoundsInScreen(r)
                    if (r.width() >= screenW * 0.9 && r.height() >= screenH * 0.18) { video = true; playerBottom = r.bottom; videoRect = Rect(r); videoId = id }
                }
                if (likeSig.isEmpty() && desc.isNotEmpty() && n.isVisibleToUser) {
                    val dl = desc.lowercase()
                    if (dl.startsWith("like this video") || (dl.startsWith("like") && dl.contains("other people"))) likeSig = desc.take(80)
                }
            }
            val ri = n.rangeInfo
            if (ri != null && n.isVisibleToUser && ri.max > ri.min) {
                val r = Rect(); n.getBoundsInScreen(r)
                if (r.width() >= screenW * 0.6 && r.height() <= screenH * 0.04) progress = maxOf(progress, ((ri.current - ri.min) / (ri.max - ri.min)).coerceIn(0f, 1f))
            }
            if (!n.isPassword && !n.isEditable && n.isVisibleToUser) {
                val t = (if (text.isNotBlank()) text else desc).trim()
                if (t.isNotEmpty()) {
                    if (isAd(t, id)) ad = true
                    else if (t.length in 3..400 && !isLabel(t) && !relHere) {
                        val r = Rect(); n.getBoundsInScreen(r)
                        if (author.isEmpty() && (id.contains("author") || id.contains("username") || id.contains("channel") || id.contains("owner") || id.contains("byline"))) { author = t.take(80); authorR = r }
                        else cands.add(Cand(t, r, id))
                    }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1, relHere)
        }

        /** Call after walk(). Picks the title: the nearest text under the channel name, in the lower part of the screen. */
        fun resolve() {
            if (video && !player) {
                // the title of a video page: the first text just under the player (a node called title wins)
                val below = cands.filter { it.r.top >= playerBottom - 4 && it.r.top <= playerBottom + screenH * 0.30 && it.t.length >= 6 }.sortedBy { it.r.top }
                vTitle = (below.firstOrNull { it.id.endsWith("/title") || it.id.contains("video_title") } ?: below.firstOrNull())?.t ?: ""
                return
            }
            val a = authorR
            if (a != null) {
                val best = cands.filter {
                    it.r.top >= a.bottom - 6 && it.r.top - a.bottom <= screenH * 0.16 &&
                        it.r.top > screenH * 0.35 && it.r.left <= a.left + screenW * 0.15
                }.minWithOrNull(compareBy<Cand> { it.r.top }.thenByDescending { it.t.length })
                caption = best?.t ?: ""
            } else {
                // channel name not exposed by this app version: only a node that is itself called caption / title / description
                caption = cands.filter { it.id.contains("caption") || it.id.contains("description") || it.id.contains("title") }
                    .maxByOrNull { it.t.length }?.t ?: ""
            }
        }

        private fun isPlayer(id: String, desc: String): Boolean {
            val s = desc.lowercase()
            return when (pkg) {
                "com.google.android.youtube" -> id.contains(":id/reel_") || id.contains("shorts_player") || id.contains("shorts_pager")
                "com.instagram.android", "com.instagram.lite" -> id.contains("clips_viewer") || id.contains(":id/clips_") || id.contains(":id/reel") || s.startsWith("reel by")
                "com.facebook.katana", "com.facebook.lite" -> id.contains("reel") || s.startsWith("reel by")
                "com.snapchat.android" -> id.contains("spotlight")
                else -> false
            }
        }

        /** Strips under or beside the reel that show OTHER videos (related video, shop, remix): never the reel's own caption. */
        private fun related(id: String): Boolean = id.contains("related") || id.contains("suggest") || id.contains("shelf") || id.contains("carousel") || id.contains("link") || id.contains("shop") || id.contains("remix") || id.contains("product") || id.contains("comment")

        private fun isAd(t: String, id: String): Boolean {
            val l = t.lowercase()
            return l == "sponsored" || l == "ad" || l == "promoted" || l.startsWith("sponsored") || l.contains("why this ad") || id.contains("sponsor") || id.contains("ad_badge")
        }

        private fun isLabel(t: String): Boolean {
            val l = t.lowercase()
            if (Regex("^[\\d.,]+\\s?[kmb]?$").matches(l)) return true
            if (l in LABELS) return true
            return LABELS.any { l.startsWith("$it ") && l.length < 24 }
        }
    }

    companion object {
        /** Set whenever the Start/Stop switch changes, so the service obeys at once (not after the old 3 second cache). */
        @Volatile var recheck = true
        /** True from onServiceConnected until the service is unbound: the surest sign that Accessibility is on. */
        @Volatile var connected = false
        @Volatile private var instance: ReelWatcher? = null
        val BROWSERS = setOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.sec.android.app.sbrowser", "org.mozilla.firefox",
            "org.mozilla.firefox_beta", "org.mozilla.fenix", "com.brave.browser", "com.microsoft.emmx", "com.opera.browser", "com.opera.mini.native",
            "com.duckduckgo.mobile.android", "com.kiwibrowser.browser", "com.vivaldi.browser", "com.android.browser", "com.mi.globalbrowser",
            "com.UCMobile.intl", "mark.via.gp", "com.heytap.browser", "com.coloros.browser", "com.google.android.apps.chrome")
        val BAD_HOSTS = listOf("youtube.com", "youtu.be", "instagram.com", "tiktok.com", "facebook.com", "fb.watch")
        /** The app that is on screen right now, or "" when the accessibility service is off or the window cannot be read. Used by the quick lock. */
        fun current(): ReelWatcher? = instance
        fun goBack(): Boolean = try { instance?.performGlobalAction(GLOBAL_ACTION_BACK) == true } catch (_: Throwable) { false }
        fun goHome(): Boolean = try { instance?.performGlobalAction(GLOBAL_ACTION_HOME) == true } catch (_: Throwable) { false }
        /** If the finger gesture is not allowed, press the smallest clickable thing under the point. */
        fun clickAt(x: Int, y: Int): Boolean = try {
            var best: AccessibilityNodeInfo? = null
            var area = Long.MAX_VALUE
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            instance?.rootInActiveWindow?.let { queue.add(it) }
            var seen = 0
            val r = android.graphics.Rect()
            while (queue.isNotEmpty() && seen++ < 700) {
                val n = queue.removeFirst()
                n.getBoundsInScreen(r)
                val a = r.width().toLong() * r.height()
                if (n.isClickable && r.contains(x, y) && a < area) { best = n; area = a }
                for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
            }
            best?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        } catch (_: Throwable) { false }
        /** Puts text into the focused box. Password boxes are left alone. */
        fun typeText(text: String): Boolean = try {
            val n = instance?.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            if (n == null || n.isPassword) false else n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,
                android.os.Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
        } catch (_: Throwable) { false }
        /** One finger stroke for the AI (a tap when start == end). Screen px; needs Android 7+. */
        fun gesture(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long): Boolean {
            val s = instance ?: return false
            if (android.os.Build.VERSION.SDK_INT < 24) return false
            return try {
                val path = android.graphics.Path().apply { moveTo(x1, y1); if (x1 != x2 || y1 != y2) lineTo(x2, y2) }
                val stroke = android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, ms)
                s.dispatchGesture(android.accessibilityservice.GestureDescription.Builder().addStroke(stroke).build(), null, null)
            } catch (_: Throwable) { false }
        }
        fun frontPkg(): String = try { instance?.rootInActiveWindow?.packageName?.toString() ?: "" } catch (e: Throwable) { "" }
        /** Visible on-screen node labels and bounds (in screen px) for fast multi-item screen marking. */
        fun screenElements(): List<Pair<String, Rect>> {
            val out = ArrayList<Pair<String, Rect>>()
            val root = try { instance?.rootInActiveWindow } catch (_: Throwable) { null } ?: return out
            val q = ArrayDeque<AccessibilityNodeInfo>()
            q.add(root)
            var visited = 0
            while (q.isNotEmpty() && visited < 700) {
                val n = q.removeFirst()
                visited++
                try {
                    val label = if (n.isPassword) "" else if (n.isEditable) "Text box" else (n.text?.toString()?.takeIf { it.isNotBlank() } ?: n.contentDescription?.toString())?.trim().orEmpty()
                    if (label.isNotEmpty() && label.length <= 80 && n.isVisibleToUser) {
                        val r = Rect()
                        n.getBoundsInScreen(r)
                        if (!r.isEmpty && r.width() >= 12 && r.height() >= 12) out.add(label to r)
                    }
                    for (i in 0 until n.childCount) n.getChild(i)?.let { q.add(it) }
                } catch (_: Throwable) { }
            }
            return out
        }
        val APPS = setOf("com.google.android.youtube", "com.instagram.android", "com.instagram.lite", "com.facebook.katana",
            "com.facebook.lite", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.snapchat.android")
        val NAMES = mapOf("com.google.android.youtube" to "YouTube", "com.instagram.android" to "Instagram", "com.instagram.lite" to "Instagram",
            "com.facebook.katana" to "Facebook", "com.facebook.lite" to "Facebook", "com.zhiliaoapp.musically" to "TikTok",
            "com.ss.android.ugc.trill" to "TikTok", "com.snapchat.android" to "Snapchat")
        private val LABELS = setOf("like", "dislike", "comment", "comments", "share", "remix", "subscribe", "subscribed", "follow", "following",
            "more", "search", "shorts", "home", "reels", "create", "library", "inbox", "profile", "audio", "original audio", "save", "send",
            "mute", "unmute", "pause", "play", "back", "close", "menu", "options", "more options", "add comment", "sound", "use this sound")
    }
}
