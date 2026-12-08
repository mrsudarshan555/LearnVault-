package app.learnvault

import android.content.Context
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Saves each connector's website icon on the phone the first time it is shown with internet,
 * so it still shows when the phone is offline. Files live in filesDir/icons and are served
 * to the page at /icons/<name>.png (see MainActivity: WebViewAssetLoader path handler).
 */
object IconCache {
    private val SLUG = Regex("^[a-z0-9-]{1,80}$")
    private val HOST = Regex("^[a-z0-9]([a-z0-9.-]{0,98}[a-z0-9])?\\.[a-z]{2,}$")
    private val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
    private val busy = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

    fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "icons")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun save(ctx: Context, slug: String, domain: String) {
        val s = slug.lowercase()
        val h = domain.lowercase()
        if (!SLUG.matches(s) || !HOST.matches(h)) return
        val out = File(dir(ctx), "$s.png")
        if (out.exists() && out.length() > 200) return
        if (busy.putIfAbsent(s, true) != null) return
        pool.execute {
            try {
                val c = URL("https://www.google.com/s2/favicons?domain=$h&sz=64").openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.instanceFollowRedirects = true
                if (c.responseCode == 200) {
                    val buf = ByteArrayOutputStream()
                    c.inputStream.use { ins ->
                        val b = ByteArray(8192)
                        while (true) {
                            val n = ins.read(b)
                            if (n < 0) break
                            buf.write(b, 0, n)
                            if (buf.size() > 300_000) break
                        }
                    }
                    val bytes = buf.toByteArray()
                    // a real icon is more than a few hundred bytes; skip tiny placeholder images
                    if (bytes.size in 400..300_000) {
                        val tmp = File(out.parentFile, "$s.tmp")
                        tmp.writeBytes(bytes)
                        tmp.renameTo(out)
                    }
                }
                c.disconnect()
            } catch (e: Exception) {
            } finally {
                busy.remove(s)
            }
        }
    }
}
