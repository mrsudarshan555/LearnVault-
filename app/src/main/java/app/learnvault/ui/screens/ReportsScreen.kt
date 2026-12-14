package app.learnvault.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import app.learnvault.Exporter
import app.learnvault.data.ExportDocs
import app.learnvault.data.ItemsRepo
import app.learnvault.data.PdfFile
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val DAY_MS = 86400000L

/** HTML `PGS.rep`: one PDF for a week, a month, chosen dates or one subject. */
@Composable
fun ReportsScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    val items by ItemsRepo.items.collectAsState()
    val today = remember {
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }
    var per by remember { mutableStateOf("week") }
    var from by remember { mutableStateOf(today - 6 * DAY_MS) }
    var to by remember { mutableStateOf(today) }
    var folder by remember { mutableStateOf("") }
    val notes = (0 until state.notes.length()).mapNotNull { state.notes.optJSONObject(it) }
    val folders = (items + notes).map { it.optString("folder") }.filter { it.isNotBlank() }.distinct().take(14)
    fun fmtDay(t: Long) = SimpleDateFormat("d MMM yyyy", Locale.ENGLISH).format(Date(t))

    fun pick(start: Long, done: (Long) -> Unit) {
        val cal = Calendar.getInstance().apply { timeInMillis = start }
        DatePickerDialog(ctx, { _, y, m, d ->
            done(Calendar.getInstance().apply { clear(); set(y, m, d) }.timeInMillis)
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    fun make(weekly: Boolean) {
        val p = if (weekly) "week" else per
        if (p == "folder" && folder.isBlank()) { Toast.makeText(ctx, "Pick a subject first", Toast.LENGTH_SHORT).show(); return }
        val a = when (p) { "month" -> today - 29 * DAY_MS; "custom" -> minOf(from, to); "folder" -> 0L; else -> today - 6 * DAY_MS }
        val b = if (p == "custom") maxOf(from, to) + DAY_MS else today + DAY_MS
        fun inside(x: JSONObject) = x.optLong("t") >= a && x.optLong("t") < b && (p != "folder" || x.optString("folder") == folder)
        val vs = items.filter { inside(it) }.sortedBy { it.optLong("t") }
        val ns = notes.filter { inside(it) }.sortedBy { it.optLong("t") }
        if (vs.isEmpty() && ns.isEmpty()) { Toast.makeText(ctx, "Nothing in this period yet", Toast.LENGTH_SHORT).show(); return }
        val range = if (p == "folder") folder else fmtDay(a) + " – " + fmtDay(b - DAY_MS)
        val title = "LearnVault · " + (if (weekly) "Weekly Knowledge Report" else "Report") + " · " + range
        val doc = ExportDocs.build(state, vs, ns, title) ?: return
        val head = JSONArray()
        fun add(t: String, s: String) { head.put(JSONObject().put("t", t).put("s", s)) }
        add("h2", "Totals")
        add("li", "Videos and links: " + vs.size)
        add("li", "Notes: " + ns.size)
        val answers = state.qlog.filter { p != "folder" && it.t >= a && it.t < b }
        if (answers.isNotEmpty()) add("li", "Quiz answers right: " + answers.sumOf { it.ok } + " of " + answers.size)
        val subjects = (vs + ns).map { it.optString("folder") }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(5)
        if (subjects.isNotEmpty()) { add("h2", "Top subjects"); subjects.forEach { add("li", it.key + " — " + it.value) } }
        if (weekly) {
            val short = ns.filter { it.optString("body").trim().split(Regex("\\s+")).size < 25 }
            add("h2", "Which notes are incomplete?")
            if (short.isEmpty()) add("p", "Nothing here this week.") else short.take(14).forEach { add("li", it.optString("title").ifBlank { "Note" } + " — very short note") }
        }
        val body = doc.optJSONArray("blocks") ?: JSONArray()
        for (i in 0 until body.length()) head.put(body.get(i))
        doc.put("blocks", head)
        Thread {
            val main = android.os.Handler(android.os.Looper.getMainLooper())
            try {
                val out = Exporter.export(ctx.applicationContext, "pdf", doc)
                main.post { PdfFile.openFile(ctx.applicationContext, out.file, out.file.name); onPage("pdf"); Toast.makeText(ctx, out.msg, Toast.LENGTH_SHORT).show() }
            } catch (e: Throwable) {
                main.post { Toast.makeText(ctx, "Could not make the report. Try again.", Toast.LENGTH_SHORT).show() }
            }
        }.start()
    }

    LvScreen {
        LvTopBar(title = "Reports", onBack = onBack, serif = true)
        BasicText("One file with the totals, your top subjects, quiz results and every video and note in the period, with their links.", style = LvType.body.copy(color = c.grey))
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("week" to "This week", "month" to "Last 30 days", "custom" to "Choose dates", "folder" to "One subject").forEach { (k, label) ->
                LvChip(label, onClick = { per = k }, on = per == k)
            }
        }
        if (per == "custom") Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
            LvChip("From " + fmtDay(from), onClick = { pick(from) { from = it } }, on = true)
            LvChip("To " + fmtDay(to), onClick = { pick(to) { to = it } }, on = true)
        }
        if (per == "folder") {
            if (folders.isEmpty()) BasicText("Give your notes a folder first (open a note and type a folder).", style = LvType.small.copy(color = c.grey))
            else Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                folders.forEach { f -> LvChip(f, onClick = { folder = f }, on = folder == f) }
            }
        }
        LvPill("Make a report (PDF)", { make(false) }, modifier = Modifier.fillMaxWidth())
        LvPill("Weekly Knowledge Report", { make(true) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
    }
}
