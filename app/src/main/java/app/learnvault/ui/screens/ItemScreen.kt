package app.learnvault.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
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

    var editBusy by remember(id) { mutableStateOf(false) }
    var undo by remember(id) { mutableStateOf<JSONObject?>(null) }
    var langAsk by remember(id) { mutableStateOf(false) }
    var remAsk by remember(id) { mutableStateOf(false) }
    var changeAsk by remember(id) { mutableStateOf(false) }
    var changeText by remember(id) { mutableStateOf("") }
    var quizBusy by remember(id) { mutableStateOf(false) }

    /** Snapshot of the editable fields, the same keys HTML editRun() sends and Undo restores. */
    fun snap(): JSONObject = JSONObject()
        .put("title", item.optString("title"))
        .put("summary", item.optString("summary"))
        .put("points", item.optJSONArray("points") ?: JSONArray())
        .put("terms", item.optJSONArray("terms") ?: JSONArray())

    /** HTML editRun() for a video note: the AI rewrites title, summary, points and terms; Undo brings the old text back. */
    fun runEdit(instr: String) {
        if (editBusy) return
        val store = app.learnvault.Store(ctx)
        if (store.key.isBlank()) { toast(ctx, "Add your Gemini key in Settings first"); return }
        if (item.optString("summary").isBlank()) { toast(ctx, "This note is not written yet"); return }
        editBusy = true; toast(ctx, "Working on it…")
        val payload = snap()
        Thread {
            val r = try { Ai.editNote(store.key, store.lang, payload, instr) } catch (e: Throwable) { Ai.Result(null, "format") }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                editBusy = false
                val d = r.data
                if (d == null) {
                    toast(ctx, when (r.error) { "key" -> "Could not reach the server. Try again."; "network" -> "No internet. Try again."; else -> "Could not change it. Try again." })
                    return@post
                }
                val f = JSONObject()
                if (d.optString("title").isNotBlank()) f.put("title", d.optString("title").take(120))
                if (d.optString("summary").isNotBlank()) f.put("summary", d.optString("summary"))
                d.optJSONArray("points")?.let { a ->
                    val o = JSONArray(); for (i in 0 until a.length()) o.put(a.optString(i)); f.put("points", o)
                }
                d.optJSONArray("terms")?.let { a ->
                    val o = JSONArray()
                    for (i in 0 until a.length()) {
                        val z = a.optJSONObject(i) ?: continue
                        if (z.optString("w").isBlank()) continue
                        o.put(JSONObject().put("w", z.optString("w")).put("m", z.optString("m")))
                    }
                    f.put("terms", o)
                }
                if (f.length() == 0) { toast(ctx, "Could not read the change"); return@post }
                undo = payload
                ItemsRepo.update(id, f.put("edited", 1))
                toast(ctx, "Done \u00B7 tap Undo to go back")
            }
        }.start()
    }

    /** HTML eqz: make quiz questions from this note. */
    fun quizNow() {
        if (quizBusy) return
        val text = item.optString("title") + "\n\n" + item.optString("summary") + "\n\n" +
            (item.optJSONArray("points")?.let { a -> (0 until a.length()).joinToString("\n") { a.optString(it) } } ?: "")
        if (text.trim().length < 80) { toast(ctx, "This needs a longer note or a video note first"); return }
        quizBusy = true
        val t = item.optString("title").ifBlank { item.optString("platform") }
        val st = app.learnvault.data.AiJobs.quiz(ctx, id, t, text) { data, err ->
            quizBusy = false
            if (err != null || data == null) {
                toast(ctx, when (err) { "key" -> "Could not reach the server. Try again."; "network" -> "No internet. Try again."; else -> "Could not make the quiz. Try again." })
                return@quiz
            }
            var added = 0
            Repo.update { cur ->
                val (ns, n) = app.learnvault.data.QuizRepo.mergeQuiz(cur, id, t, "item", data)
                added = n
                ns
            }
            if (added > 0) { toast(ctx, "$added questions ready"); onPage("rev") }
            else toast(ctx, "No new questions came back. Try again.")
        }
        if (st != "ok") {
            quizBusy = false
            toast(ctx, if (st == "nokey") "Add your Gemini key in Settings first" else "Wi-Fi only is on. Connect to Wi-Fi first")
        }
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

        // HTML thumbHtml(x,true): the video / link picture on top of the note (16:9, rounded 18, 12 below). Reel screenshots live only in the app's private folder.
        run {
            val raw = item.optString("thumb")
            val model: Any? = when {
                raw.isBlank() -> null
                raw.contains("/shots/") -> java.io.File(app.learnvault.Shots.dir(ctx), raw.substringAfterLast('/').substringBefore('.') + ".jpg").takeIf { it.exists() }
                else -> raw
            }
            if (model != null) {
                Box(
                    Modifier.fillMaxWidth().padding(bottom = 12.dp).aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(18.dp)).background(LvTheme.colors.bar)
                ) {
                    coil.compose.AsyncImage(
                        model = coil.request.ImageRequest.Builder(ctx).data(model).crossfade(true).build(),
                        contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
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
            // HTML .edbar (index.html 2748): AI edit chips for a video note
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VoiceEditChip { runEdit(it) }
                LvChip("Shorter", onClick = { runEdit("Make it shorter and tighter") }, on = true)
                LvChip("Simpler", onClick = { runEdit("Explain it in simpler words") }, on = true)
                LvChip("More detail", onClick = { runEdit("Add more detail and one clear example") }, on = true)
                LvChip("Step by step", onClick = { runEdit("Turn the key points into a short step-by-step list") }, on = true)
                LvChip("Change language", onClick = { langAsk = true }, on = true)
                LvChip("Tell what to change\u2026", onClick = { changeAsk = true }, on = true)
                LvChip("Remind me", onClick = { remAsk = true }, on = true)
                if (undo != null) LvChip("Undo", onClick = {
                    undo?.let { u ->
                        ItemsRepo.update(id, JSONObject().put("title", u.optString("title")).put("summary", u.optString("summary"))
                            .put("points", u.optJSONArray("points") ?: JSONArray()).put("terms", u.optJSONArray("terms") ?: JSONArray()))
                        undo = null
                    }
                }, on = true)
                LvChip("Quiz me", onClick = { quizNow() }, on = true)
            }
            TrickCard(item)
            SkillCard(item)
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

    if (remAsk) RemindSheet(id, item.optString("title")) { remAsk = false }
    if (langAsk) {
        LvSheet({ langAsk = false }) {
            BasicText("Change language to\u2026", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
            Column(Modifier.padding(top = 10.dp).heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                LANGS.filter { it.first != "Auto" }.forEach { (code, label) ->
                    BasicText(label + (if (label != code) "  \u00B7  $code" else ""), modifier = Modifier.fillMaxWidth().lvClick {
                        langAsk = false; runEdit("Translate this note into $label and keep the meaning exactly.")
                    }.padding(vertical = 12.dp), style = LvType.body.copy(fontSize = 15.sp, color = LvTheme.colors.ink))
                }
            }
            LvPill("Cancel", { langAsk = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }
    if (changeAsk) {
        LvSheet({ changeAsk = false }) {
            BasicText("What should change?", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
            BasicText("Say it your way, in Hindi, Hinglish or English. For example: \u201Cisko 5 lines mein karo\u201D, \u201Cexamples add karo\u201D.",
                style = LvType.small.copy(fontSize = 13.5.sp, lineHeight = 20.sp, color = LvTheme.colors.grey), modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
            LvInput(changeText, { changeText = it.take(300) }, singleLine = false, maxLines = 4, minHeight = 80.dp)
            LvPill("Change it", {
                val t = changeText.trim()
                if (t.isNotEmpty()) { changeAsk = false; changeText = ""; runEdit(t) }
            }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            LvPill("Cancel", { changeAsk = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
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
internal fun DocView(x: JSONObject, lang: String, chosen: String, modifier: Modifier = Modifier) {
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
        TextFileView(sb.toString().trim(), chosen == "Markdown", modifier)
        return
    }

    val web = chosen == "Article"
    val paper = !web   // HTML .v3paper: white sheet with an orange bar on top
    val ink = if (web) Color(0xFF2A2622) else Color(0xFF1C1B1A)
    val grey = Color(0xFF6B6760)
    val fs = if (web) 12.5.sp else 11.5.sp
    val lh = if (web) 19.sp else 17.sp
    DocBox(modifier, web) {
        BasicText(title, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = if (web) 19.sp else 16.sp, color = ink))
        BasicText(meta, style = LvType.small.copy(fontSize = 11.sp, color = grey), modifier = Modifier.padding(top = 2.dp, bottom = 4.dp))

        if (pars.isNotEmpty()) {
            Head(H.sum, paper, web)
            pars.forEach { p -> BasicText(p, style = LvType.body.copy(fontSize = fs, color = ink, lineHeight = lh), modifier = Modifier.padding(bottom = 10.dp)) }
        }
        if (pts != null && pts.length() > 0) {
            Head(H.pts, paper, web)
            for (i in 0 until pts.length()) {
                Row(Modifier.padding(bottom = 6.dp)) {
                    BasicText("•  ", style = LvType.body.copy(fontSize = fs, color = ink))
                    BasicText(pts.optString(i), style = LvType.body.copy(fontSize = fs, color = ink, lineHeight = lh))
                }
            }
        }
        if (sections != null && sections.length() > 0) {
            Head(x.optString("sh").ifBlank { H.sum }, paper, web)
            for (i in 0 until sections.length()) {
                val z = sections.optJSONObject(i) ?: continue
                if (z.optString("h").isNotBlank()) {
                    BasicText(z.optString("h"), style = LvType.strong.copy(fontSize = fs, color = ink), modifier = Modifier.padding(top = 4.dp, bottom = 3.dp))
                }
                z.optString("p").split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotBlank() }.forEach { p ->
                    BasicText(p, style = LvType.body.copy(fontSize = fs, color = ink, lineHeight = lh), modifier = Modifier.padding(bottom = 8.dp))
                }
            }
        }
        if (terms != null && terms.length() > 0) {
            Head(H.terms, paper, web)
            for (i in 0 until terms.length()) {
                val z = terms.optJSONObject(i) ?: continue
                BasicText(
                    androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)) { append(z.optString("w")) }
                        if (z.optString("m").isNotBlank()) append(" — " + z.optString("m"))
                    },
                    style = LvType.body.copy(fontSize = fs, color = ink, lineHeight = lh),
                    modifier = Modifier.padding(bottom = 5.dp)
                )
            }
        }
        if (todo != null && todo.length() > 0) {
            Head(x.optString("th").ifBlank { H.pts }, paper, web)
            for (i in 0 until todo.length()) {
                BasicText("☐  " + todo.optString(i), style = LvType.body.copy(fontSize = fs, color = ink), modifier = Modifier.padding(bottom = 5.dp))
            }
        }
        if (x.optString("url").isNotBlank()) {
            BasicText("${H.src}: ${x.optString("url")}", style = LvType.small.copy(fontSize = if (paper) 10.5.sp else 11.sp, color = grey), modifier = Modifier.padding(top = 12.dp))
        }
        if (!web) {
            if (paper) Box(Modifier.padding(top = 16.dp).fillMaxWidth().height(1.dp).background(Color(0xFFDDDDDD)))
            BasicText(
                "LearnVault · ${H.page} 1 ${H.of} 1",
                style = LvType.small.copy(fontSize = 9.5.sp, color = Color(0xFF8A857D), textAlign = androidx.compose.ui.text.style.TextAlign.Center),
                modifier = Modifier.padding(top = if (paper) 6.dp else 12.dp).fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DocBox(modifier: Modifier, web: Boolean, content: @Composable () -> Unit) {
    if (web) {
        // HTML .v3web: a small browser window with a cream page
        val sh = RoundedCornerShape(12.dp)
        Column(modifier.fillMaxWidth().shadow(10.dp, sh, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000)).clip(sh).background(Color.White)) {
            Row(Modifier.fillMaxWidth().background(Color(0xFFECE8E3)).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                for (i in 0 until 3) { Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFC9C3BB))); Spacer(Modifier.width(5.dp)) }
                Spacer(Modifier.width(3.dp))
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Color.White).padding(horizontal = 10.dp, vertical = 2.dp)) {
                    BasicText("notes.html", style = LvType.small.copy(fontSize = 10.sp, color = Color(0xFF6B6760)), maxLines = 1)
                }
            }
            Column(Modifier.fillMaxWidth().background(Color(0xFFFBF5EC)).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 18.dp)) { content() }
        }
        return
    }
    val sh = RoundedCornerShape(6.dp)
    Box(modifier.fillMaxWidth().shadow(10.dp, sh, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000)).clip(sh).background(Color.White)) {
        Box(Modifier.fillMaxWidth().height(5.dp).background(Color(0xFFE8772E)))
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 14.dp)) { content() }
    }
}

@Composable
private fun Head(text: String, paper: Boolean = false, web: Boolean = false) {
    if (web) {
        BasicText(text, style = LvType.strong.copy(fontSize = 14.sp, color = Color(0xFFC25A14)), modifier = Modifier.padding(top = 12.dp, bottom = 3.dp))
        return
    }
    if (paper) {
        Column(Modifier.padding(top = 14.dp, bottom = 3.dp).fillMaxWidth()) {
            BasicText(text, style = LvType.strong.copy(fontSize = 12.5.sp, color = Color(0xFFC25A14)), modifier = Modifier.padding(bottom = 3.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFFEADFD6)))
        }
        Spacer(Modifier.height(3.dp))
        return
    }
    BasicText(
        text,
        style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = LvTheme.colors.ink),
        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp)
    )
}

/** Markdown: dark editor window. Plain text: white text file. Same text the export writes. */
@Composable
private fun TextFileView(text: String, markdown: Boolean, modifier: Modifier) {
    val sh = RoundedCornerShape(14.dp)
    val bg = if (markdown) Color(0xFF1E1E1E) else Color.White
    val fg = if (markdown) Color(0xFFE8E6E1) else Color(0xFF222222)
    val bar = if (markdown) Color(0xFF2A2A2A) else Color(0xFFF1EEEA)
    val dot = if (markdown) Color(0xFF5A5A5A) else Color(0xFFC9C3BB)
    var m = modifier.fillMaxWidth().shadow(10.dp, sh, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000)).clip(sh).background(bg)
    if (!markdown) m = m.border(1.dp, Color(0xFFDDDDDD), sh)
    Column(m) {
        Row(Modifier.fillMaxWidth().background(bar).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            for (i in 0 until 3) { Box(Modifier.size(8.dp).clip(CircleShape).background(dot)); Spacer(Modifier.width(5.dp)) }
            BasicText("  " + (if (markdown) "notes.md" else "notes.txt"), style = LvType.small.copy(fontSize = 10.sp, color = Color(0xFF9A958D)))
        }
        val ann = remember(text, markdown) { if (markdown) mdColored(text) else androidx.compose.ui.text.AnnotatedString(text) }
        androidx.compose.foundation.text.selection.SelectionContainer {
            BasicText(ann, style = LvType.small.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 18.sp, color = fg), modifier = Modifier.padding(14.dp).fillMaxWidth())
        }
    }
}

private fun mdColored(t: String): androidx.compose.ui.text.AnnotatedString {
    val orange = Color(0xFFFFA860)
    val dim = Color(0xFF8A857D)
    return androidx.compose.ui.text.buildAnnotatedString {
        val lines = t.split("\n")
        lines.forEachIndexed { li, line ->
            when {
                line.startsWith("#") -> withStyle(androidx.compose.ui.text.SpanStyle(color = orange, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)) { append(line) }
                line.length > 2 && line.startsWith("_") && line.endsWith("_") -> withStyle(androidx.compose.ui.text.SpanStyle(color = dim, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)) { append(line) }
                else -> {
                    var rest = line
                    if (rest.startsWith("- ")) { withStyle(androidx.compose.ui.text.SpanStyle(color = orange)) { append("- ") }; rest = rest.substring(2) }
                    var i = 0
                    while (i < rest.length) {
                        val a = rest.indexOf("**", i)
                        val b = if (a >= 0) rest.indexOf("**", a + 2) else -1
                        if (a < 0 || b < 0) { append(rest.substring(i)); break }
                        append(rest.substring(i, a))
                        withStyle(androidx.compose.ui.text.SpanStyle(color = dim)) { append("**") }
                        withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)) { append(rest.substring(a + 2, b)) }
                        withStyle(androidx.compose.ui.text.SpanStyle(color = dim)) { append("**") }
                        i = b + 2
                    }
                }
            }
            if (li < lines.size - 1) append("\n")
        }
    }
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
