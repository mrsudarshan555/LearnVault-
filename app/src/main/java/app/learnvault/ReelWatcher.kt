package app.learnvault

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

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
    private val off = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) { leave() } }

    override fun onServiceConnected() {
        super.onServiceConnected()
        try { registerReceiver(off, IntentFilter(Intent.ACTION_SCREEN_OFF)) } catch (e: Exception) { }
    }

    override fun onInterrupt() { leave() }
    override fun onUnbind(intent: Intent?): Boolean { leave(); try { unregisterReceiver(off) } catch (e: Exception) { }; return super.onUnbind(intent) }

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
        if (!s.player) { if (inReel) leave(); return }
        inReel = true
        ReelSessions.touch()
        if (s.progress >= 0f) ReelSessions.progress(s.progress)
        // look again every 1.5 s while a reel is open, so the progress bar of the video can be followed
        if (!pollQueued) { pollQueued = true; h.postDelayed({ pollQueued = false; if (inReel) schedule(0) }, 1500) }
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
            if (!sameKey(newKey, curKey)) ReelSessions.end(applicationContext)
            seen[old] = now; curKey = newKey; candKey = ""; scrollAtStart = scrollN
            return
        }
        curKey = newKey; candKey = ""; scrollAtStart = scrollN; seen[newKey] = now
        val yt = pkg == "com.google.android.youtube"
        ReelSessions.start(applicationContext, NAMES[pkg] ?: "Reel", if (yt) 2 else 1, s.caption, s.author)
        val shotId = ReelSessions.currentId()
        val shotKey = newKey
        // wait a moment so the new reel is really on screen, then take one small picture of it
        if (shotId != null && Store(this).trkReels) h.postDelayed({ if (inReel && curKey == shotKey) Shots.capture(this, shotId) }, 900)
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
