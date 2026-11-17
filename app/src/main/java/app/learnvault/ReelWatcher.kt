package app.learnvault

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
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

    /** Screen on / unlocked: the phone lock checks the rules each time the learner comes back to the phone. */
    private val screenRx = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            when (i?.action) {
                Intent.ACTION_SCREEN_OFF -> { screenOn = false; stopLockTick(); leave() }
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

    override fun onInterrupt() { leave() }
    override fun onDestroy() {
        connected = false
        super.onDestroy()
    }
    override fun onUnbind(intent: Intent?): Boolean {
        connected = false
        leave()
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
        val was = inReel
        inReel = false; curKey = ""; candKey = ""; inAd = false
        try { ReelSessions.end(applicationContext) } catch (e: Throwable) { }
    }

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        e ?: return
        val p = e.packageName?.toString() ?: return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui") { lastPkg = p; lastPkgAt = System.currentTimeMillis() }
        if (screenOn) scheduleLock(10)
        if (p !in APPS) {
            // another app came to the front: the reel is over (its screen is never read)
            if (inReel && e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && p != "com.android.systemui") leave()
            return
        }
        if (!on()) return
        pkg = p
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            val n = System.currentTimeMillis()
            if (n - lastScrollAt > 700) scrollN++
            lastScrollAt = n
        }
        schedule(400)
    }

    private fun shortPkg(): String = pkg.substringAfterLast('.')

    private fun schedule(ms: Long) {
        if (queued) return
        queued = true
        h.postDelayed({ queued = false; try { check() } catch (e: Throwable) { } }, ms)
    }

    private fun check() {
        // Stop was pressed: finish quietly, read nothing more, schedule nothing more
        if (!on()) { if (inReel) leave(); return }
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val s = Scan(pkg, resources.displayMetrics.heightPixels, resources.displayMetrics.widthPixels)
        s.walk(root, 0)
        s.resolve()
        if (!s.player) { RLog.add(shortPkg() + ": no reel on screen"); if (inReel) leave(); return }
        inReel = true
        ReelSessions.touch()
        if (s.progress >= 0f) ReelSessions.progress(s.progress)
        // look again every 1.5 s while a reel is open, so the progress bar of the video can be followed
        if (!pollQueued) { pollQueued = true; h.postDelayed({ pollQueued = false; if (inReel) schedule(0) }, 1500) }
        RLog.add(shortPkg() + ": reel on screen | title=\"" + s.caption.take(40) + "\" | by=\"" + s.author.take(24) + "\" | bar=" + (if (s.progress >= 0f) "yes" else "none") + (if (s.ad) " | AD" else ""))
        if (s.ad) { if (!inAd) { ReelSessions.end(applicationContext); inAd = true; curKey = ""; candKey = "" }; return }
        inAd = false
        val now = System.currentTimeMillis()
        val key = titleKey(s.caption)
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
            return
        }
        curKey = newKey; candKey = ""; scrollAtStart = scrollN; seen[newKey] = now
        val yt = pkg == "com.google.android.youtube"
        RLog.add("COUNTED new reel: " + s.caption.take(40))
        ReelSessions.start(applicationContext, NAMES[pkg] ?: "Reel", if (yt) 2 else 1, s.caption, s.author)
        // with "count only reels that are not for my goal" on, a good (or not yet known) channel does not count
        if (ChannelGate.offGoal(this, NAMES[pkg] ?: "Reel", s.author, s.caption) == true && StudyLock.reelSeen(this)) burst(200, 1200)
        val shotId = ReelSessions.currentId()
        val shotKey = newKey
        // wait a moment so the new reel is really on screen, then take one small picture of it
        if (shotId != null && Store(this).trkReels) h.postDelayed({ if (inReel && curKey == shotKey) Shots.capture(this, shotId) }, 2500)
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
                if (n.isVisibleToUser && r.height() >= screenH * 0.6) player = true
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
                "com.google.android.youtube" -> id.contains(":id/reel_")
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
