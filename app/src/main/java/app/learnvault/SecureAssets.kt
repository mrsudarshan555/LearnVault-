package app.learnvault

import android.content.Context
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

object SecureAssets {
    private const val KEY_HEX = "95b4640fd7f6e69fdc71f47d8eb2785f9955d2d9aef13b3ef0808364abe218b5"
    private const val DIR = "secure/"
    private val names = setOf("index.html", "community2.js", "logo.webp", "ai_assistant_icon.webp")
    private val cache = HashMap<String, ByteArray>()
    private val key by lazy(LazyThreadSafetyMode.NONE) {
        ByteArray(KEY_HEX.length / 2) { i ->
            val hi = Character.digit(KEY_HEX[i * 2], 16)
            val lo = Character.digit(KEY_HEX[i * 2 + 1], 16)
            ((hi shl 4) or lo).toByte()
        }
    }

    fun response(context: Context, path: String): WebResourceResponse? {
        val name = path.removePrefix("/assets/")
        if (name !in names) return null
        val data = load(context, name) ?: return null
        val mime = when {
            name.endsWith(".html") -> "text/html"
            name.endsWith(".js") -> "application/javascript"
            name.endsWith(".webp") -> "image/webp"
            else -> "application/octet-stream"
        }
        val charset = if (mime.startsWith("text/") || mime == "application/javascript") "UTF-8" else null
        return WebResourceResponse(mime, charset, ByteArrayInputStream(data))
    }

    private fun load(context: Context, name: String): ByteArray? = synchronized(cache) {
        cache[name] ?: decrypt(context, name)?.also { cache[name] = it }
    }

    private fun decrypt(context: Context, name: String): ByteArray? = try {
        val raw = context.assets.open(DIR + name + ".bin").use { it.readBytes() }
        if (raw.size < 29) null
        else {
            val iv = raw.copyOfRange(0, 12)
            val body = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.doFinal(body)
        }
    } catch (e: Throwable) {
        null
    }
}
