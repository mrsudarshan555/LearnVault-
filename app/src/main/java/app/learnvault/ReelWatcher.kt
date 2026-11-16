package app.learnvault

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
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
    private var lastSig = ""
    private var cand = ""
    private var candSince = 0L
    private var scrollN = 0
    private var lastScrollAt = 0L
    private var queued = false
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
        if (n - enabledAt > 3000) { enabledAt = n; enabled = Store(this).trkReels }
        return enabled
    }

    private fun leave() {
        val was = inReel
        inReel = false; lastSig = ""; cand = ""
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
        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        val s = Scan(pkg)
        s.walk(root, 0)
        if (!s.player) { if (inReel) leave(); return }
        inReel = true
        ReelSessions.touch()
        if (s.ad) { if (lastSig != "ad") { ReelSessions.end(applicationContext); lastSig = "ad"; cand = "" }; return }
        val sig = if (s.caption.isNotBlank() || s.author.isNotBlank()) (s.author + "|" + s.caption).take(300).hashCode().toString() else "s$scrollN"
        val now = System.currentTimeMillis()
        if (sig == lastSig) { cand = sig; return }
        if (sig != cand) { cand = sig; candSince = now; schedule(400); return }
        if (now - candSince < 350) { schedule(400); return }
        lastSig = sig
        val yt = pkg == "com.google.android.youtube"
        ReelSessions.start(applicationContext, NAMES[pkg] ?: "Reel", if (yt) 2 else 1, s.caption, s.author)
    }

    /** One pass over the screen: is the reel player there, is it an ad, what is its caption and name. */
    private class Scan(val pkg: String) {
        var player = pkg == "com.zhiliaoapp.musically" || pkg == "com.ss.android.ugc.trill"
        var ad = false
        var caption = ""
        var author = ""
        private var count = 0
        private var best = ""

        fun walk(n: AccessibilityNodeInfo?, depth: Int) {
            if (n == null || count > 450 || depth > 30) return
            count++
            val id = (n.viewIdResourceName ?: "").lowercase()
            val desc = n.contentDescription?.toString() ?: ""
            val text = n.text?.toString() ?: ""
            if (isPlayer(id, desc)) player = true
            if (!n.isPassword && !n.isEditable && n.isVisibleToUser) {
                val t = (if (text.isNotBlank()) text else desc).trim()
                if (t.isNotEmpty()) {
                    if (isAd(t, id)) ad = true
                    else if (t.length in 3..400 && !isLabel(t)) {
                        if (author.isEmpty() && (id.contains("author") || id.contains("username") || id.contains("channel") || id.contains("owner") || id.contains("byline"))) author = t.take(80)
                        else if (id.contains("caption") || id.contains("description") || id.contains("title") || id.contains("reel_")) { if (t.length > caption.length) caption = t }
                        else if (t.length >= 12 && t.length > best.length) best = t
                    }
                }
            }
            for (i in 0 until n.childCount) walk(n.getChild(i), depth + 1)
            if (depth == 0 && caption.isBlank()) caption = best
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
