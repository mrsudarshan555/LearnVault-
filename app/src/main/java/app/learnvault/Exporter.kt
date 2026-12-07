package app.learnvault

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/**
 * Turns one document model (built by the page) into PDF, Markdown, Artifact (HTML) or plain text.
 * Model: {title, sub, lang, foot, pageWord, ofWord, blocks:[{t: h2|h3|p|li|meta, s: text} or {t:"bars", legend:[3 names], rows:[{l:label, v:[good,medium,useless]}]}]}
 */
object Exporter {
    class Out(val share: Intent, val msg: String, val file: File, val mime: String)

    fun export(ctx: Context, fmt: String, doc: JSONObject, auto: Boolean = false): Out {
        val ext: String
        val mime: String
        when (fmt) {
            "md" -> { ext = "md"; mime = "text/markdown" }
            "html" -> { ext = "html"; mime = "text/html" }
            "txt" -> { ext = "txt"; mime = "text/plain" }
            else -> { ext = "pdf"; mime = "application/pdf" }
        }
        val dir = File(ctx.cacheDir, if (auto) "exports-auto" else "exports")   // the automatic daily save must not delete the file you are viewing
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, (if (doc.optString("raw").isNotBlank() && doc.optInt("skill") == 1) "SKILL" else safeName(doc.optString("title", "LearnVault"))) + "." + ext)
        when (ext) {
            "pdf" -> if (!chromePdf(ctx, doc, file)) writePdf(ctx, doc, file)
            "md" -> file.writeText(if (doc.optString("raw").isNotBlank()) doc.optString("raw") else markdown(doc), Charsets.UTF_8)
            "html" -> file.writeText(html(doc), Charsets.UTF_8)
            else -> file.writeText(if (doc.optString("raw").isNotBlank()) doc.optString("raw") else plain(doc), Charsets.UTF_8)
        }
        var saved = false
        saved = try { if (Build.VERSION.SDK_INT >= 29) saveToDownloads(ctx, file, mime) else saveLegacy(ctx, file) } catch (e: Exception) { false }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Out(send, if (saved) "Saved in Downloads/LearnVault ✓" else "Ready ✓ Opened here. Tap Share to send it", file, mime)
    }

    /** Removes the files made earlier for a note that turned out to be junk (cache copy and Downloads/LearnVault copy). Never throws. */
    fun removeFor(ctx: Context, titles: List<String>) {
        for (t in titles) {
            if (t.isBlank()) continue
            val base = safeName(t)
            try { File(ctx.cacheDir, "exports").listFiles()?.forEach { if (it.nameWithoutExtension == base) it.delete() } } catch (e: Exception) { }
            if (Build.VERSION.SDK_INT >= 29) { try { removeFromDownloads(ctx, base) } catch (e: Exception) { } }
        }
    }

    @RequiresApi(29)
    private fun removeFromDownloads(ctx: Context, base: String) {
        val u = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        ctx.contentResolver.query(u, arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME), MediaStore.Downloads.RELATIVE_PATH + " LIKE ?", arrayOf("Download/LearnVault%"), null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (name.substringBeforeLast('.') == base) {
                    try { ctx.contentResolver.delete(android.content.ContentUris.withAppendedId(u, c.getLong(0)), null, null) } catch (e: Exception) { }
                }
            }
        }
    }

    private fun safeName(s: String): String {
        // \p{M}: Hindi vowel signs (matras) are marks; without them the file name lost letters
        val n = s.replace(Regex("[^\\p{L}\\p{M}\\p{N}._ -]"), "").trim().replace(Regex("\\s+"), "_").take(60)
        return if (n.isEmpty()) "LearnVault" else n
    }

    /** Android 9 and older: a normal file in Downloads/LearnVault (needs the storage permission), then tell the system so other apps see it. */
    private fun saveLegacy(ctx: Context, file: File): Boolean {
        if (ContextCompat.checkSelfPermission(ctx, "android.permission.WRITE_EXTERNAL_STORAGE") != PackageManager.PERMISSION_GRANTED) return false
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "LearnVault")
        dir.mkdirs()
        val out = File(dir, file.name)
        file.copyTo(out, overwrite = true)
        MediaScannerConnection.scanFile(ctx, arrayOf(out.absolutePath), null, null)
        return true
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
                "bars" -> sb.append(barsMd(x)).append("\n")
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
                "bars" -> sb.append(barsPlain(x)).append("\n")
                else -> sb.append(s).append("\n\n")
            }
        }
        return sb.toString().trim() + "\n"
    }

    // ---------- day-by-day chart as text ----------
    private fun legend(x: JSONObject): List<String> {
        val l = x.optJSONArray("legend")
        return (0 until 3).map { l?.optString(it) ?: listOf("Good", "Medium", "Useless")[it] }
    }

    private fun barsMd(x: JSONObject): String {
        val lg = legend(x)
        val sb = StringBuilder("| | ${lg[0]} | ${lg[1]} | ${lg[2]} |\n|---|---|---|---|\n")
        val r = x.optJSONArray("rows") ?: JSONArray()
        for (i in 0 until r.length()) {
            val o = r.getJSONObject(i); val v = o.optJSONArray("v") ?: continue
            sb.append("| ").append(o.optString("l")).append(" | ").append(v.optInt(0)).append(" | ").append(v.optInt(1)).append(" | ").append(v.optInt(2)).append(" |\n")
        }
        return sb.toString()
    }

    private fun barsPlain(x: JSONObject): String {
        val lg = legend(x)
        val sb = StringBuilder()
        val r = x.optJSONArray("rows") ?: JSONArray()
        for (i in 0 until r.length()) {
            val o = r.getJSONObject(i); val v = o.optJSONArray("v") ?: continue
            sb.append("  ").append(o.optString("l")).append("  ").append(lg[0]).append(" ").append(v.optInt(0)).append(", ")
                .append(lg[1]).append(" ").append(v.optInt(1)).append(", ").append(lg[2]).append(" ").append(v.optInt(2)).append("\n")
        }
        return sb.toString()
    }

    // ---------- Artifact (a styled web page) ----------
    private fun e(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun html(doc: JSONObject): String {
        val sb = StringBuilder()
        sb.append("<!doctype html><html lang=\"").append(e(doc.optString("lang", "en"))).append("\"").append(if (doc.optString("lang") in setOf("ar", "ur", "fa", "he")) " dir=\"rtl\"" else "").append("><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>").append(e(doc.optString("title"))).append("</title>").append(if (doc.optString("font", "notes") == "notes") "<link href=\"https://fonts.googleapis.com/css2?family=Inter:wght@600&display=swap\" rel=\"stylesheet\">" else "").append("<style>")
        val hf = when (doc.optString("font", "notes")) { "serif" -> "Georgia,'Times New Roman','Noto Serif',serif"; "mono" -> "ui-monospace,Menlo,Consolas,monospace"; else -> "Inter,system-ui,-apple-system,'Segoe UI',Roboto,'Noto Sans Devanagari','Noto Sans',Arial,sans-serif" }
        sb.append("body{margin:0;background:#FBF5EC;color:#1c1b1a;font:16px/1.65 system-ui,-apple-system,'Segoe UI',Roboto,'Noto Sans Devanagari','Noto Sans',Arial,sans-serif}")
        sb.append("h1,h2,h3{font-family:").append(hf).append(";font-weight:600;letter-spacing:0}")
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
                "bars" -> sb.append(barsHtml(x))
                else -> s.split("\n").filter { it.isNotBlank() }.forEach { sb.append("<p>").append(e(it)).append("</p>") }
            }
        }
        if (inList) sb.append("</ul>")
        sb.append("<footer>").append(e(doc.optString("foot", "LearnVault"))).append("</footer></main></body></html>")
        return sb.toString()
    }

    private fun barsHtml(x: JSONObject): String {
        val lg = legend(x)
        val r = x.optJSONArray("rows") ?: JSONArray()
        var max = 1
        for (i in 0 until r.length()) { val v = r.getJSONObject(i).optJSONArray("v") ?: continue; max = maxOf(max, v.optInt(0) + v.optInt(1) + v.optInt(2)) }
        val col = listOf("#2E9E5B", "#F4B400", "#E5484D")
        val sb = StringBuilder("<div style=\"margin:10px 0\"><div class=\"meta\">")
        for (k in 0 until 3) sb.append("<span style=\"display:inline-block;width:10px;height:10px;border-radius:50%;background:").append(col[k]).append(";margin:0 5px 0 ").append(if (k == 0) 0 else 12).append("px\"></span>").append(e(lg[k]))
        sb.append("</div>")
        for (i in 0 until r.length()) {
            val o = r.getJSONObject(i); val v = o.optJSONArray("v") ?: continue
            sb.append("<div style=\"display:flex;align-items:center;gap:8px;margin:3px 0;font-size:13px\"><span style=\"width:74px;color:#6b6760\">").append(e(o.optString("l"))).append("</span><span style=\"display:flex;flex:1\">")
            for (k in 0 until 3) { val n = v.optInt(k); if (n > 0) sb.append("<i style=\"display:block;height:12px;width:").append(n * 100 / max).append("%;background:").append(col[k]).append("\"></i>") }
            sb.append("</span><span style=\"width:24px;text-align:right\">").append(v.optInt(0) + v.optInt(1) + v.optInt(2)).append("</span></div>")
        }
        return sb.append("</div>").toString()
    }


    // ---------- PDF made by the phone's Chrome engine (same look as Chrome's "Save as PDF" of a Wikipedia page) ----------
    private const val PRINT_CSS = "html{-webkit-print-color-adjust:exact;print-color-adjust:exact}" +
        "body{margin:0;color:#202122;font:12pt/19.5pt Roboto,'Noto Sans Devanagari','Noto Sans Bengali','Noto Sans Tamil','Noto Sans Telugu','Noto Sans Gujarati','Noto Sans Kannada','Noto Sans Malayalam','Noto Sans Gurmukhi','Noto Sans Arabic','Noto Sans CJK SC','Noto Sans',sans-serif;orphans:2;widows:2}" +
        "h1,h2{font-family:'Noto Serif','Noto Serif Devanagari','Noto Serif Bengali','Noto Serif Tamil','Noto Serif Telugu','Noto Serif Gujarati','Noto Serif Kannada','Noto Serif Malayalam',Georgia,serif;font-weight:400;color:#202122}" +
        "h1{font-size:20.4pt;line-height:28pt;margin:0 0 3pt}" +
        "h2{font-size:18pt;line-height:25pt;margin:22pt 0 9pt;padding-bottom:1pt;border-bottom:1px solid #a2a9b1;break-after:avoid;page-break-after:avoid}" +
        "h3{font-size:14.4pt;line-height:20pt;font-weight:700;margin:18pt 0 4pt;break-after:avoid;page-break-after:avoid}" +
        "p{margin:0 0 12.5pt}ul{margin:0 0 13pt;padding-left:16pt}li{margin:0 0 4pt}" +
        ".meta{color:#54595d;font-size:10pt;line-height:15pt;margin:0 0 4pt}.rule{border-top:1px solid #a2a9b1;margin:6pt 0 12pt}" +
        ".box{background:#fdf1e7;border-radius:6pt;padding:8pt 10pt;margin:6pt 0 10pt;break-inside:avoid;page-break-inside:avoid}.box p{margin:0}" +
        ".term b{font-weight:700}"

    /** The page the phone's Chrome prints. Same sizes as the Wikipedia example: 12 pt text on a 19.5 pt line, serif 20.4 pt title, 18 pt serif headings with a thin line. */
    private fun printHtml(doc: JSONObject): String {
        val sb = StringBuilder()
        val lang = doc.optString("lang", "en")
        sb.append("<!doctype html><html lang=\"").append(e(lang)).append("\"").append(if (lang in setOf("ar", "ur", "fa", "he")) " dir=\"rtl\"" else "")
            .append("><head><meta charset=\"utf-8\"><title>").append(e(doc.optString("title"))).append("</title><style>").append(PRINT_CSS).append("</style></head><body>")
        sb.append("<h1>").append(e(doc.optString("title"))).append("</h1>")
        val sub = doc.optString("sub")
        if (sub.isNotBlank()) sb.append("<div class=\"meta\">").append(e(sub)).append("</div>")
        sb.append("<div class=\"rule\"></div>")
        val b = blocks(doc)
        var inList = false
        for (i in 0 until b.length()) {
            val x = b.getJSONObject(i)
            val t = x.optString("t")
            val s = x.optString("s")
            if (inList && t != "li") { sb.append("</ul>"); inList = false }
            when (t) {
                "box" -> if (doc.optBoolean("note", true) && s.isNotBlank()) sb.append("<div class=\"box\">").append(s.split("\n").filter { it.isNotBlank() }.joinToString("") { "<p>" + e(it) + "</p>" }).append("</div>")
                "h2" -> sb.append("<h2>").append(e(s)).append("</h2>")
                "h3" -> sb.append("<h3>").append(e(s)).append("</h3>")
                "li" -> {
                    if (x.optInt("term") == 1 && x.optString("w").isNotBlank()) {
                        if (inList) { sb.append("</ul>"); inList = false }
                        val w = minOf(x.optString("w").length, s.length)
                        sb.append("<p class=\"term\"><b>").append(e(s.substring(0, w))).append("</b>").append(e(s.substring(w))).append("</p>")
                    } else { if (!inList) { sb.append("<ul>"); inList = true }; sb.append("<li>").append(e(s)).append("</li>") }
                }
                "meta" -> sb.append("<div class=\"meta\">").append(e(s)).append("</div>")
                "bars" -> sb.append(barsHtml(x))
                else -> for (part in splitText(s)) sb.append("<p>").append(e(part)).append("</p>")
            }
        }
        if (inList) sb.append("</ul>")
        return sb.append("</body></html>").toString()
    }

    /** Tries the Chrome-engine PDF. Returns false (and the old writer is used) if the phone's WebView cannot print. */
    private fun chromePdf(ctx: Context, doc: JSONObject, file: File): Boolean = try {
        !doc.optBoolean("bg", false) && android.print.LvPdfPrint.render(ctx, printHtml(doc), file)
    } catch (t: Throwable) { false }

    // ---------- PDF ----------
    private class Item(val layout: StaticLayout?, val x: Float, val y: Float, val kind: Int, val vals: FloatArray? = null, val text: String? = null) // kind 0 = text, 1 = rule, 2 = bullet dot, 3 = chart row, 4 = chart legend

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

    /**
     * The example in "How a PDF will look" is a white paper (title 17, headings 12.5, text 11.5, details 10.5, footer 9.5, all in px, paper 319 px wide)
     * lying on the soft peach / blue / green page background. The PDF copies it exactly: every size, margin and gap of the example is multiplied by PDF_SCALE,
     * so on an A4 page the paper has the same proportions and, opened on a phone, looks the same as the example.
     * (Want smaller print? Lower PDF_SCALE. 1.66 = same as the example on a phone, 1.0 = small print.)
     */
    // Measured from the example PDF (Wikipedia page printed from Chrome): body 12 pt, line pitch 19.5 pt, title 20.4 pt serif,
    // section heading 18 pt serif with a thin grey line, sub-heading 14.4 pt bold, ink #202122, left margin 40.5 pt.
    private const val TITLE_PT = 20.4f   // measured from the Wikipedia PDF: serif title 20.4 pt (a bigger title wasted the top of the page)
    private const val H2_PT = 18f
    private const val H3_PT = 14.4f
    private const val TEXT_PT = 12f
    private const val SMALL_PT = 10f
    private const val FOOT_PT = 9f
    private const val BODY_PITCH = 19.5f
    private const val PDF_SCALE = 1.0f   // spacing only; text sizes below are fixed print sizes in pt

    private fun drawBackdrop(c: Canvas, w: Float, h: Float) {
        c.drawColor(0xFFF7F6F4.toInt())
        fun blob(cx: Float, cy: Float, r: Float, col: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = RadialGradient(cx, cy, r, col, col and 0x00FFFFFF, Shader.TileMode.CLAMP)
            c.drawCircle(cx, cy, r, p)
        }
        blob(0f, h * 0.48f, w * 0.95f, 0xBFFFC4A0.toInt())   // peach
        blob(w, h * 0.06f, w * 0.85f, 0xBFCEE2FA.toInt())    // blue
        blob(w, h * 0.66f, w * 0.80f, 0xB3C4E2D0.toInt())    // green
        blob(w * 0.45f, h * 0.62f, w * 0.55f, 0x8CFFECC8.toInt()) // cream
        blob(0f, h, w * 0.95f, 0xCCFFDEC8.toInt())           // peach, bottom
    }

    private fun writePdf(ctx: Context, doc: JSONObject, out: File) {
        val K = PDF_SCALE
        val pw = 595; val ph = 842
        val bg = doc.optBoolean("bg", false)   // page background: off by default (plain white, like a normal printed document)
        val inset = if (bg) 33f else 0f       // the page background that shows around the paper
        val m = if (bg) inset + 20f * K else 40.5f
        val cw = pw - 2 * m
        val accent = 0xFFE8772E.toInt(); val accentDark = 0xFFC25A14.toInt()
        val ink = 0xFF202122.toInt(); val soft = 0xFF54595D.toInt()
        val footLineY = ph - (if (bg) inset + 14f * K else 26f) - 5f * K - 7.5f * K * 1.25f
        val bottom = footLineY - 8f * K

        fun paint(size: Float, bold: Boolean, col: Int): TextPaint {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG)
            p.textSize = size
            p.color = col
            p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            return p
        }
        // same look as the example: Roboto + Noto Sans Devanagari for text (the phone's own default font, exactly what Chrome used),
        // Noto Serif (+ Noto Serif Devanagari) for the title and section headings. No colours: everything is the same dark ink.
        // Font choice (doc.font): "notes" = the same look as the title in the Notes screen (Inter-like semibold sans), "serif", "mono".
        val fontKey = doc.optString("font", "notes")
        val titleFace: Typeface = when (fontKey) {
            "serif" -> Typeface.SERIF
            "mono" -> Typeface.MONOSPACE
            else -> Typeface.SERIF   // the example's title and headings are serif; body text is the phone's normal sans
        }
        val bodyFace: Typeface? = when (fontKey) { "serif" -> Typeface.SERIF; "mono" -> Typeface.MONOSPACE; else -> null }
        val titleP = paint(TITLE_PT, false, ink).apply { typeface = titleFace }
        val metaP = paint(SMALL_PT, false, soft).apply { if (bodyFace != null) typeface = bodyFace }
        val h2P = paint(H2_PT, false, ink).apply { typeface = titleFace }
        val h3P = paint(H3_PT, true, ink).apply { if (bodyFace != null) typeface = Typeface.create(bodyFace, Typeface.BOLD) }
        val bodyP = paint(TEXT_PT, false, ink).apply { if (bodyFace != null) typeface = bodyFace }
        val noteP = paint(TEXT_PT, false, ink).apply { if (bodyFace != null) typeface = bodyFace }
        val footP = paint(FOOT_PT, false, 0xFF8A857D.toInt())

        val pages = ArrayList<ArrayList<Item>>()
        var cur = ArrayList<Item>()
        pages.add(cur)
        val top0 = if (bg) inset + 22f * K else 40f
        var y = top0

        fun newPage() { cur = ArrayList(); pages.add(cur); y = top0 + 16f }
        fun put(text: CharSequence, p: TextPaint, x: Float, w: Float, before: Float, after: Float, dot: Boolean, pitch: Float = BODY_PITCH, keep: Float = 0f) {
            if (text.isBlank()) return
            val l = StaticLayout.Builder.obtain(text, 0, text.length, p, w.toInt())
                .setLineSpacing(0f, 1f).setIncludePad(false).build()
            val hh = l.lineCount * pitch            // every line sits on the same fixed pitch, like the example
            var top = y + before
            if (top + hh + keep > bottom) {
                // measured page cut: a long paragraph is split at the last line that fits (never fewer than 2 lines on either page)
                // instead of jumping whole to the next page and leaving a big empty gap
                val fit = ((bottom - top) / pitch).toInt()
                if (keep == 0f && l.lineCount >= 4 && fit >= 2 && l.lineCount - fit >= 2) {
                    val cut = l.getLineEnd(fit - 1)
                    val first = text.subSequence(0, cut).trimEnd()
                    val rest = text.subSequence(cut, text.length).trimStart()
                    if (first.isNotEmpty() && rest.isNotEmpty()) {
                        val l1 = StaticLayout.Builder.obtain(first, 0, first.length, p, w.toInt())
                            .setLineSpacing(0f, 1f).setIncludePad(false).build()
                        cur.add(Item(l1, x, top, 0, floatArrayOf(pitch)))
                        if (dot) cur.add(Item(null, x - 9f, top + pitch * 0.5f, 2))
                        newPage()
                        put(rest, p, x, w, 0f, after, false, pitch, 0f)
                        return
                    }
                }
                newPage(); top = y
            }
            cur.add(Item(l, x, top, 0, floatArrayOf(pitch)))
            if (dot) cur.add(Item(null, x - 9f, top + pitch * 0.5f, 2))
            y = top + hh + after
        }
        fun box(text: String) {
            if (text.isBlank()) return
            val pad = 8f * K
            val l = StaticLayout.Builder.obtain(text, 0, text.length, noteP, (cw - 2 * pad).toInt()).setLineSpacing(0f, 1.4f).setIncludePad(false).build()
            var top = y + 6f * K
            if (top + l.height + 2 * pad > bottom) { newPage(); top = y }
            cur.add(Item(null, m, top, 6, floatArrayOf(cw, l.height + 2 * pad)))
            cur.add(Item(l, m + pad, top + pad, 0))
            y = top + l.height + 2 * pad + 4f * K
        }
        fun rule(kind: Int, gapBefore: Float, gapAfter: Float) { cur.add(Item(null, m, y + gapBefore, kind)); y += gapBefore + K + gapAfter }
        fun bars(x: JSONObject) {
            val lg = (0 until 3).map { i -> x.optJSONArray("legend")?.optString(i) ?: listOf("Good", "Medium", "Useless")[i] }
            val r = x.optJSONArray("rows") ?: return
            var max = 1f
            for (i in 0 until r.length()) { val v = r.getJSONObject(i).optJSONArray("v") ?: continue; max = maxOf(max, (v.optInt(0) + v.optInt(1) + v.optInt(2)).toFloat()) }
            if (y + 30f > bottom) newPage()
            cur.add(Item(null, m, y + 4f, 4, null, lg.joinToString("|"))); y += 22f
            for (i in 0 until r.length()) {
                val o = r.getJSONObject(i); val v = o.optJSONArray("v") ?: continue
                if (y + 15f > bottom) newPage()
                cur.add(Item(null, m, y, 3, floatArrayOf(v.optInt(0).toFloat(), v.optInt(1).toFloat(), v.optInt(2).toFloat(), max), o.optString("l")))
                y += 15f
            }
            y += 6f
        }

        // title, one detail line, a thin rule: the same order and gaps as the example
        put(doc.optString("title"), titleP, m, cw, 4f, 2f, false, 28f)
        put(doc.optString("sub"), metaP, m, cw, 2f, 0f, false, 15f)
        rule(9, 6f, 10f)

        val b = blocks(doc)
        for (i in 0 until b.length()) {
            val x = b.getJSONObject(i)
            val s = x.optString("s")
            when (x.optString("t")) {
                "box" -> if (doc.optBoolean("note", true)) box(s)
                "h2" -> { put(s, h2P, m, cw, 22f, 2f, false, 25f, keep = 60f); rule(5, 1f, 8f) }
                "h3" -> put(s, h3P, m, cw, 18f, 4f, false, 20f, keep = 44f)
                "li" -> if (x.optInt("term") == 1 && x.optString("w").isNotBlank()) {
                    // "Words to know": a plain paragraph with the word in bold, like the example
                    val sp = SpannableStringBuilder(s)
                    val wl = minOf(x.optString("w").length, s.length)
                    sp.setSpan(StyleSpan(Typeface.BOLD), 0, wl, 0)
                    
                                        put(sp, bodyP, m, cw, 0f, 6f, false)
                } else {
                    for (part in splitText(s)) put(part, bodyP, m + 16f, cw - 16f, 0f, 4f, true)
                }
                "meta" -> put(s, metaP, m, cw, 2f, 4f, false, 15f)
                "bars" -> bars(x)
                else -> for (part in splitText(s)) put(part, bodyP, m, cw, 0f, 13f, false)
            }
        }

        val bar = Paint(Paint.ANTI_ALIAS_FLAG); bar.color = accent
        val line = Paint(); line.color = 0xFFDDDDDD.toInt(); line.strokeWidth = K
        val hline = Paint(); hline.color = 0xFFA2A9B1.toInt(); hline.strokeWidth = K
        val dotP = Paint(Paint.ANTI_ALIAS_FLAG); dotP.color = ink
        val boxP = Paint(Paint.ANTI_ALIAS_FLAG); boxP.color = 0xFFFDF1E7.toInt()
        val chartCols = intArrayOf(0xFF2E9E5B.toInt(), 0xFFF4B400.toInt(), 0xFFE5484D.toInt())
        val chartP = Paint(Paint.ANTI_ALIAS_FLAG)
        val labP = paint(TEXT_PT, false, soft)
        val white = Paint(Paint.ANTI_ALIAS_FLAG); white.color = 0xFFFFFFFF.toInt()
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
        val card = RectF(inset, inset, pw - inset, ph - inset)
        val radius = 6f * K
        val total = pages.size
        val pdf = PdfDocument()
        for (n in 0 until total) {
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pw, ph, n + 1).create())
            val c = page.canvas
            if (bg) {
                drawBackdrop(c, pw.toFloat(), ph.toFloat())
                for (k in 6 downTo 1) {
                    shadow.color = 0x0C000000
                    c.drawRoundRect(RectF(card.left - k * 1.6f, card.top - k * 1.2f + 5f, card.right + k * 1.6f, card.bottom + k * 1.6f + 5f), radius + k, radius + k, shadow)
                }
                c.drawRoundRect(card, radius, radius, white)
                c.save()
                val clip = Path(); clip.addRoundRect(card, radius, radius, Path.Direction.CW)
                c.clipPath(clip)
                c.drawRect(card.left, card.top, card.right, card.top + 5f * K, bar)
                c.restore()
            } else {
                c.drawColor(0xFFFFFFFF.toInt())

            }
            if (n > 0) {
                val th = android.text.TextUtils.ellipsize(doc.optString("title"), footP, cw, android.text.TextUtils.TruncateAt.END).toString()
                c.drawText(th, m, top0 + 2f, footP)
                c.drawLine(m, top0 + 8f, pw - m, top0 + 8f, hline)
            }
            for (p in pages[n]) {
                when (p.kind) {
                    0 -> {
                        val l = p.layout
                        val pitch = p.vals?.getOrNull(0)
                        if (l != null && pitch != null) {
                            for (i in 0 until l.lineCount) {
                                val lt = l.getLineTop(i).toFloat(); val lb = l.getLineBottom(i).toFloat()
                                c.save()
                                c.translate(p.x, p.y + i * pitch - lt + (pitch - (lb - lt)) / 2f)
                                c.clipRect(0f, lt, l.width.toFloat(), lb)
                                l.draw(c); c.restore()
                            }
                        } else { c.save(); c.translate(p.x, p.y); l?.draw(c); c.restore() }
                    }
                    1 -> c.drawLine(p.x, p.y, pw - m, p.y, line)
                    5 -> c.drawLine(p.x, p.y, pw - m, p.y, hline)
                    6 -> { val v = p.vals!!; c.drawRoundRect(RectF(p.x, p.y, p.x + v[0], p.y + v[1]), 6f * K, 6f * K, boxP); c.drawRoundRect(RectF(p.x, p.y + 4f * K, p.x + 3.2f * K, p.y + v[1] - 4f * K), 2f, 2f, bar) }
                    7 -> { val v = p.vals!!; c.drawRoundRect(RectF(p.x, p.y, p.x + v[0], p.y + v[1]), 2f, 2f, bar) }
                    9 -> c.drawRoundRect(RectF(p.x, p.y, p.x + 46f, p.y + 3.4f), 2f, 2f, bar)
                    3 -> {
                        val v = p.vals!!
                        c.drawText(p.text ?: "", p.x, p.y + 9f, labP)
                        val x0 = p.x + 78f; val full = cw - 78f - 26f
                        var xx = x0
                        for (k in 0 until 3) {
                            val w = v[k] / v[3] * full
                            if (w > 0f) { chartP.color = chartCols[k]; c.drawRect(xx, p.y + 1f, xx + w, p.y + 11f, chartP); xx += w }
                        }
                        c.drawText((v[0] + v[1] + v[2]).toInt().toString(), pw - m - 20f, p.y + 9f, labP)
                    }
                    4 -> {
                        val names = (p.text ?: "").split("|")
                        var xx = p.x
                        for (k in 0 until 3) {
                            chartP.color = chartCols[k]; c.drawCircle(xx + 4f, p.y + 5f, 3.5f, chartP)
                            val nm = names.getOrElse(k) { "" }
                            c.drawText(nm, xx + 12f, p.y + 8.5f, labP)
                            xx += 24f + labP.measureText(nm)
                        }
                    }
                    else -> c.drawCircle(p.x, p.y, 1.5f * K, dotP)
                }
            }
            c.drawLine(m, footLineY, pw - m, footLineY, line)
            val ft = doc.optString("foot", "LearnVault") + " · " + doc.optString("pageWord", "Page") + " " + (n + 1) + " " + doc.optString("ofWord", "of") + " " + total
            c.drawText(ft, (pw - footP.measureText(ft)) / 2f, footLineY + 5f * K + 7.5f * K * 0.9f, footP)
            pdf.finishPage(page)
        }
        FileOutputStream(out).use { pdf.writeTo(it) }
        pdf.close()
    }
}
