package app.learnvault.ui.screens

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height as hgt
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import app.learnvault.Ai
import app.learnvault.Store
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.data.NotesRepo
import app.learnvault.data.Repo
import app.learnvault.data.Tags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.PdfFile
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.theme.LvTheme
import androidx.compose.ui.text.font.FontWeight
import app.learnvault.ui.theme.LvType

private fun pdErr(e: String): String = when {
    e == "key" || e == "nokey" -> "Add your Gemini key in Settings first"
    e == "rate" -> "Gemini is busy. Try again in a minute."
    e == "wifi" -> "Connect to the internet first"
    else -> "Could not read this PDF. Try again."
}

private fun netOk(ctx: Context): Boolean {
    val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
    val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
    if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return false
    return !Store(ctx).wifiOnly || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
}

/** .chip.dk with a 15px icon: the "Summarise it" / "Save as a note" buttons */
@Composable
private fun IconChip(icon: String, text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Row(
        Modifier.hgt(34.dp).shadow(4.dp, shape, ambientColor = Color(0x0D000000), spotColor = Color(0x0D000000))
            .clip(shape).background(c.chip, shape).lvClick(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        LvIcon(icon, size = 15.dp, tint = c.ink)
        BasicText(text, style = LvType.label.copy(fontSize = 13.sp, color = c.ink), maxLines = 1)
    }
}

@Composable
fun PdfScreen(onBack: () -> Unit, onPage: (String) -> Unit = {}) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val v by PdfFile.version.collectAsState()
    val name = PdfFile.name
    val total = PdfFile.total
    val pages = remember(v) { PdfFile.pages }
    val error = PdfFile.error
    val msgs = remember { mutableStateListOf<Pair<String, String>>() }   // ("u"|"a", text)
    var q by remember { mutableStateOf("") }
    var asking by remember { mutableStateOf(false) }
    var noting by remember { mutableStateOf(false) }

    fun ask(question: String) {
        val text = question.trim()
        if (text.isEmpty() || asking) return
        val st = Store(ctx)
        if (st.key.isBlank()) { toast(ctx, "Add your Gemini key in Settings first"); return }
        if (!netOk(ctx)) { toast(ctx, "Connect to the internet first"); return }
        val hist = msgs.takeLast(6).joinToString("\n") { (if (it.first == "u") "Learner: " else "Saathi: ") + it.second }
        msgs.add("u" to text)
        asking = true
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                val b64 = PdfFile.base64()
                if (b64.isBlank()) null else Ai.askPdf(st.key, st.goal, st.lang, text.take(1500), hist.take(4000), b64)
            }
            asking = false
            if (r == null) { toast(ctx, "Open the PDF again"); return@launch }
            val a = r.data?.optString("answer").orEmpty()
            if (a.isNotBlank()) msgs.add("a" to a) else toast(ctx, pdErr(r.error ?: "error"))
        }
    }

    fun saveNote() {
        if (noting) return
        val st = Store(ctx)
        if (st.key.isBlank()) { toast(ctx, "Add your Gemini key in Settings first"); return }
        if (!netOk(ctx)) { toast(ctx, "Connect to the internet first"); return }
        noting = true
        toast(ctx, "Writing the note in the background. You can keep using the app.")
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                val b64 = PdfFile.base64()
                if (b64.isBlank()) null else Ai.notePdf(st.key, st.goal, st.lang, b64)
            }
            noting = false
            val d = r?.data
            if (d == null || d.optString("summary").isBlank()) { toast(ctx, pdErr(r?.error ?: "error")); return@launch }
            val sb = StringBuilder(d.optString("summary"))
            val pts = d.optJSONArray("points")
            if (pts != null && pts.length() > 0) { sb.append("\n\n"); for (i in 0 until pts.length()) { if (i > 0) sb.append('\n'); sb.append("• ").append(pts.optString(i)) } }
            val terms = d.optJSONArray("terms")
            if (terms != null && terms.length() > 0) {
                sb.append("\n\n")
                for (i in 0 until terms.length()) {
                    val z = terms.optJSONObject(i) ?: continue
                    if (i > 0) sb.append('\n')
                    sb.append(z.optString("w")); if (z.optString("m").isNotEmpty()) sb.append(" — ").append(z.optString("m"))
                }
            }
            val title = d.optString("title").ifBlank { name.ifBlank { "PDF note" } }
            var tags = ArrayList<String>()
            d.optJSONArray("tags")?.let { for (i in 0 until minOf(3, it.length())) tags.add(it.optString(i)) }
            if (tags.isEmpty()) tags = ArrayList(Tags.autoTags(title + " " + sb.toString(), st.goal))
            val id = "n" + System.currentTimeMillis()
            Repo.update { s0 -> NotesRepo.saveNote(s0, id, title, sb.toString(), d.optString("topic").take(40), tags) }
            toast(ctx, "Saved as a note")
            ScreenState.noteId = id; ScreenState.noteCreate = false
            onPage("note")
        }
    }

    LvScreen {
        LvTopBar("PDF", onBack = onBack, serif = true, titleSize = 28)
        BasicText(name.ifBlank { "PDF" }, style = LvType.strong.copy(fontSize = 21.sp, color = c.ink, lineHeight = 27.sp, fontWeight = FontWeight.Bold))
        BasicText(
            if (total > 0) "$total" + (if (total == 1) " page" else " pages") else "Opening…",
            style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 3.dp, bottom = 12.dp)
        )
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconChip("spark", "Summarise it") { ask("Summarise this PDF in detail: every main part in short paragraphs, then the key points.") }
            IconChip("doc", if (noting) "Writing note…" else "Save as a note", enabled = !noting) { saveNote() }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.weight(1f).hgt(44.dp).background(c.chip, RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (q.isEmpty()) BasicText("Ask Saathi about this PDF…", style = LvType.body.copy(fontSize = 15.sp, color = c.grey), maxLines = 1)
                BasicTextField(value = q, onValueChange = { q = it }, singleLine = true, textStyle = LvType.body.copy(fontSize = 15.sp, color = c.ink), cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth())
            }
            val pill = RoundedCornerShape(percent = 50)
            Box(
                Modifier.hgt(44.dp).shadow(8.dp, pill, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000))
                    .background(c.pill, pill).lvClick(onClick = { val t = q; q = ""; ask(t) }).padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center
            ) { BasicText(if (asking) "…" else "Ask", style = LvType.label.copy(fontSize = 16.sp, color = c.pillText)) }
        }
        msgs.forEach { m ->
            if (m.first == "u") {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp, start = 40.dp).background(c.chip, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    BasicText(m.second, style = LvType.body.copy(fontSize = 14.sp, lineHeight = 20.sp, color = c.ink))
                }
            } else {
                Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp, end = 28.dp)) {
                    LvCard(padding = 0.dp) {
                        Box(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                            BasicText(m.second, style = LvType.body.copy(fontSize = 14.sp, lineHeight = 21.7.sp, color = c.ink))
                        }
                    }
                }
            }
        }
        if (asking) BasicText("…", style = LvType.body.copy(fontSize = 22.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp))
        Spacer(Modifier.height(14.dp))
        if (error.isNotBlank()) BasicText(error, style = LvType.small.copy(fontSize = 13.sp, color = Color(0xFFE5484D)))
        if (pages.isEmpty() && error.isBlank()) BasicText("Loading pages…", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
        pages.forEach { page ->
            Image(
                bitmap = page.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).shadow(6.dp, RoundedCornerShape(6.dp)).clip(RoundedCornerShape(6.dp)).background(Color.White)
            )
        }
        if (total > pages.size && pages.isNotEmpty()) {
            BasicText(
                "Showing the first ${pages.size} pages. Saathi reads the whole PDF.",
                style = LvType.small.copy(fontSize = 12.sp, color = c.grey, textAlign = TextAlign.Center), modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)
            )
        }
    }
}
