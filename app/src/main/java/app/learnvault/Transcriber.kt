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

/**
 * Speech models are downloaded once, on demand, for the learner's language (resumable). None is packed inside the app.
 * Official Vosk small models: Hindi vosk-model-small-hi-0.22 (42 MB), Indian English vosk-model-small-en-in-0.4 (36 MB).
 * Audio itself is never written to disk or sent anywhere.
 */
object Models {
    const val HI = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"
    const val EN = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
    const val HI_MB = 42
    const val EN_MB = 36
    private const val MIN_ZIP_BYTES = 10_000_000L
    private const val MIN_FINAL_BYTES = 100_000L
    private const val MAX_MODEL_BYTES = 700L * 1024 * 1024
    private const val MAX_ZIP_ENTRIES = 2000

    /** v4.123: one small offline model per language (alphacephei.com/vosk/models). The key is the language code the app uses. Hindi is the fallback. */
    class Spec(val folder: String, val mb: Int, val label: String, val tag: String)
    val SPECS: Map<String, Spec> = linkedMapOf(
        "hi" to Spec("vosk-model-small-hi-0.22", 42, "Hindi / Hinglish", "hi-IN"),
        "en" to Spec("vosk-model-small-en-in-0.4", 36, "English (India)", "en-IN"),
        "gu" to Spec("vosk-model-small-gu-0.42", 100, "Gujarati", "gu-IN"),
        "te" to Spec("vosk-model-small-te-0.42", 58, "Telugu", "te-IN"),
        "es" to Spec("vosk-model-small-es-0.42", 39, "Spanish", "es-ES"),
        "fr" to Spec("vosk-model-small-fr-0.22", 41, "French", "fr-FR"),
        "de" to Spec("vosk-model-small-de-0.15", 45, "German", "de-DE"),
        "pt" to Spec("vosk-model-small-pt-0.3", 31, "Portuguese", "pt-BR"),
        "it" to Spec("vosk-model-small-it-0.22", 48, "Italian", "it-IT"),
        "nl" to Spec("vosk-model-small-nl-0.22", 39, "Dutch", "nl-NL"),
        "ru" to Spec("vosk-model-small-ru-0.22", 45, "Russian", "ru-RU"),
        "pl" to Spec("vosk-model-small-pl-0.22", 50, "Polish", "pl-PL"),
        "tr" to Spec("vosk-model-small-tr-0.3", 35, "Turkish", "tr-TR"),
        "fa" to Spec("vosk-model-small-fa-0.42", 53, "Persian", "fa-IR"),
        "zh" to Spec("vosk-model-small-cn-0.22", 42, "Chinese", "zh-CN"),
        "ja" to Spec("vosk-model-small-ja-0.22", 48, "Japanese", "ja-JP"),
        "ko" to Spec("vosk-model-small-ko-0.22", 82, "Korean", "ko-KR"),
        "vi" to Spec("vosk-model-small-vn-0.4", 32, "Vietnamese", "vi-VN")
    )
    fun spec(lang: String): Spec = SPECS[lang] ?: SPECS["hi"]!!
    /** The code to really use: the asked language when a model exists for it, else Hindi. */
    fun code(lang: String): String = if (SPECS.containsKey(lang)) lang else "hi"
    fun url(lang: String) = "https://alphacephei.com/vosk/models/" + spec(lang).folder + ".zip"
    fun expectedMB(lang: String) = spec(lang).mb
    private fun name(url: String) = url.substringAfterLast('/').removeSuffix(".zip")
    private fun partFile(c: Context, lang: String) = File(c.filesDir, name(url(lang)) + ".part")

    /** A folder is usable only when the files Vosk actually needs are there, so a half-unpacked model is never loaded. */
    private fun complete(dir: File): Boolean {
        val am = File(dir, "am/final.mdl")
        val conf = File(dir, "conf/mfcc.conf")
        val graph = File(dir, "graph")
        return am.isFile && am.length() > MIN_FINAL_BYTES && conf.isFile && graph.isDirectory &&
            (graph.listFiles()?.isNotEmpty() == true)
    }

    fun existing(c: Context, lang: String): File? = File(c.filesDir, "models/" + name(url(lang))).takeIf { complete(it) }

    /** True when this language's model came inside the app (so no download is needed). */
    fun bundled(c: Context, lang: String): Boolean =
        try { c.assets.list("")?.contains(name(url(lang)) + ".zip") == true } catch (e: Exception) { false }
    fun ready(c: Context, lang: String) = existing(c, lang) != null || bundled(c, lang)

    fun bytes(dir: File): Long = try {
        var n = 0L
        dir.walkTopDown().forEach { if (it.isFile) n += it.length() }
        n
    } catch (e: Exception) { 0L }

    fun installedBytes(c: Context, lang: String): Long = existing(c, lang)?.let { bytes(it) } ?: 0L
    fun partBytes(c: Context, lang: String): Long = partFile(c, lang).let { if (it.isFile) it.length() else 0L }

    /** Deletes only the chosen language's model and any half-downloaded file. The app can download it again later. */
    fun delete(c: Context, lang: String): Boolean {
        val dir = File(c.filesDir, "models/" + name(url(lang)))
        val part = partFile(c, lang)
        val a = if (dir.exists()) dir.deleteRecursively() else true
        val b = if (part.exists()) part.delete() else true
        return a && b
    }

    private fun unzip(input: java.io.InputStream, root: File) {
        val rootPath = root.canonicalPath
        val rootPrefix = rootPath + File.separator
        var total = 0L
        var entries = 0
        ZipInputStream(input).use { z ->
            var e = z.nextEntry
            while (e != null) {
                if (e.name.isBlank()) { e = z.nextEntry; continue }
                entries++
                if (entries > MAX_ZIP_ENTRIES) throw SecurityException("too many files in zip")
                val f = File(root, e.name)
                val dest = f.canonicalPath
                if (dest != rootPath && !dest.startsWith(rootPrefix)) throw SecurityException("bad zip")
                if (e.isDirectory) f.mkdirs() else {
                    f.parentFile?.mkdirs()
                    f.outputStream().use { out ->
                        val b = ByteArray(65536)
                        while (true) {
                            val n = z.read(b)
                            if (n < 0) break
                            total += n
                            if (total > MAX_MODEL_BYTES) throw java.io.IOException("model zip is too large")
                            out.write(b, 0, n)
                        }
                    }
                }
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
            val placed = File(tmp, n)
            if (!placed.renameTo(File(root, n))) throw java.io.IOException("could not place the model")
            if (!complete(File(root, n))) throw java.io.IOException("the model was unpacked but files are missing")
        } finally { tmp.deleteRecursively() }
    }

    /**
     * Blocking: call from a background thread. Uses the copy inside the app when there is one, else downloads.
     * [onProgress] gets percent, bytes done and total bytes (total is -1 when the server does not tell the size).
     */
    @Synchronized fun ensure(c: Context, lang: String, onProgress: (Int, Long, Long) -> Unit): File {
        existing(c, lang)?.let { return it }
        val root = File(c.filesDir, "models").apply { mkdirs() }
        val n = name(url(lang))
        if (bundled(c, lang)) {
            val expected = expectedMB(lang) * 1024L * 1024L
            onProgress(0, 0, expected)
            install(c, c.assets.open("$n.zip"), n)
            val made = existing(c, lang)
            if (made != null) { onProgress(100, bytes(made), bytes(made)); return made }
        }
        val part = partFile(c, lang)
        // an old half-file (older than 2 days, or absurdly big) is never trusted
        if (part.exists() && (System.currentTimeMillis() - part.lastModified() > 2L * 86400000L || part.length() > MAX_MODEL_BYTES)) part.delete()
        var tries = 0
        var lastErr: Exception? = null
        while (tries < 4) {
            try { download(url(lang), part, onProgress); lastErr = null; break }
            catch (e: java.io.IOException) {
                lastErr = e; tries++
                // a cut-off file is kept: the next try continues with an HTTP Range request
                if (tries < 4) try { Thread.sleep(2000L * tries) } catch (x: InterruptedException) { throw e }
            }
        }
        lastErr?.let { throw java.io.IOException(describe(it)) }
        if (!part.isFile || part.length() < MIN_ZIP_BYTES) {
            part.delete()
            throw java.io.IOException("the downloaded model file is incomplete. Try again.")
        }
        try { install(c, part.inputStream(), n) }
        catch (e: Exception) {
            part.delete()
            throw java.io.IOException("the downloaded file was damaged (" + (e.message ?: e.javaClass.simpleName) + "). Try again.")
        }
        part.delete()
        return existing(c, lang) ?: run {
            File(root, n).deleteRecursively()
            throw java.io.IOException("the model was unpacked but looks incomplete. Try again.")
        }
    }

    /** Plain words for the learner instead of a bare exception name. */
    private fun describe(e: Exception): String = when {
        e is java.net.UnknownHostException -> "no internet, or the model site cannot be reached"
        e is java.net.SocketTimeoutException -> "the connection was too slow"
        e is javax.net.ssl.SSLException -> "a secure connection could not be made (check the phone's date and time)"
        e.message.isNullOrBlank() -> e.javaClass.simpleName
        e.message!!.startsWith("incomplete download") -> e.message!! + ". The partial file is kept, so downloading again will continue."
        else -> e.message!!
    }

    /** Download that continues where it stopped, if the internet drops. */
    private fun download(url: String, part: File, onProgress: (Int, Long, Long) -> Unit) {
        var have = if (part.exists()) part.length() else 0L
        if (have > MAX_MODEL_BYTES) { part.delete(); have = 0L }
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 20000; con.readTimeout = 60000
        if (have > 0) con.setRequestProperty("Range", "bytes=$have-")
        val code = con.responseCode
        if (code == 416) { con.disconnect(); return }             // file was already complete
        if (code != 200 && code != 206) { con.disconnect(); throw java.io.IOException("server said $code") }
        if (code == 206 && con.getHeaderField("Content-Range") == null) have = 0L
        if (code == 200) have = 0L                                  // server ignored the range: start again
        val total = if (con.contentLengthLong > 0) have + con.contentLengthLong else -1L
        if (total > MAX_MODEL_BYTES) { con.disconnect(); part.delete(); throw java.io.IOException("model file is too large") }
        if (total > 0) onProgress((have * 100 / total).toInt(), have, total)
        try {
            java.io.FileOutputStream(part, have > 0).use { o -> con.inputStream.use { i ->
                val b = ByteArray(65536); var done = have; var last = -1
                while (true) {
                    val r = i.read(b); if (r < 0) break
                    done += r
                    if (done > MAX_MODEL_BYTES) throw java.io.IOException("model file is too large")
                    o.write(b, 0, r)
                    if (total > 0) { val p = (done * 100 / total).toInt(); if (p != last) { last = p; onProgress(p, done, total) } }
                }
                if (total > 0 && done < total) throw java.io.IOException("incomplete download ($done of $total bytes)")
            } }
        } finally { con.disconnect() }
        if (part.length() < 1_000_000L) { part.delete(); throw java.io.IOException("incomplete download (file too small)") }
    }
}
