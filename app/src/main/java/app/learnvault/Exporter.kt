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
 * Model: {title, sub, lang, foot, pageWord, ofWord, blocks:[{t: h2|h3|p|li|meta, s: text} or {t:"bars", legend:[3 names], rows:[{l:label, v:[good,medium,useless]}]}]}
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
            "pdf" -> writePdf(ctx, doc, file)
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
        sb.append("<!doctype html><html lang=\"").append(e(doc.optString("lang", "en"))).append("\"><head><meta charset=\"utf-8\">")
        sb.append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>").append(e(doc.optString("title"))).append("</title><style>")
        sb.append("body{margin:0;background:#FBF5EC;color:#1c1b1a;font:16px/1.65 system-ui,-apple-system,'Segoe UI',Roboto,'Noto Sans Devanagari','Noto Sans',Arial,sans-serif}")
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
     * The title is set exactly like the example in "How a PDF will look": the page's serif title font (Instrument Serif when the
     * font file is in the app, else the phone's serif), regular weight made semi-bold, and the same size relative to the text.
     */
    private fun titleFace(ctx: Context): Typeface = try {
        Typeface.createFromAsset(ctx.assets, "fonts/InstrumentSerif-Regular.ttf")
    } catch (e: Throwable) { Typeface.SERIF }

    private fun writePdf(ctx: Context, doc: JSONObject, out: File) {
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
        // sizes copied from the example page (title 17, headings 12.5, text 11.5, details 10.5, footer 9.5) scaled so the text stays 11 pt
        val titleP = paint(16.3f, false, ink).apply { typeface = titleFace(ctx); isFakeBoldText = true }
        val h2P = paint(12f, true, accentDark)
        val h3P = paint(12.5f, true, ink)
        val bodyP = paint(11f, false, ink)
        val metaP = paint(10f, false, soft)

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
                "bars" -> bars(x)
                else -> for (part in splitText(s)) put(part, bodyP, m, cw, 0f, 7f, false)
            }
        }

        val bar = Paint(); bar.color = accent
        val line = Paint(); line.color = 0x33000000; line.strokeWidth = 0.8f
        val dotP = Paint(Paint.ANTI_ALIAS_FLAG); dotP.color = accent
        val footP = paint(9f, false, soft)
        val chartCols = intArrayOf(0xFF2E9E5B.toInt(), 0xFFF4B400.toInt(), 0xFFE5484D.toInt())
        val chartP = Paint(Paint.ANTI_ALIAS_FLAG)
        val labP = paint(8.5f, false, soft)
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
