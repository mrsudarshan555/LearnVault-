package app.learnvault

import android.content.Context
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Speech to text on the phone (Vosk). The audio is zeroed right after use and never written to disk or sent anywhere. */
class VoskTranscriber(modelDir: File) {
    private val model = Model(modelDir.absolutePath)
    fun transcribe(pcm: ShortArray, rate: Int): String {
        val rec = Recognizer(model, rate.toFloat())
        try {
            var off = 0
            while (off < pcm.size) {
                val chunk = pcm.copyOfRange(off, minOf(off + 4000, pcm.size))
                rec.acceptWaveForm(chunk, chunk.size); off += 4000
                java.util.Arrays.fill(chunk, 0)
            }
            return JSONObject(rec.finalResult).optString("text")
        } finally { rec.close(); java.util.Arrays.fill(pcm, 0) }
    }
    fun close() { try { model.close() } catch (e: Exception) { } }
}

/** The speech model is downloaded once (about 40 MB). It is the only big file the app keeps. */
object Models {
    const val HI = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"
    const val EN = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
    fun url(lang: String) = if (lang == "en") EN else HI
    private fun name(url: String) = url.substringAfterLast('/').removeSuffix(".zip")
    fun existing(c: Context, lang: String): File? = File(c.filesDir, "models/" + name(url(lang))).takeIf { File(it, "am").exists() }

    /** Blocking: call from a background thread. */
    fun ensure(c: Context, lang: String, onProgress: (Int) -> Unit): File {
        existing(c, lang)?.let { return it }
        val root = File(c.filesDir, "models").apply { mkdirs() }
        val tmp = File(c.filesDir, "model.zip")
        val con = URL(url(lang)).openConnection() as HttpURLConnection
        con.connectTimeout = 15000; con.readTimeout = 30000
        val total = con.contentLength
        con.inputStream.use { i -> tmp.outputStream().use { o ->
            val b = ByteArray(65536); var done = 0L; var last = -1
            while (true) {
                val r = i.read(b); if (r < 0) break
                o.write(b, 0, r); done += r
                if (total > 0) { val p = (done * 100 / total).toInt(); if (p != last) { last = p; onProgress(p) } }
            }
        } }
        ZipInputStream(tmp.inputStream()).use { z ->
            var e = z.nextEntry
            while (e != null) {
                val f = File(root, e.name)
                if (!f.canonicalPath.startsWith(root.canonicalPath)) throw SecurityException("bad zip")
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it) } }
                e = z.nextEntry
            }
        }
        tmp.delete()
        return existing(c, lang) ?: error("Model folder not found after unzip")
    }
}
