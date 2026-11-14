package app.learnvault

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.provider.MediaStore
import android.text.StaticLayout
import android.text.TextPaint
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Turns one document model (built by the page) into PDF, Markdown, Artifact (HTML) or plain text.
 * Model: {title, sub, lang, foot, pageWord, ofWord, blocks:[{t: h2|h3|p|li|meta, s: text}]}
 */
object Exporter {
    class Out(val share: Intent, val msg: String)

    fun export(ctx: Context, fmt: String, doc: JSONObject): Out {
        val ext: String
        val mime: String
        when (fmt) {
            "md" -> { ext = "md"; mime = "text/markdown" }
            "html" -> { ext = "html"; mime = "text/html" }
            "txt" -> { ext = "txt"; mime = "text/plain" }
            else -> { ext = "pdf"; mime = "application/pdf" }
        }
        val dir = File(ctx.cacheDir, "exports")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, safeName(doc.optString("title", "LearnVault")) + "." + ext)
        when (ext) {
            "pdf" -> writePdf(doc, file)
            "md" -> file.writeText(markdown(doc), Charsets.UTF_8)
            "html" -> file.writeText(html(doc), Charsets.UTF_8)
            else -> file.writeText(plain(doc), Charsets.UTF_8)
        }
        var saved = false
        if (Build.VERSION.SDK_INT >= 29) saved = try { saveToDownloads(ctx, file, mime) } catch (e: Exception) { false }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Out(send, if (saved) "Saved in Downloads/LearnVault ✓" else "Ready ✓ Choose where to save or share it")
    }

    private fun safeName(s: String): String {
        val n = s.replace(Regex("[^\\p{L}\\p{N}._ -]"), "").trim().replace(Regex("\\s+"), "_").take(60)
        return if (n.isEmpty()) "LearnVault" else n
    }

    @RequiresApi(29)
    private fun saveToDownloads(ctx: Context, file: File, mime: String): Boolean {
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/LearnVault")
        }
        val u = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
        val o = ctx.contentResolver.openOutputStream(u) ?: return false
        o.use { out -> file.inputStream().use { it.copyTo(out) } }
        return true
    }

    private fun blocks(doc: JSONObject): JSONArray = doc.optJSONArray("blocks") ?: JSONArray()

    // ---------- Markdown ----------
    private fun markdown(doc: JSONObject): String {
        val sb = StringBuilder("# ").append(doc.optString("title")).append("\n\n")
        val sub = doc.optString("sub")
        if (sub.isNotBlank()) sb.append("_").append(sub).append("_\n\n")
        val b = blocks(doc)
        var prevLi = false
        for (i in 0 until b.length()) {
            val x = b.getJSONObject(i)
            val t = x.optString("t")
            val s = x.optString("s")
            if (prevLi && t != "li") sb.append("\n")
            when (t) {
                "h2" -> sb.append("\n## ").append(s).append("\n\n")
                "h3" -> sb.append("\n### ").append(s).append("\n\n")
                "li" -> sb.append("- ").append(s).append("\n")
                "meta" -> sb.append("_").append(s).append("_\n\n")
                else -> sb.append(s).append("\n\n")
            }
            prevLi = t == "li"
        }
        return sb.toString().trim() + "\n"
    }

    // ---------- Plain text ----------
    private fun plain(doc: JSONObject): String {
        val title = doc.optString("title")
        val sb = StringBuilder(title).append("\n").append("=".repeat(title.length.coerceIn(3, 60))).append("\n")
        val sub = doc.optString("sub")
        if (sub.isNotBlank()) sb.append(sub).append("\n")
        sb.append("\n")
        val b = blocks(doc)
        for (i in 0 until b.length()) {
            val x = b.getJSONObject(i)
            val s = x.optString("s")
            when (x.optString("t")) {
                "h2" -> sb.append("\n").append(s.uppercase()).append("\n").append("-".repeat(s.length.coerceIn(3, 40))).append("\n")
                "h3" -> sb.append("\n").append(s).append("\n")
                "li" -> sb.append("  * ").append(s).append("\n")
                "meta" -> sb.append(s).append("\n")
                else -> sb.append(s).append("\n\n")
            }
        }
        return sb.toString().trim() + "\n"
    }

    // ---------- Artifact (a styled web page) ----------
    private fun e(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun html(doc: JSONObject): String {
        val sb = StringBuilder()
        sb.append("<!doctype html><html lang=\"").append(e(doc.optString("lang", "en"))).append("\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>").append(e(doc.optString("title"))).append("</title><style>")
        sb.append("body{margin:0;background:#FBF5EC;color:#1c1b1a;font:17px/1.65 Georgia,'Noto Serif Devanagari','Noto Serif',serif}")
        sb.append("main{max-width:720px;margin:0 auto;padding:28px 20px 60px}")
        sb.append("h1{font-size:32px;line-height:1.15;margin:0 0 6px}h2{font-size:22px;color:#C25A14;margin:36px 0 8px;padding-bottom:6px;border-bottom:1px solid #eadfd6}")
        sb.append("h3{font-size:19px;margin:26px 0 2px}p{margin:8px 0}ul{margin:6px 0 10px;padding-left:22px}li{margin:3px 0}")
        sb.append(".meta{color:#6b6760;font-size:14px;margin:2px 0 6px}.bar{height:6px;background:#E8772E;border-radius:6px;margin-bottom:22px}")
        sb.append("footer{margin-top:48px;color:#8a857d;font-size:13px;text-align:center}")
        sb.append("</style></head><body><main><div class=\"bar\"></div><h1>").append(e(doc.optString("title"))).append("</h1>")
        val sub = doc.optString("sub")
        if (sub.isNotBlank()) sb.append("<div class=\"meta\">").append(e(sub)).append("</div>")
        val b = blocks(doc)
        var inList = false
        for (i in 0 until b.length()) {
            val x = b.getJSONObject(i)
            val t = x.optString("t")
            val s = x.optString("s")
            if (inList && t != "li") { sb.append("</ul>"); inList = false }
            when (t) {
                "h2" -> sb.append("<h2>").append(e(s)).append("</h2>")
                "h3" -> sb.append("<h3>").append(e(s)).append("</h3>")
                "li" -> { if (!inList) { sb.append("<ul>"); inList = true }; sb.append("<li>").append(e(s)).append("</li>") }
                "meta" -> sb.append("<div class=\"meta\">").append(e(s)).append("</div>")
                else -> s.split("\n").filter { it.isNotBlank() }.forEach { sb.append("<p>").append(e(it)).append("</p>") }
            }
        }
        if (inList) sb.append("</ul>")
        sb.append("<footer>").append(e(doc.optString("foot", "LearnVault"))).append("</footer></main></body></html>")
        return sb.toString()
    }

    // ---------- PDF ----------
    private class Item(val layout: StaticLayout?, val x: Float, val y: Float, val kind: Int) // kind 0 = text, 1 = rule, 2 = bullet dot

    private fun splitText(s: String): List<String> {
        val out = ArrayList<String>()
        for (line in s.split("\n")) {
            if (line.isBlank()) continue
            if (line.length <= 700) { out.add(line); continue }
            var cur = StringBuilder()
            for (sent in line.split(Regex("(?<=[.!?।])\\s+"))) {
                if (cur.length + sent.length > 600 && cur.isNotEmpty()) { out.add(cur.toString().trim()); cur = StringBuilder() }
                cur.append(sent).append(' ')
            }
            if (cur.isNotBlank()) out.add(cur.toString().trim())
        }
        return out
    }

    private fun writePdf(doc: JSONObject, out: File) {
        val pw = 595; val ph = 842
        val m = 48f
        val cw = pw - 2 * m
        val accent = 0xFFE8772E.toInt(); val accentDark = 0xFFC25A14.toInt()
        val ink = 0xFF1C1B1A.toInt(); val soft = 0xFF6B6760.toInt()

        fun paint(size: Float, bold: Boolean, col: Int): TextPaint {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
            p.textSize = size
            p.color = col
            p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            return p
        }
        val titleP = paint(24f, true, ink)
        val h2P = paint(15f, true, accentDark)
        val h3P = paint(12.5f, true, ink)
        val bodyP = paint(11f, false, ink)
        val metaP = paint(9.5f, false, soft)

        val pages = ArrayList<ArrayList<Item>>()
        var cur = ArrayList<Item>()
        pages.add(cur)
        var y = 30f
        val bottom = ph - m - 26f

        fun newPage() { cur = ArrayList(); pages.add(cur); y = m }
        fun put(text: String, p: TextPaint, x: Float, w: Float, before: Float, after: Float, dot: Boolean) {
            if (text.isBlank()) return
            val l = StaticLayout.Builder.obtain(text, 0, text.length, p, w.toInt())
                .setLineSpacing(0f, 1.3f).setIncludePad(false).build()
            var top = y + before
            if (top + l.height > bottom) { newPage(); top = y }
            cur.add(Item(l, x, top, 0))
            if (dot) cur.add(Item(null, x - 10f, top + p.textSize * 0.55f, 2))
            y = top + l.height + after
        }
        fun rule(gap: Float) { cur.add(Item(null, m, y + gap, 1)); y += gap + 8f }

        put(doc.optString("title"), titleP, m, cw, 18f, 4f, false)
        put(doc.optString("sub"), metaP, m, cw, 0f, 2f, false)
        rule(4f)

        val b = blocks(doc)
        for (i in 0 until b.length()) {
            val x = b.getJSONObject(i)
            val s = x.optString("s")
            when (x.optString("t")) {
                "h2" -> { put(s, h2P, m, cw, 20f, 3f, false); rule(0f) }
                "h3" -> put(s, h3P, m, cw, 14f, 2f, false)
                "li" -> for (part in splitText(s)) put(part, bodyP, m + 16f, cw - 16f, 0f, 4f, true)
                "meta" -> put(s, metaP, m, cw, 0f, 4f, false)
                else -> for (part in splitText(s)) put(part, bodyP, m, cw, 0f, 7f, false)
            }
        }

        val bar = Paint(); bar.color = accent
        val line = Paint(); line.color = 0x33000000; line.strokeWidth = 0.8f
        val dotP = Paint(Paint.ANTI_ALIAS_FLAG); dotP.color = accent
        val footP = paint(8.5f, false, soft)
        val total = pages.size
        val pdf = PdfDocument()
        for (n in 0 until total) {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, n + 1).create())
            val c = page.canvas
            if (n == 0) c.drawRect(0f, 0f, pw.toFloat(), 8f, bar)
            for (p in pages[n]) {
                when (p.kind) {
                    0 -> { c.save(); c.translate(p.x, p.y); p.layout?.draw(c); c.restore() }
                    1 -> c.drawLine(p.x, p.y, pw - m, p.y, line)
                    else -> c.drawCircle(p.x, p.y, 2f, dotP)
                }
            }
            c.drawLine(m, ph - m, pw - m, ph - m, line)
            val ft = doc.optString("foot", "LearnVault") + "   ·   " + doc.optString("pageWord", "Page") + " " + (n + 1) + " " + doc.optString("ofWord", "of") + " " + total
            c.drawText(ft, m, ph - m + 14f, footP)
            pdf.finishPage(page)
        }
        FileOutputStream(out).use { pdf.writeTo(it) }
        pdf.close()
    }
}
