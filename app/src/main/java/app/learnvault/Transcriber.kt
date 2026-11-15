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

/** The Hindi speech model (about 40 MB) is packed inside the app. Other languages are downloaded once (resumable). */
object Models {
    const val HI = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"
    const val EN = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
    fun url(lang: String) = if (lang == "en") EN else HI
    private fun name(url: String) = url.substringAfterLast('/').removeSuffix(".zip")
    fun existing(c: Context, lang: String): File? = File(c.filesDir, "models/" + name(url(lang))).takeIf { File(it, "am").exists() }

    /** True when this language's model came inside the app (so no download is needed). */
    fun bundled(c: Context, lang: String): Boolean =
        try { c.assets.list("")?.contains(name(url(lang)) + ".zip") == true } catch (e: Exception) { false }
    fun ready(c: Context, lang: String) = existing(c, lang) != null || bundled(c, lang)

    private fun unzip(input: java.io.InputStream, root: File) {
        ZipInputStream(input).use { z ->
            var e = z.nextEntry
            while (e != null) {
                val f = File(root, e.name)
                if (!f.canonicalPath.startsWith(root.canonicalPath)) throw SecurityException("bad zip")
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it) } }
                e = z.nextEntry
            }
        }
    }

    /** Unpacks into a temporary folder first and moves it into place only when complete, so a half-finished unpack is never used. */
    private fun install(c: Context, input: java.io.InputStream, n: String) {
        val tmp = File(c.filesDir, "models_tmp"); tmp.deleteRecursively(); tmp.mkdirs()
        try {
            unzip(input, tmp)
            val root = File(c.filesDir, "models").apply { mkdirs() }
            File(root, n).deleteRecursively()
            if (!File(tmp, n).renameTo(File(root, n))) throw java.io.IOException("could not place the model")
        } finally { tmp.deleteRecursively() }
    }

    /** Blocking: call from a background thread. Uses the copy inside the app when there is one, else downloads. */
    @Synchronized fun ensure(c: Context, lang: String, onProgress: (Int) -> Unit): File {
        existing(c, lang)?.let { return it }
        val root = File(c.filesDir, "models").apply { mkdirs() }
        val n = name(url(lang))
        if (bundled(c, lang)) {
            onProgress(0)
            install(c, c.assets.open("$n.zip"), n)
            onProgress(100)
            existing(c, lang)?.let { return it }
        }
        val part = File(c.filesDir, "$n.part")
        var tries = 0
        while (true) {
            try { download(url(lang), part, onProgress); break }
            catch (e: java.io.IOException) { if (++tries >= 4) throw e; try { Thread.sleep(2000L * tries) } catch (x: InterruptedException) { throw e } }
        }
        try { install(c, part.inputStream(), n) } catch (e: Exception) { part.delete(); throw e }   // a broken file is never kept
        part.delete()
        return existing(c, lang) ?: error("Model folder not found after unzip")
    }

    /** Download that continues where it stopped, if the internet drops. */
    private fun download(url: String, part: File, onProgress: (Int) -> Unit) {
        var have = if (part.exists()) part.length() else 0L
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 20000; con.readTimeout = 60000
        if (have > 0) con.setRequestProperty("Range", "bytes=$have-")
        val code = con.responseCode
        if (code == 416) return                                   // file was already complete
        if (code != 200 && code != 206) throw java.io.IOException("server said $code")
        if (code == 200) have = 0L                                  // server ignored the range: start again
        val total = have + con.contentLengthLong
        java.io.FileOutputStream(part, have > 0).use { o -> con.inputStream.use { i ->
            val b = ByteArray(65536); var done = have; var last = -1
            while (true) {
                val r = i.read(b); if (r < 0) break
                o.write(b, 0, r); done += r
                if (total > 0) { val p = (done * 100 / total).toInt(); if (p != last) { last = p; onProgress(p) } }
            }
        } }
    }
}
