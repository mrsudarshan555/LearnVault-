package com.learnvault.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

data class TranscriptResult(val text: String)

interface Transcriber { suspend fun transcribe(pcm: ShortArray, sampleRate: Int): TranscriptResult }

/** For UI testing only (Settings > Developer). */
class FakeTranscriber : Transcriber {
    override suspend fun transcribe(pcm: ShortArray, sampleRate: Int) =
        TranscriptResult("Sample transcript: P/E ratio means price divided by earnings per share, compare inside one sector.")
}

/** On-device speech to text with Vosk (Hindi / Indian English small models). Zeroes the audio after use. */
class VoskTranscriber(modelDir: File) : Transcriber {
    private val model = Model(modelDir.absolutePath)
    override suspend fun transcribe(pcm: ShortArray, sampleRate: Int) = withContext(Dispatchers.Default) {
        val rec = Recognizer(model, sampleRate.toFloat())
        var off = 0
        while (off < pcm.size) {
            val chunk = pcm.copyOfRange(off, minOf(off + 4000, pcm.size))
            rec.acceptWaveForm(chunk, chunk.size); off += 4000
            java.util.Arrays.fill(chunk, 0)
        }
        val text = JSONObject(rec.finalResult).optString("text")
        rec.close(); java.util.Arrays.fill(pcm, 0)
        TranscriptResult(text)
    }
}

/** Downloads the speech model once (the only large file on disk). */
object Models {
    const val HI = "https://alphacephei.com/vosk/models/vosk-model-small-hi-0.22.zip"
    const val EN = "https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip"
    fun url(lang: String) = if (lang == "en") EN else HI
    private fun name(url: String) = url.substringAfterLast('/').removeSuffix(".zip")
    fun existing(c: Context, lang: String): File? = File(c.filesDir, "models/" + name(url(lang))).takeIf { File(it, "am").exists() }

    suspend fun ensure(c: Context, lang: String, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        existing(c, lang)?.let { return@withContext it }
        val root = File(c.filesDir, "models").apply { mkdirs() }
        val tmp = File(c.filesDir, "model.zip")
        val con = URL(url(lang)).openConnection() as HttpURLConnection
        val total = con.contentLength
        con.inputStream.use { i -> tmp.outputStream().use { o ->
            val b = ByteArray(65536); var done = 0L
            while (true) { val r = i.read(b); if (r < 0) break; o.write(b, 0, r); done += r; if (total > 0) onProgress((done * 100 / total).toInt()) }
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
        existing(c, lang) ?: error("Model folder not found after unzip")
    }
}
