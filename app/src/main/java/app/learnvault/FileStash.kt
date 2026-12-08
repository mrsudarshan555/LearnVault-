package app.learnvault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/**
 * Any file the learner attaches to the AI chat (photo, PDF, audio, video, Word, Excel, PowerPoint, text, code, CSV ...).
 * [load] reads it ONCE and keeps what the AI needs in memory (never uploaded anywhere except inside the question to Gemini):
 *  - photos are shrunk to a JPEG, PDFs / audio / video stay as they are (sent as "inline data"),
 *  - Word / Excel / PowerPoint / OpenDocument files and every text-like file become plain text.
 * The page only gets a small description (name, kind, thumbnail, text) and later sends the ids back.
 */
object FileStash {
    class Item(val id: String, val name: String, val mime: String, val kind: String, val bytes: ByteArray?, val text: String?)

    private const val MAX_FILE = 15 * 1024 * 1024
    private const val MAX_TOTAL = 14 * 1024 * 1024
    private const val MAX_TEXT = 60000
    private val map = LinkedHashMap<String, Item>()
    private var counter = 0

    @Synchronized fun get(id: String): Item? = map[id]
    @Synchronized fun drop(ids: Collection<String>) { ids.forEach { map.remove(it) } }
    @Synchronized private fun put(i: Item) { map[i.id] = i; while (map.size > 12) map.remove(map.keys.first()) }

    private val TEXT_EXT = setOf("txt", "md", "markdown", "csv", "tsv", "json", "xml", "html", "htm", "css", "js", "ts", "tsx", "jsx", "py", "java", "kt", "c", "cpp", "h", "cs", "go", "rs", "rb", "php", "sh", "bat", "sql", "yml", "yaml", "toml", "ini", "log", "rtf", "tex", "srt", "vtt", "gradle", "swift", "dart", "lua", "r")
    private val AUDIO_EXT = mapOf("mp3" to "audio/mpeg", "wav" to "audio/wav", "m4a" to "audio/mp4", "aac" to "audio/aac", "ogg" to "audio/ogg", "flac" to "audio/flac", "opus" to "audio/ogg", "amr" to "audio/amr")
    private val VIDEO_EXT = mapOf("mp4" to "video/mp4", "mov" to "video/quicktime", "webm" to "video/webm", "3gp" to "video/3gpp", "mkv" to "video/x-matroska", "avi" to "video/x-msvideo", "mpeg" to "video/mpeg")

    /** Reads one picked file. Returns the page's description of it: {id, n, mime, size, kind, w, text?, thumb?} or {err}. */
    fun load(ctx: Context, uri: Uri): JSONObject {
        val cr = ctx.contentResolver
        var name = "file"; var size = -1L
        try { cr.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) {
            val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); val si = c.getColumnIndex(OpenableColumns.SIZE)
            if (ni >= 0) name = c.getString(ni) ?: name
            if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
        } } } catch (_: Exception) { }
        name = name.replace(Regex("[\\u0000-\\u001f]"), " ").take(80)
        if (size > MAX_FILE) return JSONObject().put("err", "$name is bigger than 15 MB")
        val ext = name.substringAfterLast('.', "").lowercase()
        var mime = (try { cr.getType(uri) } catch (_: Exception) { null }) ?: ""
        if (mime.isBlank() || mime == "application/octet-stream") mime = AUDIO_EXT[ext] ?: VIDEO_EXT[ext] ?: when (ext) { "pdf" -> "application/pdf"; "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "webp" -> "image/webp"; "heic" -> "image/heic"; else -> "application/octet-stream" }
        val raw: ByteArray = try {
            cr.openInputStream(uri)?.use { ins ->
                val out = ByteArrayOutputStream(); val b = ByteArray(16384); var n: Int
                while (ins.read(b).also { n = it } > 0) { out.write(b, 0, n); if (out.size() > MAX_FILE) return JSONObject().put("err", "$name is bigger than 15 MB") }
                out.toByteArray()
            } ?: return JSONObject().put("err", "Could not open $name")
        } catch (e: Exception) { return JSONObject().put("err", "Could not read $name") }
        if (raw.isEmpty()) return JSONObject().put("err", "$name is empty")
        val id = synchronized(this) { "f" + System.currentTimeMillis().toString(36) + (counter++) }
        val meta = JSONObject().put("id", id).put("n", name).put("size", raw.size)
        return when {
            mime.startsWith("image/") && mime != "image/svg+xml" -> {
                val bmp = decode(raw) ?: return JSONObject().put("err", "$name is not a picture Android can open")
                val jpg = jpeg(scale(bmp, 1600), 85)
                val th = jpeg(scale(bmp, 160), 70)
                put(Item(id, name, "image/jpeg", "image", jpg, null))
                meta.put("kind", "image").put("mime", "image/jpeg").put("thumb", "data:image/jpeg;base64," + Base64.encodeToString(th, Base64.NO_WRAP))
            }
            mime == "application/pdf" || ext == "pdf" -> { put(Item(id, name, "application/pdf", "pdf", raw, null)); meta.put("kind", "pdf").put("mime", "application/pdf") }
            mime.startsWith("audio/") || AUDIO_EXT.containsKey(ext) -> { put(Item(id, name, if (mime.startsWith("audio/")) mime else AUDIO_EXT[ext]!!, "audio", raw, null)); meta.put("kind", "audio") }
            mime.startsWith("video/") || VIDEO_EXT.containsKey(ext) -> { put(Item(id, name, if (mime.startsWith("video/")) mime else VIDEO_EXT[ext]!!, "video", raw, null)); meta.put("kind", "video") }
            ext in setOf("docx", "xlsx", "pptx", "odt", "ods", "odp") -> {
                val t = try { office(raw, ext) } catch (e: Exception) { "" }
                if (t.isBlank()) return JSONObject().put("err", "No readable text was found in $name")
                text(id, name, t, meta)
            }
            mime.startsWith("text/") || ext in TEXT_EXT || mime == "application/json" || mime == "application/xml" -> text(id, name, String(raw, Charsets.UTF_8), meta)
            else -> {
                val head = raw.copyOf(minOf(raw.size, 2000))
                if (head.none { it.toInt() == 0 }) text(id, name, String(raw, Charsets.UTF_8), meta)
                else JSONObject().put("err", "$name: this kind of file cannot be read yet (photos, PDF, audio, video, Word, Excel, PowerPoint, text and code work)")
            }
        }
    }

    private fun text(id: String, name: String, t0: String, meta: JSONObject): JSONObject {
        val t = t0.replace("\r", "").take(MAX_TEXT)
        put(Item(id, name, "text/plain", "text", null, t))
        return meta.put("kind", "text").put("mime", "text/plain").put("text", t).put("w", t.split(Regex("\\s+")).size)
    }

    private fun decode(raw: ByteArray): Bitmap? {
        val o = BitmapFactory.Options(); o.inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(raw, 0, raw.size, o)
        if (o.outWidth <= 0) return null
        var s = 1; while (o.outWidth / s > 3200 || o.outHeight / s > 3200) s *= 2
        val o2 = BitmapFactory.Options(); o2.inSampleSize = s
        return BitmapFactory.decodeByteArray(raw, 0, raw.size, o2)
    }
    private fun scale(b: Bitmap, max: Int): Bitmap {
        val m = maxOf(b.width, b.height)
        if (m <= max) return b
        val f = max.toFloat() / m
        return Bitmap.createScaledBitmap(b, (b.width * f).toInt().coerceAtLeast(1), (b.height * f).toInt().coerceAtLeast(1), true)
    }
    private fun jpeg(b: Bitmap, q: Int): ByteArray { val o = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, q, o); return o.toByteArray() }

    // ---------- Word / Excel / PowerPoint / OpenDocument: the text inside the zip ----------
    private fun strip(x: String): String = x.replace(Regex("<[^>]+>"), "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'")

    private fun office(raw: ByteArray, ext: String): String {
        val files = HashMap<String, String>()
        ZipInputStream(raw.inputStream()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val n = e.name
                val want = n == "word/document.xml" || n == "xl/sharedStrings.xml" || n == "content.xml" || Regex("xl/worksheets/sheet\\d+\\.xml").matches(n) || Regex("ppt/slides/slide\\d+\\.xml").matches(n)
                if (want) { val o = ByteArrayOutputStream(); val b = ByteArray(8192); var k: Int; while (z.read(b).also { k = it } > 0 && o.size() < 8_000_000) o.write(b, 0, k); files[n] = o.toString("UTF-8") }
            }
        }
        val sb = StringBuilder()
        when (ext) {
            "docx" -> sb.append(strip((files["word/document.xml"] ?: "").replace("</w:p>", "\n").replace("<w:tab/>", "\t").replace("<w:br/>", "\n")))
            "pptx" -> files.keys.filter { it.startsWith("ppt/slides/") }.sortedBy { Regex("\\d+").find(it)?.value?.toInt() ?: 0 }.forEachIndexed { i, k ->
                sb.append("--- Slide ${i + 1} ---\n").append(strip((files[k] ?: "").replace("</a:p>", "\n"))).append('\n') }
            "xlsx" -> {
                val shared = Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(files["xl/sharedStrings.xml"] ?: "").map { strip(it.groupValues[1]) }.toList()
                files.keys.filter { it.startsWith("xl/worksheets/") }.sorted().forEachIndexed { i, k ->
                    sb.append("--- Sheet ${i + 1} ---\n")
                    for (row in Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL).findAll(files[k] ?: "")) {
                        val cells = Regex("<c([^>]*?)(?:/>|>(.*?)</c>)", RegexOption.DOT_MATCHES_ALL).findAll(row.groupValues[1]).map { c ->
                            val v = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(c.groupValues[2])?.groupValues?.get(1) ?: ""
                            if (c.groupValues[1].contains("t=\"s\"")) shared.getOrElse(v.toIntOrNull() ?: -1) { "" } else strip(v)
                        }.toList()
                        sb.append(cells.joinToString(" | ")).append('\n')
                        if (sb.length > MAX_TEXT) break
                    }
                }
            }
            else -> sb.append(strip((files["content.xml"] ?: "").replace("</text:p>", "\n").replace("</table:table-row>", "\n").replace("</table:table-cell>", " | ")))
        }
        return sb.toString().replace(Regex("\\n{3,}"), "\n\n").trim()
    }

    // ---------- for the AI request ----------
    /** (mime, base64) of the files that go in "as they are", checking the size limit. Returns null + error text when too big. */
    fun parts(ids: List<String>): Pair<List<Pair<String, String>>?, String> {
        val out = ArrayList<Pair<String, String>>(); var total = 0L
        for (id in ids) {
            val i = get(id) ?: continue
            val b = i.bytes ?: continue
            total += b.size
            if (total > MAX_TOTAL) return null to "The files are too big together (limit about 14 MB). Send fewer or smaller files."
            out.add(i.mime to Base64.encodeToString(b, Base64.NO_WRAP))
        }
        return out to ""
    }

    /** For the live voice: pictures go as pictures, a PDF as its first pages, text as text. Returns how many were handed over. */
    fun toLive(ctx: Context, live: LiveSession?, ids: List<String>): Int {
        if (live == null) return 0
        var n = 0
        for (id in ids) {
            val i = get(id) ?: continue
            when (i.kind) {
                "image" -> { i.bytes?.let { live.sendImage(it); n++ } }
                "text" -> { live.sendText("The learner attached a file named \"${i.name}\". Its text:\n" + (i.text ?: "").take(12000)); n++ }
                "pdf" -> {
                    val pages = pdfPages(ctx, i.bytes ?: continue)
                    live.sendText("The learner attached a PDF named \"${i.name}\". You now see its first ${pages.size} page(s) as pictures.")
                    pages.forEach { live.sendImage(it) }; n++
                }
            }
        }
        return n
    }

    private fun pdfPages(ctx: Context, pdf: ByteArray): List<ByteArray> {
        val out = ArrayList<ByteArray>()
        val f = File(ctx.cacheDir, "live_pdf.pdf")
        try {
            f.writeBytes(pdf)
            val pfd = android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY)
            val r = android.graphics.pdf.PdfRenderer(pfd)
            for (p in 0 until minOf(3, r.pageCount)) {
                val pg = r.openPage(p); val w = 900; val h = (w.toFloat() * pg.height / pg.width).toInt().coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); bmp.eraseColor(android.graphics.Color.WHITE)
                pg.render(bmp, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); pg.close()
                out.add(jpeg(bmp, 80))
            }
            r.close(); pfd.close()
        } catch (_: Throwable) { } finally { try { f.delete() } catch (_: Exception) { } }
        return out
    }
}
