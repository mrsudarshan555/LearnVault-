package app.learnvault.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Ai
import app.learnvault.Exporter
import app.learnvault.data.ExportDocs
import app.learnvault.data.ItemsRepo
import app.learnvault.data.LinkFlow
import app.learnvault.data.NotesRepo
import app.learnvault.data.PdfFile
import app.learnvault.data.Repo
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvLabel
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.human
import app.learnvault.ui.components.kindLabel
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.openUrl
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject

@Composable
fun ItemScreen(onPage: (String) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    val id = ScreenState.curId
    val item = remember(items, id) { items.firstOrNull { it.optString("id") == id } }
    var edit by remember(id) { mutableStateOf(false) }
    var removeAsk by remember(id) { mutableStateOf(false) }
    var eTitle by remember(id) { mutableStateOf("") }
    var eSummary by remember(id) { mutableStateOf("") }
    var ePoints by remember(id) { mutableStateOf("") }
    var eTerms by remember(id) { mutableStateOf("") }
    var folder by remember(id) { mutableStateOf(item?.let { it.optString("folder").ifBlank { it.optString("topic") } } ?: "") }
    var tags by remember(id) { mutableStateOf(NotesRepo.tagsOf(item).joinToString(", ")) }

    if (item == null) {
        LvScreen {
            LvTopBar("Video note", onBack = onBack, serif = true, titleSize = 28)
            BasicText("This item was removed.", style = LvType.small.copy(color = LvTheme.colors.grey))
        }
        return
    }

    fun beginEdit() {
        eTitle = item.optString("title")
        eSummary = item.optString("summary")
        val pts = item.optJSONArray("points")
        ePoints = if (pts == null) "" else (0 until pts.length()).joinToString("\n") { pts.optString(it) }
        val terms = item.optJSONArray("terms")
        eTerms = if (terms == null) "" else (0 until terms.length()).joinToString("\n") {
            val z = terms.optJSONObject(it) ?: return@joinToString ""
            if (z.optString("m").isBlank()) z.optString("w") else z.optString("w") + " — " + z.optString("m")
        }
        edit = true
    }

    LvScreen {
        LvTopBar("Video note", onBack = onBack, serif = true, titleSize = 28, actions = {
            LvCircleButton("pencil", { if (edit) edit = false else beginEdit() }, description = "Edit")
        })

        if (edit) {
            LvLabel("Title", top = 0.dp)
            LvInput(eTitle.take(120), { eTitle = it }, placeholder = "Title")
            LvLabel("Summary")
            LvInput(eSummary, { eSummary = it }, placeholder = "Summary", singleLine = false, maxLines = 40, minHeight = 140.dp)
            LvLabel("Key points (one per line)")
            LvInput(ePoints, { ePoints = it }, placeholder = "One key point per line", singleLine = false, maxLines = 30, minHeight = 100.dp)
            LvLabel("Words to know (word — meaning, one per line)")
            LvInput(eTerms, { eTerms = it }, placeholder = "Writ — A court order…", singleLine = false, maxLines = 30, minHeight = 90.dp)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LvPill("Save changes", {
                    val pts = JSONArray()
                    ePoints.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.forEach { pts.put(it) }
                    val terms = JSONArray()
                    eTerms.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                        val p = line.split(Regex("\\s+[—-]\\s+"), 2)
                        terms.put(JSONObject().put("w", p[0].trim()).put("m", if (p.size > 1) p[1].trim() else ""))
                    }
                    ItemsRepo.update(id, JSONObject().put("title", eTitle.trim().take(120)).put("summary", eSummary.trim())
                        .put("points", pts).put("terms", terms).put("manual", 1).put("ai", 1).put("aiErr", 0).put("edited", 1))
                    edit = false
                    toast(ctx, "Saved")
                }, modifier = Modifier.weight(1f))
                LvChip("Cancel", onClick = { edit = false })
            }
            return@LvScreen
        }

        BasicText(
            item.optString("platform") + " · " + kindLabel(item) + " · " + human(item.optLong("t", 0L)) +
                (if (item.optString("channel").isNotBlank()) " · " + item.optString("channel") else ""),
            style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey)
        )
        BasicText(
            item.optString("title").ifBlank { item.optString("platform") },
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 30.sp, color = LvTheme.colors.ink, lineHeight = 37.sp),
            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp)
        )

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Good", "Medium", "Useless").forEachIndexed { i, label ->
                LvChip(label, onClick = { ItemsRepo.setClass(id, i) }, on = item.optInt("cls", 1) == i)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip(if (item.optBoolean("fav")) "★ Favourite" else "☆ Favourite", onClick = {
                ItemsRepo.update(id, JSONObject().put("fav", !item.optBoolean("fav")))
            }, on = item.optBoolean("fav"))
            LvChip(if (item.optBoolean("pinned")) "Pinned" else "Pin", onClick = {
                ItemsRepo.update(id, JSONObject().put("pinned", !item.optBoolean("pinned")))
            }, on = item.optBoolean("pinned"))
        }

        if (item.optString("why").isNotBlank()) {
            BasicText(
                item.optString("why"),
                style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey),
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (item.optString("summary").isBlank()) {
            BasicText(
                if (hasKey(ctx)) "The note is still being written, or it could not finish. Try “Write summary again”."
                else "Add your Gemini key in Settings to get a detailed note.",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 19.sp),
                modifier = Modifier.padding(top = 20.dp)
            )
        } else {
            DocView(item, state.lang, state.cfgString("fmt", "PDF"), Modifier.padding(top = 18.dp))
        }

        TranscriptCard(item, onOpen = { onPage("trp") })

        if (item.optString("channel").isNotBlank()) {
            val label = when (item.optString("platform")) {
                "YouTube" -> "YouTube channel"; "Instagram" -> "Instagram account"
                "TikTok" -> "TikTok account"; "Facebook" -> "Facebook account"
                "Snapchat" -> "Snapchat account"; else -> item.optString("platform")
            }
            BasicText(
                "Source: $label · ${item.optString("channel")}",
                style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey),
                modifier = Modifier.padding(top = 14.dp)
            )
        }

        val srcTxt = when {
            item.optInt("aud", 0) == 1 -> "Written from the audio your phone played. The speech was turned into text on your phone and the sound was thrown away."
            item.optString("src") == "transcript" -> "Written from the video’s captions."
            item.optString("src") == "description" -> "Written from the video’s description."
            item.optString("src") == "title" -> "Written from the title only, so it stays general."
            else -> ""
        }
        if (srcTxt.isNotBlank()) {
            BasicText(srcTxt, style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey), modifier = Modifier.padding(top = 14.dp))
        }

        if (item.optString("summary").isNotBlank() && item.optInt("nopdf", 0) != 1) {
            PdfCard(ctx, item, state.cfgString("fmt", "PDF"), onPage)
        } else if (item.optInt("junk", 0) == 1) {
            BasicText(
                "The sound was too unclear to write a real note, so no PDF is made for this one.",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 19.sp),
                modifier = Modifier.padding(top = 18.dp)
            )
        }

        FolderHelp()
        LvLabel("Folder")
        LvInput(folder.take(40), { folder = it }, placeholder = "e.g. Polity")
        LvLabel("Tags (separate with commas)")
        LvInput(tags, { tags = it }, placeholder = "e.g. exam, important")
        LvPill("Save folder and tags", {
            ItemsRepo.update(id, JSONObject().put("folder", folder.trim().take(40)).put("tags", NotesRepo.tagJson(NotesRepo.parseTags(tags))))
            toast(ctx, "Saved")
        }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))

        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (item.optString("url").isNotBlank()) {
                ActionChip("Open video", LvTheme.colors.ink) { openUrl(ctx, item.optString("url")) }
            }
            if (hasKey(ctx)) {
                ActionChip("Write summary again", LvTheme.colors.ink) {
                    ItemsRepo.update(id, JSONObject().put("ai", 0).put("aiErr", 0))
                    LinkFlow.enrich(ctx, id)
                    toast(ctx, "Writing again…")
                }
            }
            ActionChip("Remove", Color(0xFFE5484D)) { removeAsk = true }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (removeAsk) {
        LvSheet({ removeAsk = false }) {
            BasicText("Remove this item?", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
            BasicText(
                "It will be removed from your counts and notes.",
                style = LvType.small.copy(color = LvTheme.colors.grey),
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
            )
            LvPill("Remove", {
                ItemsRepo.delete(id)
                removeAsk = false
                onBack()
            }, modifier = Modifier.fillMaxWidth())
            LvPill("Cancel", { removeAsk = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }
}

@Composable
private fun DocView(x: JSONObject, lang: String, chosen: String, modifier: Modifier = Modifier) {
    val c = LvTheme.colors
    val H = ExportDocs.head(lang)
    val title = x.optString("title").ifBlank { x.optString("platform") }
    val meta = listOf("LearnVault", H.r.getOrNull(x.optInt("cls", 1).coerceIn(0, 2)) ?: "Medium",
        x.optString("platform"), x.optString("channel")).filter { it.isNotBlank() }.joinToString(" · ")
    val pars = x.optString("summary").split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotBlank() }
    val pts = x.optJSONArray("points")
    val terms = x.optJSONArray("terms")
    val sections = x.optJSONArray("sections")
    val todo = x.optJSONArray("todo")

    if (chosen == "Markdown" || chosen == "Plain text") {
        val sb = StringBuilder()
        if (chosen == "Markdown") {
            sb.append("# ").append(title).append("\n\n_").append(meta).append("_\n\n")
            if (pars.isNotEmpty()) { sb.append("## ").append(H.sum).append("\n"); pars.forEach { sb.append(it).append("\n\n") } }
            if (pts != null && pts.length() > 0) {
                sb.append("## ").append(H.pts).append("\n")
                for (i in 0 until pts.length()) sb.append("- ").append(pts.optString(i)).append("\n")
                sb.append("\n")
            }
            if (terms != null && terms.length() > 0) {
                sb.append("## ").append(H.terms).append("\n")
                for (i in 0 until terms.length()) {
                    val z = terms.optJSONObject(i) ?: continue
                    sb.append("- **").append(z.optString("w")).append("** — ").append(z.optString("m")).append("\n")
                }
                sb.append("\n")
            }
        } else {
            sb.append(title).append("\n").append("=".repeat(minOf(maxOf(title.length, 3), 40))).append("\n").append(meta).append("\n\n")
            if (pars.isNotEmpty()) { sb.append(H.sum.uppercase()).append("\n"); pars.forEach { sb.append(it).append("\n\n") } }
            if (pts != null && pts.length() > 0) {
                sb.append(H.pts.uppercase()).append("\n")
                for (i in 0 until pts.length()) sb.append("  * ").append(pts.optString(i)).append("\n")
                sb.append("\n")
            }
            if (terms != null && terms.length() > 0) {
                sb.append(H.terms.uppercase()).append("\n")
                for (i in 0 until terms.length()) {
                    val z = terms.optJSONObject(i) ?: continue
                    sb.append("  * ").append(z.optString("w"))
                    if (z.optString("m").isNotBlank()) sb.append(" — ").append(z.optString("m"))
                    sb.append("\n")
                }
            }
        }
        if (x.optString("url").isNotBlank()) sb.append("\n").append(H.src).append(": ").append(x.optString("url"))
        LvCard(modifier = modifier.fillMaxWidth(), padding = 16.dp) {
            BasicText(sb.toString().trim(), style = LvType.small.copy(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, color = c.ink, lineHeight = 19.sp))
        }
        return
    }

    val web = chosen == "Article"
    LvCard(modifier = modifier.fillMaxWidth(), padding = 18.dp) {
        if (web) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(percent = 50)).background(Color(0xFFE5484D)))
                Spacer(Modifier.size(5.dp))
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(percent = 50)).background(Color(0xFFF2B705)))
                Spacer(Modifier.size(5.dp))
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(percent = 50)).background(Color(0xFF2E9E5B)))
                BasicText("  notes.html", style = LvType.small.copy(fontSize = 10.sp, color = c.grey))
            }
        }
        BasicText(title, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = if (web) 22.sp else 17.sp, color = c.ink))
        BasicText(meta, style = LvType.small.copy(fontSize = 11.sp, color = c.grey), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))

        if (pars.isNotEmpty()) {
            Head(H.sum)
            pars.forEach { p -> BasicText(p, style = LvType.body.copy(fontSize = 15.sp, color = c.ink, lineHeight = 23.sp), modifier = Modifier.padding(bottom = 10.dp)) }
        }
        if (pts != null && pts.length() > 0) {
            Head(H.pts)
            for (i in 0 until pts.length()) {
                Row(Modifier.padding(bottom = 6.dp)) {
                    BasicText("•  ", style = LvType.body.copy(fontSize = 15.sp, color = c.ink))
                    BasicText(pts.optString(i), style = LvType.body.copy(fontSize = 15.sp, color = c.ink, lineHeight = 22.sp))
                }
            }
        }
        if (sections != null && sections.length() > 0) {
            Head(x.optString("sh").ifBlank { H.sum })
            for (i in 0 until sections.length()) {
                val z = sections.optJSONObject(i) ?: continue
                if (z.optString("h").isNotBlank()) {
                    BasicText(z.optString("h"), style = LvType.strong.copy(fontSize = 15.sp, color = c.ink), modifier = Modifier.padding(top = 4.dp, bottom = 3.dp))
                }
                z.optString("p").split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotBlank() }.forEach { p ->
                    BasicText(p, style = LvType.body.copy(fontSize = 15.sp, color = c.ink, lineHeight = 23.sp), modifier = Modifier.padding(bottom = 8.dp))
                }
            }
        }
        if (terms != null && terms.length() > 0) {
            Head(H.terms)
            for (i in 0 until terms.length()) {
                val z = terms.optJSONObject(i) ?: continue
                BasicText(
                    z.optString("w") + (if (z.optString("m").isNotBlank()) " — " + z.optString("m") else ""),
                    style = LvType.body.copy(fontSize = 15.sp, color = c.ink, lineHeight = 22.sp),
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
        }
        if (todo != null && todo.length() > 0) {
            Head(x.optString("th").ifBlank { H.pts })
            for (i in 0 until todo.length()) {
                BasicText("☐  " + todo.optString(i), style = LvType.body.copy(fontSize = 15.sp, color = c.ink), modifier = Modifier.padding(bottom = 5.dp))
            }
        }
        if (x.optString("url").isNotBlank()) {
            BasicText("${H.src}: ${x.optString("url")}", style = LvType.small.copy(fontSize = 11.sp, color = c.grey), modifier = Modifier.padding(top = 12.dp))
        }
        BasicText(
            "LearnVault · ${H.page} 1 ${H.of} 1",
            style = LvType.small.copy(fontSize = 10.sp, color = c.grey),
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

@Composable
private fun Head(text: String) {
    BasicText(
        text,
        style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = LvTheme.colors.ink),
        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
    )
}

@Composable
private fun TranscriptCard(x: JSONObject, onOpen: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val tx = x.optString("tx").trim()
    var busy by remember(x.optString("id")) { mutableStateOf(false) }
    if (tx.length >= 20) {
        LvCard(modifier = Modifier.fillMaxWidth().padding(top = 18.dp), padding = 14.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Transcript", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                BasicText("${tx.split(Regex("\\s+")).size} words", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
            }
            val how = when {
                x.optInt("aud", 0) == 1 -> "The words your phone heard, turned into text on the phone. It may have mistakes."
                x.optString("src") == "transcript" -> "The video’s own captions."
                else -> ""
            }
            if (how.isNotBlank()) BasicText(how, style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 18.sp), modifier = Modifier.padding(top = 4.dp))
            LvPill("Open transcript", onOpen, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
    } else {
        LvCard(modifier = Modifier.fillMaxWidth().padding(top = 18.dp), padding = 14.dp) {
            BasicText("Transcript", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
            val yt = x.optString("platform").contains("YouTube", ignoreCase = true) && x.optString("url").isNotBlank()
            val why = when {
                x.optInt("rl", 0) == 1 -> "Reels do not keep a transcript unless your phone heard the sound."
                yt -> "The captions were not saved for this video."
                else -> "No words were saved for this item. They are saved when your phone hears the audio, or when the link has captions."
            }
            BasicText(why, style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 18.sp), modifier = Modifier.padding(top = 4.dp))
            if (yt) {
                LvChip(if (busy) "Getting it…" else "Get transcript", onClick = {
                    if (busy) return@LvChip
                    busy = true
                    val id = x.optString("id")
                    Thread {
                        val r = try { Ai.youtubeText(x.optString("url")) } catch (e: Exception) { null }
                        val ok = r != null && r.first == "transcript" && r.second.length >= 20
                        if (ok) ItemsRepo.update(id, JSONObject().put("tx", r!!.second.take(24000)))
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            busy = false
                            toast(ctx, if (ok) "Transcript saved" else "No captions found for this video")
                        }
                    }.start()
                }, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun PdfCard(ctx: Context, x: JSONObject, fmt: String, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    var busy by remember { mutableStateOf(false) }
    LvCard(modifier = Modifier.fillMaxWidth().padding(top = 22.dp), padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(width = 44.dp, height = 52.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFE5484D)),
                contentAlignment = Alignment.Center
            ) {
                BasicText(fmt, style = LvType.strong.copy(fontSize = 11.sp, color = Color.White))
            }
            Column(Modifier.weight(1f)) {
                BasicText("Get a $fmt of this note", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = c.ink))
                BasicText(x.optString("title"), style = LvType.small.copy(fontSize = 12.sp, color = c.grey), maxLines = 1)
            }
        }
        BasicText(
            "A clean file with the summary, key points and words to know. Tap the button and it opens right here in LearnVault. Share it from there.",
            style = LvType.small.copy(fontSize = 12.sp, color = c.grey, lineHeight = 17.sp),
            modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)
        )
        LvPill(if (busy) "Making…" else "Make $fmt and open", {
            if (busy) return@LvPill
            busy = true
            val doc = ExportDocs.build(Repo.state.value, listOf(x), emptyList(), x.optString("title").ifBlank { "LearnVault" })
            if (doc == null) { busy = false; toast(ctx, "This note is not ready for a file yet"); return@LvPill }
            val code = when (fmt) { "Article" -> "html"; "Markdown" -> "md"; "Plain text" -> "txt"; else -> "pdf" }
            Thread {
                try {
                    val out = Exporter.export(ctx.applicationContext, code, doc)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        busy = false
                        if (code == "pdf") {
                            PdfFile.openFile(ctx.applicationContext, out.file, out.file.name)
                            onPage("pdf")
                        } else {
                            try { ctx.startActivity(Intent.createChooser(out.share, "LearnVault").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { }
                            toast(ctx, out.msg)
                        }
                    }
                } catch (e: Throwable) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post { busy = false; toast(ctx, "Could not make the file") }
                }
            }.start()
        }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun FolderHelp() {
    val c = LvTheme.colors
    LvCard(modifier = Modifier.fillMaxWidth().padding(top = 22.dp), padding = 14.dp) {
        BasicText("Keep it organised", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = c.ink), modifier = Modifier.padding(bottom = 8.dp))
        listOf(
            "folder" to "Folder is the subject of this note, like Polity or Python. Notes in one folder stay together under Topics, and a Report can be made for one folder.",
            "tag" to "Tags are small words like exam or important. Type one in Search and every note with it shows up."
        ).forEach { (icon, text) ->
            Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(c.chip),
                    contentAlignment = Alignment.Center
                ) { app.learnvault.ui.icons.LvIcon(icon, size = 16.dp, tint = c.sky) }
                BasicText(text, style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 18.sp))
            }
        }
    }
}

@Composable
private fun ActionChip(text: String, color: Color, onClick: () -> Unit) {
    val c = LvTheme.colors
    Box(
        Modifier.lvClick(onClick = onClick).height(38.dp)
            .background(c.chip, RoundedCornerShape(percent = 50))
            .border(1.dp, c.line, RoundedCornerShape(percent = 50))
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = LvType.label.copy(fontSize = 13.sp, color = color))
    }
}

@Composable
fun TranscriptScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    val x = remember(items) { items.firstOrNull { it.optString("id") == ScreenState.curId } }
    val tx = x?.optString("tx")?.trim() ?: ""
    val fmt = state.cfgString("fmt", "PDF")
    LvScreen {
        LvTopBar("Transcript", onBack = onBack, serif = true, titleSize = 28)
        if (x == null || tx.isBlank()) {
            BasicText("No transcript here.", style = LvType.small.copy(color = LvTheme.colors.grey))
            return@LvScreen
        }
        BasicText(
            x.optString("title").ifBlank { x.optString("platform") },
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 21.sp, color = LvTheme.colors.ink, lineHeight = 28.sp)
        )
        BasicText(
            "${tx.split(Regex("\\s+")).size} words" + (if (x.optInt("aud", 0) == 1) " · heard by your phone" else if (x.optString("src") == "transcript") " · video captions" else ""),
            style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey),
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 14.dp)) {
            LvChip("Copy", onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("Transcript", tx))
                toast(ctx, "Copied")
            })
            LvChip("Save as $fmt", onClick = {
                val doc = JSONObject().put("title", x.optString("title").ifBlank { "Transcript" })
                val blocks = JSONArray()
                transcriptParagraphs(tx).forEach { blocks.put(JSONObject().put("t", "p").put("s", it)) }
                doc.put("blocks", blocks)
                val code = when (fmt) { "Article" -> "html"; "Markdown" -> "md"; "Plain text" -> "txt"; else -> "pdf" }
                Thread {
                    try {
                        val out = Exporter.export(ctx.applicationContext, code, doc)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            if (code == "pdf") {
                                PdfFile.openFile(ctx.applicationContext, out.file, out.file.name)
                                onPage("pdf")
                            } else { try { ctx.startActivity(Intent.createChooser(out.share, "LearnVault").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }
                            toast(ctx, out.msg)
                        }
                    } catch (e: Throwable) { android.os.Handler(android.os.Looper.getMainLooper()).post { toast(ctx, "Could not save") } }
                }.start()
            })
        }
        transcriptParagraphs(tx).forEach { p ->
            BasicText(p, style = LvType.body.copy(fontSize = 15.5.sp, color = LvTheme.colors.ink, lineHeight = 28.sp), modifier = Modifier.padding(bottom = 14.dp))
        }
    }
}

private fun transcriptParagraphs(tx: String): List<String> {
    val s = tx.replace(Regex("\\s+"), " ").trim()
    if (s.isEmpty()) return emptyList()
    val parts = s.split(Regex("(?<=[.!?।])\\s+"))
    val chunks = ArrayList<String>()
    var cur = StringBuilder()
    parts.forEach { p ->
        if (cur.isNotEmpty()) cur.append(' ')
        cur.append(p)
        if (cur.length >= 320) { chunks.add(cur.toString()); cur = StringBuilder() }
    }
    if (cur.isNotEmpty()) chunks.add(cur.toString())
    val out = ArrayList<String>()
    chunks.forEach { p ->
        if (p.length <= 700) out.add(p)
        else {
            val w = p.split(" ")
            var i = 0
            while (i < w.size) { out.add(w.subList(i, minOf(i + 55, w.size)).joinToString(" ")); i += 55 }
        }
    }
    return out
}

private fun hasKey(ctx: Context): Boolean = try { app.learnvault.Store(ctx).key.isNotBlank() } catch (e: Throwable) { false }
