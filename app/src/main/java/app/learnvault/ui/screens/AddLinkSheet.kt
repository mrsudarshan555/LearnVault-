package app.learnvault.ui.screens

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Ai
import app.learnvault.Exporter
import app.learnvault.Store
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
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import coil.compose.AsyncImage
import coil.request.ImageRequest
import org.json.JSONObject
import java.io.File

internal val LANGS = listOf(
    "Auto" to "Same as video", "English" to "English", "Hindi" to "हिन्दी", "Hinglish" to "Hinglish",
    "Arabic" to "العربية", "Assamese" to "অসমীয়া", "Bengali" to "বাংলা", "Chinese" to "中文",
    "Dutch" to "Nederlands", "Filipino" to "Filipino", "French" to "Français", "German" to "Deutsch",
    "Greek" to "Ελληνικά", "Gujarati" to "ગુજરાતી", "Hebrew" to "עברית", "Indonesian" to "Bahasa Indonesia",
    "Italian" to "Italiano", "Japanese" to "日本語", "Kannada" to "ಕನ್ನಡ", "Korean" to "한국어",
    "Malay" to "Bahasa Melayu", "Malayalam" to "മലയാളം", "Marathi" to "मराठी", "Nepali" to "नेपाली",
    "Odia" to "ଓଡ଼ିଆ", "Persian" to "فارسی", "Polish" to "Polski", "Portuguese" to "Português",
    "Punjabi" to "ਪੰਜਾਬੀ", "Russian" to "Русский", "Spanish" to "Español", "Swahili" to "Kiswahili",
    "Swedish" to "Svenska", "Tamil" to "தமிழ்", "Telugu" to "తెలుగు", "Thai" to "ไทย",
    "Turkish" to "Türkçe", "Ukrainian" to "Українська", "Urdu" to "اردو", "Vietnamese" to "Tiếng Việt"
)

@Composable
fun AddLinkSheet(
    mode: String,
    initial: LinkFlow.Peek?,
    onDismiss: () -> Unit,
    onSettings: () -> Unit,
    onAdded: (String) -> Unit,
    onOpen: () -> Unit,
    onPdf: () -> Unit = {}
) {
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    var pk by remember { mutableStateOf(initial) }
    var text by remember { mutableStateOf(initial?.text ?: "") }
    var chosen by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var thumb by remember { mutableStateOf(initial?.thumb ?: "") }
    var channel by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (pk == null) {
            val p = LinkFlow.peekClipboard(ctx)
            if (p.ok) { pk = p; text = p.text } else toast(ctx, if (p.err == "empty") "Copy a video link first" else "No video link found")
        }
    }

    LaunchedEffect(pk?.url ?: "", text) {
        val url = pk?.url ?: ""
        if (url.isBlank()) return@LaunchedEffect
        if (title.isNotBlank() && thumb.isNotBlank()) return@LaunchedEffect
        Thread {
            if (pk?.platform == "YouTube") {
                Ai.youtubeInfo(url)?.let { (t, c) ->
                    main {
                        if (t.isNotBlank()) title = t
                        if (c.isNotBlank()) channel = c
                    }
                }
            }
            Ai.ogInfo(url)?.let { (img, t) ->
                main {
                    if (thumb.isBlank() && img.isNotBlank()) thumb = img
                    if (title.isBlank() && t.isNotBlank()) title = t.take(120)
                }
            }
        }.start()
    }

    fun makePdfFor(id: String) {
        toast(ctx, "Making your PDF…")
        PdfFor.wait(listOf(id), ctx, onPdf)
        onDismiss()
    }

    fun add(wantPdf: Boolean) {
        if (busy) return
        val p = pk
        if (p == null) {
            val np = LinkFlow.describe(ctx, text)
            if (!np.ok) { toast(ctx, "No video link found"); return }
            pk = np
            return
        }
        if (p.dup && !wantPdf) { onDismiss(); return }
        busy = true
        val lg = chosen ?: ""
        val r = LinkFlow.add(ctx, p.text, lg)
        busy = false
        when (r.r) {
            "bad" -> { toast(ctx, "No video link found"); return }
            "chat" -> {
                toast(ctx, "A shared chat link has no text we can read. Copy the chat text and use Paste text, or share a screenshot.")
                return
            }
            "dup" -> {
                if (!wantPdf) { onDismiss(); return }
                makePdfFor(r.id)
                return
            }
            "ok" -> {
                val hasKey = Store(ctx).key.isNotBlank()
                if (r.ids.size > 1) {
                    toast(ctx, "Counted ${r.n} ✓ " + if (hasKey) "Writing your notes one by one" else "Add your Gemini key in Settings to get notes")
                    if (wantPdf) {
                        if (!hasKey) { onDismiss(); return }
                        PdfFor.wait(r.ids, ctx, onPdf)
                    }
                    onDismiss()
                    return
                }
                if (wantPdf) {
                    if (!hasKey) {
                        toast(ctx, "Counted ✓ Add your Gemini key in Settings, then try PDF again")
                        onDismiss()
                        return
                    }
                    makePdfFor(r.id)
                    return
                }
                toast(ctx, if (hasKey) "Counted ✓ Writing your note" else "Counted ✓ Add your Gemini key in Settings to get notes")
                if (hasKey) onAdded(r.id) else onDismiss()
            }
        }
    }

    val c = LvTheme.colors
    LvSheet(onDismiss) {
        if (pk == null) {
            BasicText("Add a link", style = LvType.strong.copy(fontFamily = app.learnvault.ui.theme.LvFonts.serif, fontSize = 24.sp, color = c.ink))
            BasicText(
                "Paste a YouTube, Instagram, Facebook or TikTok video link.",
                style = LvType.small.copy(color = c.grey, lineHeight = 19.sp),
                modifier = Modifier.padding(top = 8.dp)
            )
            LvInput(text, { text = it }, placeholder = "Paste a video link…", minHeight = 88.dp, singleLine = false)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LvChip("Paste", onClick = {
                    text = LinkFlow.clipboardText(ctx)
                    val p = LinkFlow.describe(ctx, text)
                    if (p.ok) { pk = p } else toast(ctx, "No video link found")
                })
                LvChip("Preview", onClick = {
                    val p = LinkFlow.describe(ctx, text)
                    if (p.ok) {
                        pk = p
                        title = p.title
                        thumb = p.thumb
                    } else toast(ctx, if (text.isBlank()) "Copy a video link first" else "No video link found")
                })
            }
            LvPill("Cancel", onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 14.dp), secondary = true)
            return@LvSheet
        }

        BasicText(pk!!.platform + " · " + kindText(pk!!.kind), style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
        LvCard(modifier = Modifier.padding(top = 8.dp), padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.width(96.dp).height(72.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFEDE7E0), Color(0xFFDED6CC)))),
                    contentAlignment = Alignment.Center
                ) {
                    LvIcon("vid", size = 30.dp, tint = c.grey)
                    if (thumb.isNotBlank()) {
                        AsyncImage(
                            model = ImageRequest.Builder(ctx).data(thumb).crossfade(true).build(),
                            contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(72.dp)
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    BasicText(
                        title.ifBlank { pk!!.title },
                        style = LvType.strong.copy(fontSize = 15.sp, color = c.ink, lineHeight = 20.sp),
                        maxLines = 3
                    )
                    BasicText(
                        listOf(pk!!.platform, channel.ifBlank { pk!!.channel }).filter { it.isNotBlank() }.joinToString(" · "),
                        style = LvType.small.copy(fontSize = 12.sp, color = c.grey),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                LvCircleButton("x", onDismiss, size = 30.dp, border = false, bg = Color.Transparent, tint = c.grey)
            }
        }
        if (pk!!.dup && pk!!.n <= 1) {
            BasicText(
                "This link is already counted today.",
                style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey),
                modifier = Modifier.padding(top = 12.dp, start = 4.dp)
            )
        }
        if (pk!!.n > 1) {
            BasicText(
                "+" + (pk!!.n - 1) + " more links found. All " + pk!!.n + " will be counted and each gets its own note.",
                style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey),
                modifier = Modifier.padding(top = 12.dp, start = 4.dp)
            )
        }

        BasicText(
            "Notes language",
            style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey),
            modifier = Modifier.padding(top = 12.dp, start = 4.dp, bottom = 6.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LANGS.forEach { (name, label) ->
                LvChip(label, onClick = { chosen = name }, on = (chosen ?: state.lang) == name)
            }
        }

        if (mode == "ai") {
            BasicText(
                "What should I make?",
                style = LvType.strong.copy(fontFamily = app.learnvault.ui.theme.LvFonts.serif, fontSize = 20.sp, color = c.ink),
                modifier = Modifier.padding(top = 14.dp, start = 4.dp, bottom = 10.dp)
            )
            LvPill(if (pk!!.dup) "Close" else "Notes", { add(false) }, modifier = Modifier.fillMaxWidth(), enabled = !busy)
            LvPill("PDF · " + state.cfgString("fmt", "PDF"), { add(true) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true, enabled = !busy)
        } else if (mode == "pdf") {
            LvPill("Make PDF · " + state.cfgString("fmt", "PDF"), { add(true) }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp), enabled = !busy)
            LvPill(if (pk!!.dup) "Close" else "Only count it", { add(false) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true, enabled = !busy)
        } else {
            LvPill(if (pk!!.dup) "Close" else "Get notes", { add(false) }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp), enabled = !busy)
            LvPill("Make PDF instead", { add(true) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true, enabled = !busy)
        }
        BasicText(
            "Cancel",
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp).lvClick(onClick = onDismiss),
            style = LvType.small.copy(fontSize = 13.sp, color = c.grey)
        )
    }
}

private fun kindText(k: Int) = when (k) {
    1 -> "Reel"
    2 -> "Short"
    else -> "Video"
}

private fun main(f: () -> Unit) {
    Handler(Looper.getMainLooper()).post(f)
}

/** Wait for the note to be written, then make the PDF and open it in the native viewer. */
private object PdfFor {
    fun wait(ids: List<String>, ctx: Context, onPdf: () -> Unit) {
        Thread {
            var ready: JSONObject? = null
            for (id in ids) {
                var tries = 0
                while (tries < 100) {
                    val x = ItemsRepo.get(id)
                    if (x == null) break
                    if (x.optString("summary").isNotBlank()) { ready = x; break }
                    if (x.optInt("aiErr") == 1) break
                    Thread.sleep(1200)
                    tries++
                }
                if (ready != null) break
            }
            val x = ready
            if (x == null) {
                main { toast(ctx, "Could not write the note, so no PDF. Try “Write summary again”.") }
                return@Thread
            }
            try {
                val doc = ExportDocs.buildOne(Repo.state.value, x)
                if (doc == null) { main { toast(ctx, "Could not make the PDF") }; return@Thread }
                val res = Exporter.export(ctx.applicationContext, "pdf", doc)
                PdfFile.openFile(ctx.applicationContext, res.file, res.file.name)
                main {
                    toast(ctx, res.msg)
                    onPdf()
                }
            } catch (e: Throwable) {
                main { toast(ctx, "Could not make the PDF") }
            }
        }.start()
    }
}
