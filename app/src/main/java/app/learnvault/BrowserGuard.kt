package app.learnvault

import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Website Study Mode: browser का पता-बार पढ़कर तय करता है कि यह पेज खुला रहे या नहीं.
 * VPN नहीं लगाया गया — एक और VPN चालू हो तो Android दूसरी को चलने नहीं देता, और
 * Play Store पर VpnService वाली ऐप की जाँच कड़ी है. पता-बार पढ़ना पाँचों बड़े browsers में चलता है.
 * सीमा: पता-बार छिपा हो (पूरी स्क्रीन वीडियो) तो आख़िरी पढ़ा हुआ host 4 सेकंड तक माना जाता है.
 */
object BrowserGuard {

    /** package -> पता-बार के view id (एक ही browser के अलग version के लिए कई id). */
    private val BARS: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf(
            "com.android.chrome:id/url_bar", "com.android.chrome:id/location_bar"),
        "com.chrome.beta" to listOf("com.chrome.beta:id/url_bar"),
        "com.chrome.dev" to listOf("com.chrome.dev:id/url_bar"),
        "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
        "org.mozilla.firefox" to listOf(
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "org.mozilla.firefox:id/url_bar_title"),
        "org.mozilla.focus" to listOf("org.mozilla.focus:id/mozac_browser_toolbar_url_view"),
        "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
        "com.opera.mini.native" to listOf("com.opera.mini.native:id/url_field"),
        "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
        "com.sec.android.app.sbrowser" to listOf(
            "com.sec.android.app.sbrowser:id/location_bar_edit_text",
            "com.sec.android.app.sbrowser:id/sbrowser_url_bar"),
        "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
        "com.UCMobile.intl" to listOf("com.UCMobile.intl:id/address_text"),
        "com.vivaldi.browser" to listOf("com.vivaldi.browser:id/url_bar"),
        "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
        "mark.via.gp" to listOf("mark.via.gp:id/url_bar")
    )

    /** जिन hosts को कभी नहीं रोकना (वरना browser का अपना पेज भी बंद हो जाए). */
    private val NEVER = setOf("", "about", "chrome", "newtab")

    @Volatile private var lastHost = ""
    @Volatile private var lastHostAt = 0L

    /** इस browser का पता-बार id हमें मालूम है. */
    fun isKnownBar(pkg: String): Boolean = BARS.containsKey(pkg)

    /** कोई भी browser: जिसका पता-बार पढ़ सकते हैं, या ReelWatcher की बड़ी सूची वाला. */
    fun isBrowser(pkg: String): Boolean = BARS.containsKey(pkg) || pkg in ReelWatcher.BROWSERS

    private fun textOf(root: AccessibilityNodeInfo, id: String): String? = try {
        val l = root.findAccessibilityNodeInfosByViewId(id)
        var out: String? = null
        for (n in l) {
            val t = n.text?.toString()?.trim()
            if (!t.isNullOrEmpty()) { out = t; break }
        }
        out
    } catch (e: Throwable) { null }

    /** अभी स्क्रीन पर कौन सा पता है (मिला नहीं तो null). */
    fun urlOf(root: AccessibilityNodeInfo, pkg: String): String? {
        val ids = BARS[pkg] ?: return null
        for (id in ids) {
            val t = textOf(root, id)
            if (!t.isNullOrEmpty()) return t
        }
        return null
    }

    /** "Close feeds" (social flag): in a browser these sites are closed, the same way the apps are. */
    private val SOCIAL = listOf(
        "instagram.com", "facebook.com", "fb.com", "fb.watch", "m.me", "tiktok.com", "x.com", "twitter.com", "t.co",
        "snapchat.com", "reddit.com", "threads.net", "pinterest.com", "tumblr.com", "twitch.tv", "9gag.com", "discord.com")

    private val ADULT = listOf(
        "porn", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "onlyfans", "brazzers", "hentai", "chaturbate",
        "stripchat", "spankbang", "xxx", "nsfw", "camsoda", "livejasmin", "erome", "rule34", "fapello", "motherless")

    /** "सेक्स/adult" जैसे साफ़ नामों वाले hosts; "essex.ac.uk" जैसे नाम न पकड़ने के लिए छोटे शब्द सिर्फ़ पूरे हिस्से पर मिलाए जाते हैं. */
    fun isAdultHost(host: String): Boolean {
        if (host.isEmpty()) return false
        if (ADULT.any { host.contains(it) }) return true
        return host.split('.', '-').any { it == "sex" || it == "sexy" || it == "adult" || it == "nude" || it == "nudes" }
    }

    /**
     * यह पेज बंद करना है? वजह लौटाता है, वरना null.
     * दो नियम: (1) "Close feeds" चालू हो तो सोशल साइट्स और YouTube Shorts बंद (सूची की ज़रूरत नहीं);
     * (2) "Only my websites" चालू हो और सूची ख़ाली न हो तो सूची के बाहर की साइट बंद.
     * सूची ख़ाली हो तो (2) कुछ नहीं रोकता (अधूरी सेटिंग से पूरा browser बंद न हो).
     */
    fun blockedReason(ctx: Context, pkg: String, root: AccessibilityNodeInfo): String? {
        if (!isBrowser(pkg)) return null
        val listOn = FocusGuard.webList(ctx) && StudyAllow.hasSites(ctx)
        val socialOn = FocusGuard.social(ctx)
        val adultOn = FocusGuard.adult(ctx)
        val gAllow = FocusGuard.groupAllowedSites(ctx)
        val gBlock = FocusGuard.groupBlockedSites(ctx)
        if (!listOn && !socialOn && !adultOn && gAllow.isEmpty() && gBlock.isEmpty()) return null
        // पता-बार न पढ़ पाएँ तो सूची लागू नहीं हो सकती: ऐसा browser पूरा बंद (वरना सूची को बायपास करने का रास्ता खुला रहता)
        if (!isKnownBar(pkg)) return if (listOn || gAllow.isNotEmpty()) "Use Chrome for study during focus" else null

        val raw = urlOf(root, pkg)
        val now = System.currentTimeMillis()
        val host: String
        if (raw.isNullOrBlank()) {
            // पता-बार छिपा है: थोड़ी देर पहले का पता चलने दो, उसके बाद चुप रहो
            if (now - lastHostAt > 4000L) return null
            host = lastHost
        } else {
            host = StudyAllow.domain(raw)
            if (host.isNotEmpty()) { lastHost = host; lastHostAt = now }
        }
        if (host in NEVER) return null
        if (gBlock.any { host == it || host.endsWith(".$it") }) return "$host is blocked in this group"
        if (gAllow.isNotEmpty() && gAllow.none { host == it || host.endsWith(".$it") } && !(listOn && StudyAllow.siteAllowed(ctx, host))) return "$host is not on this group's list"
        if (adultOn && isAdultHost(host)) return "Adult sites are closed during focus"
        if (socialOn) {
            if (SOCIAL.any { host == it || host.endsWith(".$it") }) return "$host is closed during focus"
            if (!raw.isNullOrBlank() && (host == "youtube.com" || host.endsWith(".youtube.com")) && raw.lowercase().contains("/shorts"))
                return "YouTube Shorts are closed during focus"
        }
        if (listOn && !StudyAllow.siteAllowed(ctx, host)) return "$host is not on your study list"
        return null
    }

    fun forget() { lastHost = ""; lastHostAt = 0L }
}
