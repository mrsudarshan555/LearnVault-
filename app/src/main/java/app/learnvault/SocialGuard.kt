package app.learnvault

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo

/**
 * सोशल ऐप की कौन सी स्क्रीन खुली है, यह पहचानता है: Shorts, Reels, Explore, घर का feed.
 * सिर्फ़ view id पर भरोसा नहीं किया गया — YouTube/Instagram हर update में id बदलते हैं,
 * इसलिए id न मिले तो contentDescription से दूसरा रास्ता है.
 */
object SocialGuard {
    const val YT = "com.google.android.youtube"
    const val IG = "com.instagram.android"
    const val FB = "com.facebook.katana"
    const val SC = "com.snapchat.android"
    const val TT = "com.zhiliaoapp.musically"

    private val YT_SHORTS = listOf(
        "$YT:id/reel_recycler", "$YT:id/reel_player_page_container",
        "$YT:id/shorts_container", "$YT:id/reel_watch_fragment_root")
    private val YT_SEARCH = listOf("$YT:id/search_edit_text", "$YT:id/search_box")
    private val YT_CHANNEL = listOf(
        "$YT:id/channel_name", "$YT:id/owner_name", "$YT:id/byline",
        "$YT:id/channel_navigation_container")
    private val YT_HOME = listOf("$YT:id/pivot_bar", "$YT:id/results")

    // स्क्रीन के अपने views (ये तभी दिखते हैं जब वह स्क्रीन खुली हो)
    private val IG_REELS = listOf(
        "$IG:id/clips_viewer_view_pager", "$IG:id/reel_viewer_root", "$IG:id/clips_viewer_root")
    private val IG_EXPLORE = listOf("$IG:id/explore_recycler_view")
    private val IG_FEED = listOf("$IG:id/main_feed_recycler_view")
    // नीचे की tab-bar के बटन: ये हर स्क्रीन पर दिखते हैं, इसलिए सिर्फ़ तब गिने जाते हैं जब वही tab चुनी हुई हो
    private val IG_REELS_TAB = listOf("$IG:id/clips_tab")
    private val IG_EXPLORE_TAB = listOf("$IG:id/search_tab")
    private val IG_FEED_TAB = listOf("$IG:id/feed_tab")

    private val FB_BAD = listOf("$FB:id/reels_viewer", "$FB:id/feed_story_container")
    private val FB_TAB = listOf("$FB:id/video_home_tab")
    private val SC_BAD = listOf("$SC:id/spotlight_page", "$SC:id/discover_page")
    private val SC_TAB = listOf("$SC:id/ngs_spotlight_icon_container")

    fun isSocial(pkg: String) = pkg == YT || pkg == IG || pkg == FB || pkg == SC || pkg == TT

    private fun has(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            try {
                val l = root.findAccessibilityNodeInfosByViewId(id)
                if (l != null && l.isNotEmpty()) {
                    for (n in l) if (n.isVisibleToUser) return true
                }
            } catch (e: Throwable) { }
        }
        return false
    }

    /** Tab-bar बटन: दिखता हो और चुना हुआ (selected) हो. */
    private fun hasTab(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            try {
                val l = root.findAccessibilityNodeInfosByViewId(id)
                if (l != null && l.isNotEmpty()) {
                    for (n in l) if (n.isVisibleToUser && n.isSelected) return true
                }
            } catch (e: Throwable) { }
        }
        return false
    }

    /** पहला दिखने वाला text जो इनमें से किसी id में हो. */
    private fun text(root: AccessibilityNodeInfo, ids: List<String>): String? {
        for (id in ids) {
            try {
                for (n in root.findAccessibilityNodeInfosByViewId(id)) {
                    val t = n.text?.toString()?.trim() ?: n.contentDescription?.toString()?.trim()
                    if (!t.isNullOrEmpty() && t.length <= 60) return t
                }
            } catch (e: Throwable) { }
        }
        return null
    }

    /** id न मिले तो: "Go to channel <नाम>" जैसे contentDescription से चैनल ढूँढो. */
    private fun channelByDesc(n: AccessibilityNodeInfo?, depth: Int, budget: IntArray): String? {
        if (n == null || depth > 24 || budget[0] <= 0) return null
        budget[0]--
        val d = n.contentDescription?.toString() ?: ""
        if (d.length in 4..70) {
            val l = d.lowercase()
            for (p in arrayOf("go to channel ", "channel ", "visit channel ")) {
                if (l.startsWith(p)) return d.substring(p.length).trim()
            }
        }
        for (i in 0 until n.childCount) {
            val r = channelByDesc(n.getChild(i), depth + 1, budget)
            if (r != null) return r
        }
        return null
    }

    fun ytChannel(root: AccessibilityNodeInfo): String? =
        text(root, YT_CHANNEL) ?: channelByDesc(root, 0, intArrayOf(500))

    fun ytIsShorts(root: AccessibilityNodeInfo): Boolean = has(root, YT_SHORTS)
    fun ytIsSearch(root: AccessibilityNodeInfo): Boolean = has(root, YT_SEARCH)

    /**
     * Focus के "social" नियम की वजह, वरना null.
     * YouTube यहाँ सिर्फ़ Shorts के लिए देखा जाता है; चैनल की जाँच ReelWatcher करता है.
     */
    @Suppress("UNUSED_PARAMETER")
    fun reason(ctx: Context, pkg: String, root: AccessibilityNodeInfo): String? = when (pkg) {
        YT -> if (ytIsShorts(root)) "Shorts are closed during focus" else null
        IG -> when {
            has(root, IG_REELS) || hasTab(root, IG_REELS_TAB) -> "Reels are closed during focus"
            has(root, IG_EXPLORE) || hasTab(root, IG_EXPLORE_TAB) -> "Explore is closed during focus"
            has(root, IG_FEED) || hasTab(root, IG_FEED_TAB) -> "The Instagram feed is closed during focus"
            else -> null
        }
        FB -> if (has(root, FB_BAD) || hasTab(root, FB_TAB)) "Facebook video feed is closed during focus" else null
        SC -> if (has(root, SC_BAD) || hasTab(root, SC_TAB)) "Spotlight is closed during focus" else null
        TT -> "TikTok is closed during focus"
        else -> null
    }
}
