package app.learnvault

import android.net.Uri

/** Works out platform and kind (0 = video, 1 = reel, 2 = short) from a shared link. */
object LinkParser {
    data class Parsed(val url: String, val platform: String, val kind: Int, val title: String, val thumb: String)

    private val urlRe = Regex("""https?://\S+""")
    private fun hostIs(host: String, domain: String) = host == domain || host.endsWith(".$domain")

    /** Every different link found in a pasted text (the learner may paste several at once). */
    fun parseAll(text: String): List<Parsed> =
        urlRe.findAll(text).map { it.value.trimEnd('.', ',', ')', '"') }.distinct().mapNotNull { parse(it, null) }.distinctBy { it.url }.toList()

    fun parse(text: String, subject: String?): Parsed? {
        val m = urlRe.find(text) ?: return null
        val url = m.value.trimEnd('.', ',', ')', '"')
        val uri = Uri.parse(url)
        val host = (uri.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
        val path = uri.path ?: ""
        val pair: Pair<String, Int> = when {
            host == "youtu.be" -> "YouTube" to 0
            hostIs(host, "youtube.com") -> "YouTube" to (if (path.startsWith("/shorts")) 2 else 0)
            hostIs(host, "instagram.com") -> "Instagram" to (if (path.startsWith("/p/") || path.startsWith("/tv/")) 0 else 1)
            host == "fb.watch" -> "Facebook" to 0
            hostIs(host, "facebook.com") -> "Facebook" to (if (path.contains("/reel")) 1 else 0)
            hostIs(host, "tiktok.com") -> "TikTok" to 2
            else -> (if (host.isEmpty()) "Web" else host) to 0
        }
        var title = text.replace(url, "").replace(Regex("\\s+"), " ").trim()
        if (title.isEmpty()) title = subject?.trim().orEmpty()
        if (title.isEmpty()) title = pair.first + " " + listOf("video", "reel", "short")[pair.second]
        // YouTube thumbnails follow a fixed address, so they show up at once (other sites are looked up later)
        val ytId = when {
            host == "youtu.be" -> path.trim('/').substringBefore('/')
            hostIs(host, "youtube.com") ->
                if (path.startsWith("/shorts/") || path.startsWith("/embed/") || path.startsWith("/live/")) path.split('/').getOrElse(2) { "" }
                else uri.getQueryParameter("v") ?: ""
            else -> ""
        }
        val thumb = if (ytId.matches(Regex("[A-Za-z0-9_-]{6,15}"))) "https://i.ytimg.com/vi/$ytId/hqdefault.jpg" else ""
        return Parsed(url, pair.first, pair.second, title.take(120), thumb)
    }
}
