package app.learnvault

import android.net.Uri

/** Works out platform and kind (0 = video, 1 = reel, 2 = short) from a shared link. */
object LinkParser {
    data class Parsed(val url: String, val platform: String, val kind: Int, val title: String)

    private val urlRe = Regex("""https?://\S+""")

    fun parse(text: String, subject: String?): Parsed? {
        val m = urlRe.find(text) ?: return null
        val url = m.value.trimEnd('.', ',', ')', '"')
        val uri = Uri.parse(url)
        val host = (uri.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
        val path = uri.path ?: ""
        val pair: Pair<String, Int> = when {
            host == "youtu.be" -> "YouTube" to 0
            host.endsWith("youtube.com") -> "YouTube" to (if (path.startsWith("/shorts")) 2 else 0)
            host.endsWith("instagram.com") -> "Instagram" to (if (path.startsWith("/p/") || path.startsWith("/tv/")) 0 else 1)
            host == "fb.watch" -> "Facebook" to 0
            host.endsWith("facebook.com") -> "Facebook" to (if (path.contains("/reel")) 1 else 0)
            host.endsWith("tiktok.com") -> "TikTok" to 2
            else -> (if (host.isEmpty()) "Web" else host) to 0
        }
        var title = text.replace(url, "").replace(Regex("\\s+"), " ").trim()
        if (title.isEmpty()) title = subject?.trim().orEmpty()
        if (title.isEmpty()) title = pair.first + " " + listOf("video", "reel", "short")[pair.second]
        return Parsed(url, pair.first, pair.second, title.take(120))
    }
}
