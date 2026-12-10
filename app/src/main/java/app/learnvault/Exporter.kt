package app.learnvault

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Turns one document model (built by the page) into PDF, Markdown, Artifact (HTML) or plain text.
 * Model: {title, sub, lang, foot, pageWord, ofWord, blocks:[{t: h2|h3|p|li|meta, s: text} or {t:"bars", legend:[3 names], rows:[{l:label, v:[good,medium,useless]}]}]}
 */
object Exporter {
    class Out(val share: Intent, val msg: String, val file: File, val mime: String)

    fun export(ctx: Context, fmt: String, doc: JSONObject, auto: Boolean = false): Out {
        var ext: String
        var mime: String
        when (fmt) {
            "md" -> { ext = "md"; mime = "text/markdown" }
            "html" -> { ext = "html"; mime = "text/html" }
            "txt" -> { ext = "txt"; mime = "text/plain" }
            else -> { ext = "pdf"; mime = "application/pdf" }
        }
        val dir = File(ctx.cacheDir, if (auto) "exports-auto" else "exports")   // the automatic daily save must not delete the file you are viewing
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val base = (if (doc.optString("raw").isNotBlank() && doc.optInt("skill") == 1) "SKILL" else safeName(doc.optString("title", "LearnVault"))) + "_" + day
        var file = File(dir, base + "." + ext)
        var textFallback = false
        when (ext) {
            "pdf" -> if (!chromePdf(ctx, doc, file)) {
                // v4.115: a PDF that this phone cannot print is never lost: the same document is saved as a .txt instead.
                ext = "txt"; mime = "text/plain"; textFallback = true
                file = File(dir, base + ".txt")
                file.writeText(if (doc.optString("raw").isNotBlank()) doc.optString("raw") else plain(doc), Charsets.UTF_8)
            }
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
        val msg = when {
            textFallback && saved -> "PDF could not be made. Saved a .txt copy in Downloads/LearnVault ✓"
            textFallback -> "PDF could not be made. A .txt copy is ready."
            saved -> "Saved in Downloads/LearnVault ✓"
            else -> "Ready ✓ Opened here. Tap Share to send it"
        }
        return Out(send, msg, file, mime)
    }

    /** Removes the files made earlier for a note that turned out to be junk (cache copy and Downloads/LearnVault copy). Never throws. */
    fun removeFor(ctx: Context, titles: List<String>) {
        for (t in titles) {
            if (t.isBlank()) continue
            val base = safeName(t)
            val keep = { n: String -> n == base || n.startsWith(base + "_") }
            try { File(ctx.cacheDir, "exports").listFiles()?.forEach { if (keep(it.nameWithoutExtension)) it.delete() } } catch (e: Exception) { }
            if (Build.VERSION.SDK_INT >= 29) { try { removeFromDownloads(ctx, base) } catch (e: Exception) { } }
        }
    }

    @RequiresApi(29)
    private fun removeFromDownloads(ctx: Context, base: String) {
        val u = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        ctx.contentResolver.query(u, arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME), MediaStore.Downloads.RELATIVE_PATH + " LIKE ?", arrayOf("Download/LearnVault%"), null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                val n = name.substringBeforeLast('.')
                if (n == base || n.startsWith(base + "_")) {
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
        val res = ctx.contentResolver
        // the same name saved again replaces the earlier copy, so Downloads/LearnVault does not fill with "name (1)", "name (2)"
        var u: android.net.Uri? = null
        try {
            res.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Downloads._ID),
                MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + " LIKE ?",
                arrayOf(file.name, "Download/LearnVault%"), null)?.use { c ->
                if (c.moveToFirst()) u = android.content.ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0))
            }
        } catch (e: Exception) { u = null }
        if (u != null) {
            try {
                val o = res.openOutputStream(u!!, "wt")
                if (o != null) { o.use { out -> file.inputStream().use { it.copyTo(out) } }; return true }
            } catch (e: Exception) { }
        }
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/LearnVault")
        }
        val nu = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
        val o = res.openOutputStream(nu) ?: return false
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
    // v4.112: laid out like a text file made by Claude: title with an underline, a blank line between parts,
    // headings underlined, "- " bullets, short paragraphs, no stray spaces, one new line at the end.
    private fun plain(doc: JSONObject): String {
        val title = doc.optString("title").trim()
        val sb = StringBuilder(title).append("\n").append("=".repeat(title.length.coerceIn(3, 60))).append("\n")
        val sub = doc.optString("sub").trim()
        if (sub.isNotBlank()) sb.append(sub).append("\n")
        sb.append("\n")
        val b = blocks(doc)
        var prevLi = false
        for (i in 0 until b.length()) {
            val x = b.getJSONObject(i)
            val s = x.optString("s").trim()
            val t = x.optString("t")
            if (prevLi && t != "li") sb.append("\n")
            when (t) {
                "h2" -> sb.append("\n").append(s).append("\n").append("-".repeat(s.length.coerceIn(3, 50))).append("\n\n")
                "h3" -> sb.append("\n").append(s).append("\n\n")
                "li" -> sb.append("- ").append(s).append("\n")
                "meta" -> sb.append(s).append("\n\n")
                "bars" -> sb.append(barsPlain(x)).append("\n")
                else -> sb.append(s).append("\n\n")
            }
            prevLi = t == "li"
        }
        return sb.toString().replace("\r\n", "\n").replace(Regex("[ \\t]+\\n"), "\n").replace(Regex("\\n{3,}"), "\n\n").trim() + "\n"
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
    private const val PRINT_CSS = "@font-face{font-family:'LV Noto Serif';src:url(fonts/NotoSerif-Regular.ttf)}@font-face{font-family:'LV Noto Serif Devanagari';src:url(fonts/NotoSerifDevanagari-Regular.ttf)}" +
        "html{-webkit-print-color-adjust:exact;print-color-adjust:exact}" +
        "body{margin:0;padding:0 12pt;color:#202122;font:12pt/19.5pt Roboto,'Noto Sans Devanagari','Noto Sans Bengali','Noto Sans Tamil','Noto Sans Telugu','Noto Sans Gujarati','Noto Sans Kannada','Noto Sans Malayalam','Noto Sans Gurmukhi','Noto Sans Arabic','Noto Sans CJK SC','Noto Sans',sans-serif;orphans:2;widows:2}" +
        "h1,h2{font-family:'LV Noto Serif','LV Noto Serif Devanagari','Noto Serif','Noto Serif Devanagari','Noto Serif Bengali','Noto Serif Tamil','Noto Serif Telugu','Noto Serif Gujarati','Noto Serif Kannada','Noto Serif Malayalam',Georgia,serif;font-weight:400;color:#202122}" +
        "h1{font-size:20.4pt;line-height:1.3;margin:17pt 0 3pt}" +
        "h2{font-size:18pt;line-height:20.4pt;margin:12pt 0 0;padding:0 0 11pt 4.5pt;border-bottom:.75pt solid #dadde3;break-after:avoid;page-break-after:avoid}" +
        "h3{font-size:14.4pt;line-height:19.5pt;font-weight:700;margin:12pt 0 4.5pt;break-after:avoid;page-break-after:avoid}" +
        "p{margin:0 0 12pt;orphans:2;widows:2}ul{margin:0 0 12pt;padding-left:12pt}li{margin:0 0 7.5pt}" +
        ".meta{color:#54595d;font-size:10pt;line-height:15pt;margin:0 0 4pt}.rule{height:0;margin:0 0 8pt}" +
        ".box{background:#fdf1e7;border-radius:6pt;padding:8pt 10pt;margin:6pt 0 10pt;break-inside:avoid;page-break-inside:avoid}.box p{margin:0}" +
        ".term b{font-weight:700}"

    /** Orange look (setting is off by default): a full-width line at the very top edge of page 1, bold title, orange headings, no line under the sub-title.
     *  The page margin is 0 here, so the line can touch the paper edge; the table header/footer rows give every page the same 28.5 pt top and bottom gap. */
    private const val ACCENT_CSS = "body{padding:0}.pg{width:100%;border-collapse:collapse}.pg td{padding:0 40.5pt}.pg .sp{height:28.5pt;padding:0}" +
        ".topbar{position:absolute;top:0;left:0;right:0;height:6pt;background:#e7772d}" +
        "h1{font-family:Roboto,'Noto Sans Devanagari','Noto Sans Bengali','Noto Sans Tamil','Noto Sans Telugu','Noto Sans Gujarati','Noto Sans Kannada','Noto Sans Malayalam','LV Noto Serif Devanagari',sans-serif;font-weight:700;font-size:18pt;color:#1c1b19}" +
        ".meta{color:#686763}.rule{display:none}h3,body{color:#1c1b19}" +
        "h2{font-family:Roboto,'Noto Sans Devanagari','Noto Sans Bengali','Noto Sans Tamil','Noto Sans Telugu','Noto Sans Gujarati','Noto Sans Kannada','Noto Sans Malayalam',sans-serif;font-weight:700;font-size:14.4pt;line-height:20pt;color:#b05f2a;border-bottom:.75pt solid #dcd9d3;padding:0 0 3pt;margin:14pt 0 8pt}"

    /** The two options of the old writer, kept: doc.font (serif / mono body text) and doc.bg (a soft paper tint behind the page). */
    private fun extraCss(doc: JSONObject): String {
        val sb = StringBuilder()
        when (doc.optString("font", "notes")) {
            "serif" -> sb.append("body{font-family:'Noto Serif','Noto Serif Devanagari','Noto Serif Bengali','Noto Serif Tamil','Noto Serif Telugu','Noto Serif Gujarati','Noto Serif Kannada','Noto Serif Malayalam',Georgia,serif}")
            "mono" -> sb.append("body{font-family:'Roboto Mono','Droid Sans Mono','Noto Sans Mono','Noto Sans Devanagari',monospace}")
        }
        if (doc.optBoolean("bg", false)) sb.append("html{background:#fbf3ea}")
        if (doc.optBoolean("acc", true)) sb.append(ACCENT_CSS)
        return sb.toString()
    }

    /** The page the phone's Chrome prints. Same sizes as the Wikipedia example: 12 pt text on a 19.5 pt line, serif 20.4 pt title, 18 pt serif headings with a thin line. */
    private fun printHtml(doc: JSONObject): String {
        val sb = StringBuilder()
        val lang = doc.optString("lang", "en")
        sb.append("<!doctype html><html lang=\"").append(e(lang)).append("\"").append(if (lang in setOf("ar", "ur", "fa", "he")) " dir=\"rtl\"" else "")
            .append("><head><meta charset=\"utf-8\"><title>").append(e(doc.optString("title"))).append("</title><style>").append(PRINT_CSS).append(extraCss(doc)).append("</style></head><body>")
        val acc = doc.optBoolean("acc", true)
        if (acc) sb.append("<div class=\"topbar\"></div><table class=\"pg\"><thead><tr><td><div class=\"sp\"></div></td></tr></thead><tfoot><tr><td><div class=\"sp\"></div></td></tr></tfoot><tbody><tr><td>")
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
        if (acc) sb.append("</td></tr></tbody></table>")
        return sb.append("</body></html>").toString()
    }

    /** The ONLY PDF maker: the page below is printed by the phone's Chrome engine (WebView, Skia PDF). Returns false if the WebView cannot print. */
    private fun chromePdf(ctx: Context, doc: JSONObject, file: File): Boolean = try {
        android.print.LvPdfPrint.render(ctx, printHtml(doc), file, if (doc.optBoolean("acc", true)) 0 else 396)
    } catch (t: Throwable) { false }

    // ---------- helper: long text -> paragraphs ----------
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
}
