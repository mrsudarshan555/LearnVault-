package com.learnvault.app

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import org.json.JSONArray

/** Notes formats the user picks in onboarding: PDF, Markdown, Artifact (a styled web page) or plain text. */
object Formats {
    val all = listOf("pdf" to "PDF", "md" to "Markdown", "html" to "Artifact", "txt" to "Plain text")
    fun label(k: String) = all.firstOrNull { it.first == k }?.second ?: "PDF"
    fun mime(k: String) = when (k) { "md" -> "text/markdown"; "html" -> "text/html"; "txt" -> "text/plain"; else -> "application/pdf" }
}

object Export {
    private fun points(c: Clip): List<String> = try { val a = JSONArray(c.keyPointsJson); (0 until a.length()).map { a.getString(it) } } catch (e: Exception) { emptyList() }
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun score(l: String, clips: List<Clip>) = Score.of(clips)?.let { Words.t(l, "score") + " $it%" } ?: Words.t(l, "noscore")
    private fun counts(l: String, clips: List<Clip>): String {
        val d = clips.filter { it.status == "DONE" }
        val w = { k: String -> Words.t(l, k) }
        return Words.count(l, clips.size) + " · " + d.count { it.tag == "useful" } + " " + w("useful") + ", " + d.count { it.tag == "okay" } + " " + w("okay") + ", " + d.count { it.tag == "useless" } + " " + w("useless")
    }

    fun markdown(clips: List<Clip>, notes: List<Note>, goal: String, l: String = "en"): String = buildString {
        append("# LearnVault · ${Humanize.dateLong(System.currentTimeMillis())}\n\n")
        append("**${score(l, clips)}** · ${counts(l, clips)}\n\n")
        if (goal.isNotBlank()) append("_${Words.t(l, "goal")}: ${goal}_\n\n")
        clips.sortedBy { it.startedAt }.forEach { c ->
            append("## ${Humanize.clock(c.startedAt)} · ${c.topic.ifBlank { Words.t(l, "topic") }}\n")
            append("`${Words.tag(l, c.tag, c.status == "DONE")}` · ${Humanize.duration(c.durationSec)}\n\n")
            append(c.summary.ifBlank { Words.t(l, "pending") } + "\n\n")
            points(c).forEach { append("- $it\n") }; if (points(c).isNotEmpty()) append("\n")
        }
        if (notes.isNotEmpty()) { append("## ${Words.t(l, "notes")}\n\n"); notes.forEach { append("### ${it.title}\n${it.body}\n\n") } }
    }

    fun text(clips: List<Clip>, notes: List<Note>, goal: String, l: String = "en") = markdown(clips, notes, goal, l).replace(Regex("[#*_`]"), "")

    fun html(clips: List<Clip>, notes: List<Note>, goal: String, l: String = "en"): String {
        val tagCol = mapOf("useful" to "#2E9E5B", "okay" to "#D9A400", "useless" to "#E5484D")
        val cards = clips.sortedBy { it.startedAt }.joinToString("") { c ->
            val col = tagCol[c.tag] ?: "#999"
            "<article><div class=meta><span class=tag style=\"background:$col\">${esc(Words.tag(l, c.tag, c.status == "DONE"))}</span> ${Humanize.clock(c.startedAt)} · ${Humanize.duration(c.durationSec)}</div>" +
                "<h2>${esc(c.topic.ifBlank { Words.t(l, "topic") })}</h2><p>${esc(c.summary.ifBlank { Words.t(l, "pending") })}</p>" +
                (points(c).takeIf { it.isNotEmpty() }?.joinToString("", "<ul>", "</ul>") { "<li>${esc(it)}</li>" } ?: "") + "</article>"
        }
        val mine = notes.joinToString("") { "<article><h2>${esc(it.title)}</h2><p>${esc(it.body).replace("\n", "<br>")}</p></article>" }
        return "<!doctype html><html lang=${when (l) { "hinglish" -> "hi-Latn"; "auto" -> "en"; else -> l }} dir=${if (l == "ar" || l == "ur") "rtl" else "ltr"}><head><meta charset=utf-8><meta name=viewport content=\"width=device-width,initial-scale=1\"><title>LearnVault · ${Humanize.dateShort(System.currentTimeMillis())}</title><style>" +
            ":root{--bg:#FBF8F5;--card:#fff;--ink:#111;--grey:#7d7d7d;color-scheme:light dark}@media(prefers-color-scheme:dark){:root{--bg:#111;--card:#1c1c1c;--ink:#f3f3f3;--grey:#a0a0a0}}" +
            "body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.55 system-ui,sans-serif}main{max-width:640px;margin:0 auto;padding:28px 18px}h1{font:400 34px Georgia,serif;margin:0}h2{font:400 22px Georgia,serif;margin:6px 0}" +
            ".sub{color:var(--grey);margin:6px 0 22px}article{background:var(--card);border-radius:22px;padding:16px 18px;margin:12px 0;box-shadow:0 8px 24px rgba(0,0,0,.06)}.meta{font-size:13px;color:var(--grey)}" +
            ".tag{color:#fff;border-radius:99px;padding:2px 10px;font-size:12px}.score{display:inline-block;background:#FF7A1A;color:#fff;border-radius:99px;padding:4px 14px}" +
            "</style></head><body><main><h1>LearnVault</h1><div class=sub>${Humanize.dateLong(System.currentTimeMillis())}${if (goal.isNotBlank()) " · " + Words.t(l, "goal") + ": " + esc(goal) else ""}</div>" +
            "<p><span class=score>${esc(score(l, clips))}</span> &nbsp; ${esc(counts(l, clips))}</p>$cards${if (mine.isNotEmpty()) "<h2 style=margin-top:28px>${Words.t(l, "notes")}</h2>$mine" else ""}</main></body></html>"
    }

    /** Builds the PDF like the PDF skill advises: one type scale, real paragraph flow (StaticLayout, so Hindi shapes correctly),
     *  page footers with "Page x of y", no text overflow. Two passes: first counts pages, second draws. */
    private fun renderPdf(ctx: Context, clips: List<Clip>, notes: List<Note>, goal: String, l: String, out: PdfDocument?, total: Int): Int {
        val W = 595; val H = 842; val M = 44
        var pn = 0; var page: PdfDocument.Page? = null; var cv: Canvas? = null; var y = 0f
        val logo = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.logo)?.let { d -> Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 120, 120); d.draw(Canvas(b)) } }
        fun tp(sz: Float, col: Int, bold: Boolean = false, serif: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = sz; color = col; isFakeBoldText = bold; if (serif) typeface = Typeface.SERIF }
        fun footer() {
            val c = cv ?: return
            val p = tp(9f, 0xFF888888.toInt()); c.drawText("LearnVault · ${Humanize.dateShort(System.currentTimeMillis())}", M.toFloat(), H - 22f, p)
            val t = Words.t(l, "page") + " $pn " + Words.t(l, "of") + " $total"; c.drawText(t, W - M - p.measureText(t), H - 22f, p)
        }
        fun newPage() {
            if (page != null) { footer(); page?.let { out?.finishPage(it) } }
            pn++; page = out?.startPage(PdfDocument.PageInfo.Builder(W, H, pn).create()); cv = page?.canvas
            cv?.drawRect(0f, 0f, W.toFloat(), 8f, Paint().apply { color = 0xFFFF7A1A.toInt() }); y = M.toFloat()
        }
        fun block(text: String, p: TextPaint, x: Int = M, gap: Float = 6f, keep: Float = 0f) {
            val l = StaticLayout.Builder.obtain(text, 0, text.length, p, W - M - x).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.15f).build()
            if (y + l.height + keep > H - 50) newPage()
            cv?.let { c -> c.save(); c.translate(x.toFloat(), y); l.draw(c); c.restore() }
            y += l.height + gap
        }
        newPage()
        logo?.let { cv?.drawBitmap(it, null, RectF(M.toFloat(), y, M + 40f, y + 40f), Paint(Paint.FILTER_BITMAP_FLAG)) }
        cv?.drawText("LearnVault", M + 52f, y + 27f, tp(24f, Color.BLACK, serif = true))
        y += 54f
        block(Humanize.dateLong(System.currentTimeMillis()), tp(13f, 0xFF777777.toInt()), gap = 4f)
        if (goal.isNotBlank()) block(Words.t(l, "goal") + ": $goal", tp(12f, 0xFF777777.toInt()), gap = 4f)
        block(score(l, clips), tp(22f, 0xFFFF7A1A.toInt(), true, true), gap = 2f)
        block(counts(l, clips), tp(12f, 0xFF444444.toInt()), gap = 16f)
        val tagCol = mapOf("useful" to 0xFF2E9E5B.toInt(), "okay" to 0xFFD9A400.toInt(), "useless" to 0xFFE5484D.toInt())
        for (c in clips.sortedBy { it.startedAt }) {
            val col = if (c.status == "DONE") tagCol[c.tag] ?: Color.GRAY else Color.GRAY
            block("${Humanize.clock(c.startedAt)} · ${c.topic.ifBlank { Words.t(l, "topic") }}", tp(15f, Color.BLACK, true, true), gap = 1f, keep = 70f)
            block("${Words.tag(l, c.tag, c.status == "DONE")} · ${Humanize.duration(c.durationSec)}", tp(10f, col, true), gap = 4f)
            block(c.summary.ifBlank { Words.t(l, "pending") }, tp(11f, 0xFF333333.toInt()), M + 8, gap = 3f)
            points(c).forEach { block("•  $it", tp(10.5f, 0xFF444444.toInt()), M + 14, gap = 1f) }
            y += 12f
        }
        if (notes.isNotEmpty()) {
            block(Words.t(l, "notes"), tp(18f, Color.BLACK, true, true), gap = 6f, keep = 60f)
            notes.forEach { block(it.title, tp(13f, Color.BLACK, true), gap = 1f, keep = 40f); block(it.body, tp(11f, 0xFF333333.toInt()), M + 8, gap = 10f) }
        }
        footer(); page?.let { out?.finishPage(it) }
        return pn
    }

    /** Creates the file in Downloads/LearnVault (MediaStore, no storage permission). Returns uri + mime. */
    fun make(ctx: Context, fmt: String, clips: List<Clip>, notes: List<Note>): Pair<Uri?, String> {
        val goal = Prefs.goal(ctx); val lc = Langs.current(ctx).code; val name = "LearnVault_${Humanize.dateShort(System.currentTimeMillis())}.$fmt"
        val v = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, Formats.mime(fmt))
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/LearnVault")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return null to Formats.mime(fmt)
        ctx.contentResolver.openOutputStream(uri)?.use { os ->
            when (fmt) {
                "md" -> os.write(markdown(clips, notes, goal, lc).toByteArray())
                "html" -> os.write(html(clips, notes, goal, lc).toByteArray())
                "txt" -> os.write(text(clips, notes, goal, lc).toByteArray())
                else -> {
                    val pages = renderPdf(ctx, clips, notes, goal, lc, null, 0)
                    val doc = PdfDocument(); renderPdf(ctx, clips, notes, goal, lc, doc, pages); doc.writeTo(os); doc.close()
                }
            }
        }
        return uri to Formats.mime(fmt)
    }

    fun deleteAll(ctx: Context) {
        try { ctx.contentResolver.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("Download/LearnVault%")) } catch (_: Exception) {}
    }
}
