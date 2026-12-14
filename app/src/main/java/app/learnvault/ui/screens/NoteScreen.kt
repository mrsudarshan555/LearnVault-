package app.learnvault.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.learnvault.ui.components.lvClick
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Exporter
import app.learnvault.data.AiJobs
import app.learnvault.data.ExportDocs
import app.learnvault.data.NotesRepo
import app.learnvault.data.PdfFile
import app.learnvault.data.Repo
import app.learnvault.data.Tags
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvEmpty
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvLabel
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.human
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONObject

@Composable
fun NoteScreen(onBack: () -> Unit, onPage: (String) -> Unit, onRevise: () -> Unit) {
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    val id = ScreenState.noteId
    val existing = remember(state.notes, id) { if (id == null) null else NotesRepo.noteById(state.notes, id) }
    var title by remember(id) { mutableStateOf(existing?.optString("title") ?: "") }
    var body by remember(id) { mutableStateOf(existing?.optString("body") ?: "") }
    var folder by remember(id) { mutableStateOf(existing?.optString("folder") ?: "") }
    var tags by remember(id) { mutableStateOf(NotesRepo.tagsOf(existing).joinToString(", ")) }
    var deleteAsk by remember(id) { mutableStateOf(false) }
    val fmt = state.cfgString("fmt", "PDF")
    var editBusy by remember(id) { mutableStateOf(false) }
    var undo by remember(id) { mutableStateOf<Pair<String, String>?>(null) }
    var langAsk by remember(id) { mutableStateOf(false) }
    var remAsk by remember(id) { mutableStateOf(false) }
    var changeAsk by remember(id) { mutableStateOf(false) }
    var changeText by remember(id) { mutableStateOf("") }

    /** HTML editRun(): the AI rewrites the note by an instruction; Undo brings the old text back. */
    fun runEdit(instr: String) {
        if (editBusy) return
        val store = app.learnvault.Store(ctx)
        if (store.key.isBlank()) { toast(ctx, "Add your Gemini key in Settings first"); return }
        val nid = id ?: return
        editBusy = true; toast(ctx, "Working on it…")
        val payload = JSONObject().put("title", title).put("body", body)
        val prev = title to body
        Thread {
            val r = try { app.learnvault.Ai.editNote(store.key, store.lang, payload, instr) } catch (e: Throwable) { app.learnvault.Ai.Result(null, "format") }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                editBusy = false
                val d = r.data
                if (d == null) {
                    toast(ctx, when (r.error) { "key" -> "Could not reach the server. Try again."; "network" -> "No internet. Try again."; else -> "Could not change it. Try again." })
                } else if (d.optString("title").isBlank() && d.optString("body").isBlank()) {
                    toast(ctx, "Could not read the change")
                } else {
                    undo = prev
                    if (d.optString("title").isNotBlank()) title = d.optString("title").take(120)
                    if (d.optString("body").isNotBlank()) body = d.optString("body")
                    val t2 = title.trim().ifBlank { "Untitled note" }; val b2 = body.trim()
                    Repo.update { st -> NotesRepo.saveNote(st, nid, t2, b2, folder.trim().take(40), NotesRepo.parseTags(tags)) }
                    toast(ctx, "Done \u00B7 tap Undo to go back")
                }
            }
        }.start()
    }

    fun save() {
        val bodyTrim = body.trim()
        if (bodyTrim.isEmpty()) { toast(ctx, "Write something first"); return }
        val t = title.trim().ifBlank { "Untitled note" }.take(120)
        val parsed = NotesRepo.parseTags(tags)
        val finalTags = if (parsed.isEmpty()) Tags.autoTags(t + " " + bodyTrim, state.goal) else parsed
        Repo.update { st -> NotesRepo.saveNote(st, id, t, bodyTrim, folder.trim().take(40), finalTags) }
        toast(ctx, "Note saved")
        onBack()
    }

    fun reviseNow() {
        val nid = id ?: return
        val bodyTrim = body.trim()
        if (bodyTrim.length < 80) { toast(ctx, "This needs a longer note or a video note first"); return }
        val t = title.trim().ifBlank { "Untitled note" }
        val text = t + "\n\n" + bodyTrim
        val st = AiJobs.quiz(ctx, nid, t, text) { data, err ->
            if (err != null || data == null) {
                toast(ctx, when (err) { "key" -> "Could not reach the server. Try again."; "network" -> "No internet. Try again."; else -> "Could not make the quiz. Try again." })
                return@quiz
            }
            var added = 0
            Repo.update { cur ->
                val (ns, n) = app.learnvault.data.QuizRepo.mergeQuiz(cur, nid, t, "note", data)
                added = n
                ns
            }
            if (added > 0) { toast(ctx, "$added questions ready"); onRevise() }
            else toast(ctx, "No new questions came back. Try again.")
        }
        if (st == "ok") toast(ctx, "Making questions for today’s revision") else toast(ctx, if (st == "nokey") "Add your Gemini key in Settings first" else "Wi-Fi only is on. Connect to Wi-Fi first")
    }

    LvScreen {
        LvTopBar("Note", onBack = onBack, serif = true, titleSize = 28, actions = {
            if (existing != null) LvCircleButton("share", { noteExport(ctx, state, existing, fmt, onPage) }, description = "Export")
        })
        BasicText(
            if (existing != null) human(existing.optLong("t", 0L)) else "New note",
            style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey),
            modifier = Modifier.padding(bottom = 8.dp)
        )
        LvInput(title.take(120), { title = it }, placeholder = "Title")
        LvInput(body, { body = it }, placeholder = "Write your note…", singleLine = false, maxLines = 200, minHeight = 200.dp, modifier = Modifier.padding(top = 12.dp))

        if (existing != null) {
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
                    undo?.let { (t0, b0) ->
                        title = t0; body = b0; undo = null
                        Repo.update { st -> NotesRepo.saveNote(st, id, t0.trim().ifBlank { "Untitled note" }, b0.trim(), folder.trim().take(40), NotesRepo.parseTags(tags)) }
                    }
                }, on = true)
            }
            NotePdfCard(ctx, state, existing, fmt, onPage)
        }

        LvCard(modifier = Modifier.fillMaxWidth().padding(top = 22.dp), padding = 14.dp) {
            BasicText("Keep it organised", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = LvTheme.colors.ink), modifier = Modifier.padding(bottom = 8.dp))
            listOf(
                "folder" to "Folder is the subject of this note, like Polity or Python. Notes in one folder stay together under Topics, and a Report can be made for one folder.",
                "tag" to "Tags are small words like exam or important. Type one in Search and every note with it shows up."
            ).forEach { (icon, text) ->
                Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(LvTheme.colors.chip), contentAlignment = Alignment.Center) {
                        app.learnvault.ui.icons.LvIcon(icon, size = 16.dp, tint = LvTheme.colors.sky)
                    }
                    BasicText(text, style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey, lineHeight = 18.sp))
                }
            }
        }
        LvLabel("Folder")
        LvInput(folder.take(40), { folder = it }, placeholder = "e.g. Polity")
        LvLabel("Tags (separate with commas)")
        LvInput(tags, { tags = it }, placeholder = "e.g. exam, important")

        if (existing != null) {
            LvChip("Revise this note today", onClick = { reviseNow() }, modifier = Modifier.padding(top = 12.dp))
        }
        LvPill("Save note", { save() }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))

        if (existing != null) {
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LvChip(if (existing.optBoolean("fav")) "★ Favourite" else "☆ Favourite", onClick = {
                    Repo.update { st -> NotesRepo.toggleNoteFlag(st, id ?: "", "fav") }
                }, on = existing.optBoolean("fav"))
                LvChip(if (existing.optBoolean("pinned")) "Pinned" else "Pin", onClick = {
                    Repo.update { st -> NotesRepo.toggleNoteFlag(st, id ?: "", "pinned") }
                }, on = existing.optBoolean("pinned"))
                LvChip("Delete", onClick = { deleteAsk = true }, textColor = Color(0xFFE5484D))
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (remAsk && id != null) RemindSheet(id, title) { remAsk = false }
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
    if (deleteAsk) {
        LvSheet({ deleteAsk = false }) {
            BasicText("Delete this note?", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
            BasicText("It will be removed from your notes.", style = LvType.small.copy(color = LvTheme.colors.grey), modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
            LvPill("Delete", {
                Repo.update { st -> NotesRepo.deleteNote(st, id ?: "") }
                deleteAsk = false
                onBack()
            }, modifier = Modifier.fillMaxWidth())
            LvPill("Cancel", { deleteAsk = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }
}

@Composable
private fun NotePdfCard(ctx: Context, state: app.learnvault.data.LvState, n: JSONObject, fmt: String, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    var busy by remember { mutableStateOf(false) }
    LvCard(modifier = Modifier.fillMaxWidth().padding(top = 22.dp), padding = 14.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(width = 44.dp, height = 52.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFE5484D)), contentAlignment = Alignment.Center) {
                BasicText(fmt, style = LvType.strong.copy(fontSize = 11.sp, color = Color.White))
            }
            Column(Modifier.weight(1f)) {
                BasicText("Get a $fmt of this note", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = c.ink))
                BasicText(n.optString("title"), style = LvType.small.copy(fontSize = 12.sp, color = c.grey), maxLines = 1)
            }
        }
        BasicText(
            "A clean file of this note. Tap the button and it opens right here in LearnVault. Share it from there.",
            style = LvType.small.copy(fontSize = 12.sp, color = c.grey, lineHeight = 17.sp),
            modifier = Modifier.padding(top = 10.dp, bottom = 12.dp)
        )
        LvPill(if (busy) "Making…" else "Make $fmt and open", {
            if (busy) return@LvPill
            busy = true
            val doc = ExportDocs.build(state, emptyList(), listOf(n), n.optString("title").ifBlank { "LearnVault" })
            if (doc == null) { busy = false; toast(ctx, "Write the note first"); return@LvPill }
            val code = when (fmt) { "Article" -> "html"; "Markdown" -> "md"; "Plain text" -> "txt"; else -> "pdf" }
            Thread {
                try {
                    val out = Exporter.export(ctx.applicationContext, code, doc)
                    android.os.Handler(android.os.Looper.getMainLooper()).post {
                        busy = false
                        if (code == "pdf") { PdfFile.openFile(ctx.applicationContext, out.file, out.file.name); onPage("pdf") }
                        else { try { ctx.startActivity(Intent.createChooser(out.share, "LearnVault").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }
                        toast(ctx, out.msg)
                    }
                } catch (e: Throwable) {
                    android.os.Handler(android.os.Looper.getMainLooper()).post { busy = false; toast(ctx, "Could not make the file") }
                }
            }.start()
        }, modifier = Modifier.fillMaxWidth())
    }
}

private fun noteExport(ctx: Context, state: app.learnvault.data.LvState, n: JSONObject, fmt: String, onPage: (String) -> Unit) {
    val doc = ExportDocs.build(state, emptyList(), listOf(n), n.optString("title").ifBlank { "LearnVault" }) ?: return
    val code = when (fmt) { "Article" -> "html"; "Markdown" -> "md"; "Plain text" -> "txt"; else -> "pdf" }
    Thread {
        try {
            val out = Exporter.export(ctx.applicationContext, code, doc)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (code == "pdf") { PdfFile.openFile(ctx.applicationContext, out.file, out.file.name); onPage("pdf") }
                else { try { ctx.startActivity(Intent.createChooser(out.share, "LearnVault").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }
                toast(ctx, out.msg)
            }
        } catch (e: Throwable) { }
    }.start()
}
