package app.learnvault.ui.screens

import android.content.Context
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
import app.learnvault.Store
import app.learnvault.data.Chats
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import androidx.activity.compose.BackHandler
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
import app.learnvault.data.MemItems
import app.learnvault.ui.components.LvEmpty
import app.learnvault.ui.components.human
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.icons.LvIcon
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Red = androidx.compose.ui.graphics.Color(0xFFE5484D)

/** Memory page, copy of the HTML PGS.memory (index.html 4697): toggle, note, search, lines by kind, this week, add / export / erase. */
@Composable
fun MemoryScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var rev by remember { mutableStateOf(0) }
    var on by remember { mutableStateOf(MemItems.isOn(ctx)) }
    var q by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var erase1 by remember { mutableStateOf(false) }
    var erase2 by remember { mutableStateOf(false) }
    var undo by remember { mutableStateOf<MemItems.Item?>(null) }
    val state by Repo.state.collectAsState()
    val all = remember(rev) { MemItems.load(ctx) }
    val shown = all.filter { it.proj.isEmpty() && (q.isBlank() || it.text.lowercase().contains(q.trim().lowercase())) }
    val shape = RoundedCornerShape(14.dp)

    LaunchedEffect(undo) { if (undo != null) { delay(5000); undo = null } }

    LvScreen {
        LvTopBar(title = "Memory", onBack = onBack, serif = true)
        // "Remember things about me" card with the toggle
        LvCard(padding = 16.dp, onClick = { on = !on; MemItems.setOn(ctx, on) }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    BasicText("Remember things about me", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                    BasicText(
                        if (on) "On. Things you say about yourself are kept on this phone."
                        else "Off. Nothing new is remembered and nothing is sent from memory.",
                        style = LvType.small.copy(color = c.grey)
                    )
                }
                LvSwitch(on = on, onChange = { on = it; MemItems.setOn(ctx, it) })
            }
        }
        // HTML memWeak(): notes whose quiz questions keep going wrong
        val st by app.learnvault.data.Repo.state.collectAsState()
        val vids by app.learnvault.data.ItemsRepo.items.collectAsState()
        val weak = st.q.keys().asSequence().mapNotNull { id ->
            val qs = st.q.optJSONObject(id)?.optJSONArray("qs") ?: return@mapNotNull null
            val n = (0 until qs.length()).count { val q = qs.optJSONObject(it); q != null && q.optInt("w") >= 2 && q.optInt("st") < 3 }
            val title = (vids + (0 until st.notes.length()).mapNotNull { st.notes.optJSONObject(it) }).firstOrNull { it.optString("id") == id }?.optString("title")
            if (n > 0 && !title.isNullOrBlank()) title to n else null
        }.sortedByDescending { it.second }.take(5).toList()
        if (weak.isNotEmpty()) LvCard(modifier = Modifier.padding(top = 10.dp), padding = 16.dp) {
            BasicText("Weak topics", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
            weak.forEach { BasicText(it.first + " \u00B7 " + it.second + " to practise", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp)) }
        }
        // grey note
        Box(Modifier.padding(top = 10.dp, bottom = 12.dp).fillMaxWidth().background(c.card, shape).padding(horizontal = 14.dp, vertical = 12.dp)) {
            BasicText(
                "Everything here stays on this phone. When you ask something, the AI service only gets your \u201Calways with you\u201D lines and up to 15 lines that match the question, marked as data. " +
                    "In the background, one cheap call may read the message you just sent to find what is worth keeping. Incognito chats are never read for memory.",
                style = LvType.small.copy(fontSize = 13.sp, lineHeight = 20.sp, color = c.grey)
            )
        }
        // search
        Row(
            Modifier.fillMaxWidth().padding(bottom = 10.dp).background(c.card, shape).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LvIcon("search", size = 18.dp, tint = c.grey)
            BasicTextField(
                value = q, onValueChange = { q = it }, singleLine = true,
                textStyle = LvType.body.copy(fontSize = 14.5.sp, color = c.ink),
                cursorBrush = SolidColor(c.orange),
                modifier = Modifier.weight(1f).heightIn(min = 46.dp).wrapContentHeight(Alignment.CenterVertically),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (q.isEmpty()) BasicText("Search what is remembered", style = LvType.body.copy(fontSize = 14.5.sp, color = c.grey))
                        inner()
                    }
                }
            )
        }
        // lines by kind
        if (shown.isEmpty()) {
            LvEmpty(if (q.isNotBlank()) "Nothing matches." else "Nothing is remembered yet. As you chat, things you say about yourself are kept here.")
        }
        MemItems.KINDS.forEach { k ->
            val z = shown.filter { it.kind == k }.sortedByDescending { it.t }
            if (z.isNotEmpty()) {
                MemSection((MemItems.KIND_NAME[k] ?: k) + " (" + z.size + ")")
                z.forEach { x ->
                    Row(
                        Modifier.fillMaxWidth().padding(bottom = 6.dp).background(c.card, shape).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (x.by == "guess") {
                                    Box(Modifier.padding(end = 6.dp).background(androidx.compose.ui.graphics.Color(0x2EFFA050), RoundedCornerShape(percent = 50)).padding(horizontal = 7.dp, vertical = 1.dp)) {
                                        BasicText("Guess", style = LvType.small.copy(fontSize = 10.5.sp, color = c.ink))
                                    }
                                }
                                BasicText(x.text, modifier = Modifier.weight(1f), style = LvType.body.copy(fontSize = 14.5.sp, lineHeight = 20.sp, color = c.ink))
                            }
                            BasicText(
                                (if (x.by == "guess") "Only a guess. The AI is told it is not sure" else "You said this") + " \u00B7 " + MemItems.day(x.t) + " \u00B7 " +
                                    (mapOf("chat" to "chat", "talk" to "talk", "note" to "notes")[x.src] ?: x.src) +
                                    (if (x.exp > 0L) " \u00B7 goes away " + MemItems.day(x.exp) else ""),
                                modifier = Modifier.padding(top = 2.dp), style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey)
                            )
                        }
                        MemIconBtn("pencil") { editId = x.id }
                        MemIconBtn("trash") { MemItems.remove(ctx, x.id)?.let { undo = it }; rev++ }
                    }
                }
            }
        }
        // this week
        MemSection("This week")
        val wk = System.currentTimeMillis() - 7 * 86400000L
        val days = java.util.TreeMap<String, MutableList<String>>(compareByDescending<String> { it })
        all.filter { it.t >= wk && it.proj.isEmpty() }.forEach { days.getOrPut(MemItems.day(it.t)) { ArrayList() }.add("Remembered: " + it.text) }
        for (i in 0 until state.notes.length()) {
            val n = state.notes.optJSONObject(i) ?: continue
            val t = n.optLong("t")
            if (t >= wk) days.getOrPut(MemItems.day(t)) { ArrayList() }.add("Note: " + n.optString("title").ifBlank { "Untitled" })
        }
        val ql = java.util.TreeMap<String, IntArray>()
        state.qlog.filter { it.t >= wk }.forEach { e ->
            val a = ql.getOrPut(MemItems.day(e.t.toLong())) { IntArray(2) }; a[1]++; if (e.ok != 0) a[0]++
        }
        ql.forEach { (d, a) -> days.getOrPut(d) { ArrayList() }.add("Quiz: " + a[0] + " of " + a[1] + " right") }
        if (days.isEmpty()) LvEmpty("Nothing yet this week.")
        days.forEach { (d, lines) ->
            val label = try {
                val f = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(d)
                java.text.SimpleDateFormat("EEE, d MMM", java.util.Locale.ENGLISH).format(f!!)
            } catch (e: Exception) { d }
            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BasicText(label, modifier = Modifier.width(84.dp), style = LvType.strong.copy(fontSize = 13.sp, color = c.ink))
                BasicText(lines.take(6).joinToString("\n"), modifier = Modifier.weight(1f), style = LvType.small.copy(fontSize = 13.sp, lineHeight = 19.sp, color = c.grey))
            }
        }
        // buttons
        Row(Modifier.padding(top = 16.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemOutline("+ Add something about me", c.ink) { adding = true }
        }
        Row(Modifier.padding(top = 8.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MemOutline("Export as .txt", c.ink) {
                try {
                    val i = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "LearnVault memory")
                        .putExtra(android.content.Intent.EXTRA_TEXT, MemItems.exportText(ctx))
                    ctx.startActivity(android.content.Intent.createChooser(i, "Export memory").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) { toast(ctx, "Could not export") }
            }
            MemOutline("Erase everything", Red) {
                if (all.isEmpty()) toast(ctx, "Nothing to erase") else erase1 = true
            }
        }
        if (undo != null) {
            Row(Modifier.padding(top = 14.dp).fillMaxWidth().background(c.pill, RoundedCornerShape(percent = 50)).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                BasicText("Removed from memory", modifier = Modifier.weight(1f), style = LvType.body.copy(fontSize = 13.sp, color = c.pillText))
                BasicText("Undo", modifier = Modifier.lvClick { undo?.let { MemItems.restore(ctx, it) }; undo = null; rev++ }.padding(6.dp),
                    style = LvType.label.copy(fontSize = 13.sp, color = c.orange))
            }
        }
    }

    if (adding) MemTextSheet("Add something about you", "", "Remember", "e.g. I am preparing for UPSC", { adding = false }) { v ->
        val r = MemItems.add(ctx, v, "other", "user", "chat"); toast(ctx, if (r.ok) "Remembered" else r.error.ifBlank { "Not saved" })
        adding = false; rev++
    }
    editId?.let { id ->
        val cur = all.firstOrNull { it.id == id }
        if (cur != null) MemTextSheet("Edit this line", cur.text, "Save", "", { editId = null }) { v ->
            val r = MemItems.edit(ctx, id, v); toast(ctx, if (r.ok) "Saved" else r.error.ifBlank { "Not saved" })
            editId = null; rev++
        }
    }
    if (erase1) MemConfirm("Erase everything?", "The AI will forget all " + all.size + " things. They are deleted from this phone.", "Continue", false,
        { erase1 = false }) { erase1 = false; erase2 = true }
    if (erase2) MemConfirm("Are you really sure?", "This cannot be undone.", "Erase everything", true,
        { erase2 = false }) { MemItems.eraseAll(ctx); erase2 = false; rev++; toast(ctx, "Memory erased") }
}

@Composable
private fun MemSection(text: String) {
    BasicText(text.uppercase(), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 6.dp),
        style = LvType.small.copy(fontSize = 12.sp, letterSpacing = 0.72.sp, color = LvTheme.colors.grey))
}

@Composable
private fun MemIconBtn(icon: String, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).lvClick(onClick = onClick), contentAlignment = Alignment.Center) {
        LvIcon(icon, size = 18.dp, tint = LvTheme.colors.grey)
    }
}

@Composable
private fun MemOutline(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    val c = LvTheme.colors
    Box(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(percent = 50)).lvClick(onClick = onClick)
        .border(1.dp, c.line, RoundedCornerShape(percent = 50)).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        BasicText(text, style = LvType.body.copy(fontSize = 13.5.sp, color = color))
    }
}

/** Same sheet as everywhere else (blur behind, slides up): one text box and one button. */
@Composable
private fun MemTextSheet(title: String, start: String, button: String, hint: String, onDismiss: () -> Unit, onOk: (String) -> Unit) {
    val c = LvTheme.colors
    var v by remember { mutableStateOf(start) }
    LvSheet(onDismiss = onDismiss) {
        BasicText(title, style = TextStyle(fontFamily = LvFonts.serif, fontSize = 22.sp, color = c.ink))
        Spacer(Modifier.height(12.dp))
        LvInput(v, { v = it }, placeholder = hint, singleLine = false, maxLines = 5, minHeight = 80.dp)
        Spacer(Modifier.height(12.dp))
        LvPill(button, { onOk(v) }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun MemConfirm(title: String, body: String, button: String, danger: Boolean, onDismiss: () -> Unit, onOk: () -> Unit) {
    val c = LvTheme.colors
    LvSheet(onDismiss = onDismiss) {
        BasicText(title, style = TextStyle(fontFamily = LvFonts.serif, fontSize = 22.sp, color = c.ink))
        BasicText(body, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp), style = LvType.body.copy(color = c.grey))
        Box(Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(percent = 50))
            .background(if (danger) Red else c.pill, RoundedCornerShape(percent = 50)).lvClick(onClick = onOk), contentAlignment = Alignment.Center) {
            BasicText(button, style = LvType.label.copy(fontSize = 16.sp, color = if (danger) androidx.compose.ui.graphics.Color.White else c.pillText))
        }
        Spacer(Modifier.height(8.dp))
        LvPill("Cancel", onDismiss, secondary = true, modifier = Modifier.fillMaxWidth())
    }
}

private const val PROJ = "projects_native"

private fun projects(ctx: Context): List<JSONObject> {
    val sp = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)
    val a = try { JSONArray(sp.getString(PROJ, "[]") ?: "[]") } catch (e: Exception) { JSONArray() }
    val out = ArrayList<JSONObject>()
    for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
    return out
}

private fun saveProjects(ctx: Context, list: List<JSONObject>) {
    val a = JSONArray(); list.forEach { a.put(it) }
    ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE).edit().putString(PROJ, a.toString()).apply()
}

/** Projects: a list, and one project page that copies the HTML PGS.project (index.html 4656). */
@Composable
fun ProjectScreen(onBack: () -> Unit, onPage: (String) -> Unit = {}) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(projects(ctx)) }
    var open by remember { mutableStateOf<String?>(null) }
    var rev by remember { mutableStateOf(0) }
    var newName by remember { mutableStateOf<String?>(null) }      // step 1 of "New project"
    var newGoal by remember { mutableStateOf<String?>(null) }      // step 2, holds the name
    var rename by remember { mutableStateOf(false) }
    var purpose by remember { mutableStateOf(false) }
    var pick by remember { mutableStateOf(false) }
    var del by remember { mutableStateOf(false) }
    val state by Repo.state.collectAsState()
    val items by app.learnvault.data.ItemsRepo.items.collectAsState()
    val docs = remember(items, state.notes) { app.learnvault.data.NotesRepo.docs(items, state.notes) }
    val shape = RoundedCornerShape(14.dp)
    val cur = list.firstOrNull { it.optString("id") == open }

    BackHandler(enabled = open != null) { open = null }

    fun update(p: JSONObject, f: (JSONObject) -> Unit) { f(p); saveProjects(ctx, list); rev++ }

    LvScreen {
        LvTopBar(title = if (cur != null) "Project" else "Projects", onBack = { if (open != null) open = null else onBack() }, serif = true)
        if (cur == null) {
            BasicText("A project keeps one goal's chats, notes and memory together. Example: 'UPSC 2027' or 'Learn Android'.",
                style = LvType.body.copy(color = c.grey))
            Spacer(Modifier.height(12.dp))
            LvPill("New project", { newName = "" }, modifier = Modifier.fillMaxWidth())
            LvSectionTitle("Your projects")
            if (list.isEmpty()) BasicText("No project yet.", style = LvType.small.copy(color = c.grey))
            list.forEach { p ->
                val n = Chats.all(ctx).count { it.optString("proj") == p.optString("id") && !it.optBoolean("arc") }
                LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp, onClick = { open = p.optString("id") }) {
                    BasicText(p.optString("name"), style = LvType.strong.copy(color = c.ink))
                    BasicText(p.optString("goal").ifBlank { "No purpose written yet." }, style = LvType.small.copy(color = c.grey))
                    BasicText("$n chat" + (if (n == 1) "" else "s"), modifier = Modifier.padding(top = 4.dp), style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey))
                }
            }
        } else {
            val pid = cur.optString("id")
            val chats = remember(rev) { Chats.all(ctx).filter { it.optString("proj") == pid && !it.optBoolean("arc") }.sortedByDescending { it.optLong("u") } }
            val docIds = remember(rev, list) { val a = cur.optJSONArray("docs"); (0 until (a?.length() ?: 0)).map { a!!.optString(it) } }
            val dd = docIds.mapNotNull { id -> docs.firstOrNull { it.id == id } }
            var memOpen by remember { mutableStateOf(false) }
            var memRev by remember { mutableStateOf(0) }
            val mems = remember(rev, memRev) { MemItems.load(ctx).filter { it.proj == pid } }
            val memN = mems.size
            if (memOpen) LvSheet({ memOpen = false }) {
                BasicText("This project\u2019s memory", style = LvType.strong.copy(fontSize = 18.sp, color = c.ink))
                if (mems.isEmpty()) LvEmpty("Nothing remembered yet.")
                mems.forEach { x ->
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        BasicText(x.text, style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.weight(1f).padding(end = 10.dp))
                        BasicText("Forget", style = LvType.small.copy(color = c.grey), modifier = Modifier.lvClick { MemItems.remove(ctx, x.id); memRev++ })
                    }
                }
            }
            BasicText(cur.optString("name"), modifier = Modifier.padding(bottom = 4.dp), style = TextStyle(fontFamily = LvFonts.serif, fontSize = 26.sp, color = c.ink))
            BasicText(cur.optString("goal").ifBlank { "No purpose written yet." }, modifier = Modifier.padding(bottom = 10.dp),
                style = LvType.body.copy(fontSize = 14.sp, lineHeight = 21.sp, color = c.grey))
            Row(Modifier.padding(bottom = 8.dp)) {
                ProjBtn("+ New chat here", c.ink) { app.learnvault.ui.ScreenState.askProject = pid; onPage("ask") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProjBtn("Rename", c.ink) { rename = true }
                ProjBtn("Edit purpose", c.ink) { purpose = true }
            }
            LvCard(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp).lvClick { memOpen = true }, padding = 16.dp) {
                BasicText("This project remembers $memN thing" + (if (memN == 1) "" else "s"), style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                BasicText("They are used only in this project\u2019s chats.", style = LvType.small.copy(color = c.grey))
            }
            ProjSection("Chats")
            if (chats.isEmpty()) LvEmpty("No chats in this project yet.")
            chats.forEach { ch ->
                Column(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(c.card, shape).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    BasicText(ch.optString("title").ifBlank { "Chat" }, style = LvType.body.copy(fontSize = 14.5.sp, color = c.ink))
                    BasicText(human(ch.optLong("u")) + " \u00B7 " + (ch.optJSONArray("msgs")?.length() ?: 0) + " messages", style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey))
                }
            }
            ProjSection("Notes and videos")
            if (dd.isEmpty()) LvEmpty("None added.")
            dd.forEach { d ->
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp).background(c.card, shape).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                        BasicText(d.title, style = LvType.body.copy(fontSize = 14.5.sp, color = c.ink))
                        BasicText(if (d.k == "note") "Note" else "Video", style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey))
                    }
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).lvClick {
                        update(cur) { o -> val a = JSONArray(); docIds.filter { it != d.id }.forEach { a.put(it) }; o.put("docs", a) }
                    }, contentAlignment = Alignment.Center) { LvIcon("trash", size = 18.dp, tint = c.grey) }
                }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ProjBtn("+ Add a note or video", c.ink) { if (docs.none { it.id !in docIds }) toast(ctx, "Nothing more to add") else pick = true }
                ProjBtn("Delete project", androidx.compose.ui.graphics.Color(0xFFE5484D)) { del = true }
            }
        }
    }

    // New project: name, then "What is it for?"
    newName?.let { v ->
        MemTextSheet("New project", "", "Next", "Project name", { newName = null }) { nm ->
            if (nm.isBlank()) toast(ctx, "A name is needed") else { newName = null; newGoal = nm.trim().take(40) }
        }
    }
    newGoal?.let { nm ->
        MemTextSheet("What is it for?", "", "Create", "e.g. learn ethical hacking", { newGoal = null }) { g ->
            val p = JSONObject().put("id", "p" + java.lang.Long.toString(System.currentTimeMillis(), 36)).put("name", nm)
                .put("goal", g.trim().take(120)).put("t", System.currentTimeMillis()).put("docs", JSONArray())
            list = listOf(p) + list; saveProjects(ctx, list); newGoal = null; toast(ctx, "Project made")
        }
    }
    if (rename && cur != null) MemTextSheet("Rename project", cur.optString("name"), "Save", "Project name", { rename = false }) { v ->
        if (v.isNotBlank()) update(cur) { it.put("name", v.trim().take(40)) }; rename = false
    }
    if (purpose && cur != null) MemTextSheet("What is it for?", cur.optString("goal"), "Save", "e.g. learn ethical hacking", { purpose = false }) { v ->
        update(cur) { it.put("goal", v.trim().take(120)) }; purpose = false
    }
    if (pick && cur != null) {
        val have = cur.optJSONArray("docs")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        val choices = docs.filter { it.id !in have }.take(12)
        LvSheet(onDismiss = { pick = false }) {
            BasicText("Add to " + cur.optString("name"), style = TextStyle(fontFamily = LvFonts.serif, fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(8.dp))
            choices.forEach { d ->
                BasicText(d.title.ifBlank { "Untitled" }.take(40), modifier = Modifier.fillMaxWidth().lvClick {
                    update(cur) { o -> val a = JSONArray(); have.forEach { a.put(it) }; a.put(d.id); o.put("docs", a) }; pick = false
                }.padding(vertical = 12.dp), style = LvType.body.copy(fontSize = 15.sp, color = c.ink))
            }
        }
    }
    if (del && cur != null) MemConfirm("Delete this project?", "The project goes. Its chats stay in Recents. What it remembered is deleted.", "Delete project", true,
        { del = false }) {
        val pid = cur.optString("id")
        Chats.all(ctx).filter { it.optString("proj") == pid }.forEach { Chats.setProj(ctx, it.optString("id"), "") }
        MemItems.save(ctx, MemItems.load(ctx).filter { it.proj != pid })
        list = list.filterNot { it.optString("id") == pid }; saveProjects(ctx, list)
        del = false; open = null; toast(ctx, "Project deleted")
    }
}

@Composable
private fun ProjSection(text: String) = MemSection(text)

@Composable
private fun ProjBtn(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) = MemOutline(text, color, onClick)

@Composable
fun RepScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    val ok = state.qlog.count { it.ok != 0 }
    val total = state.qlog.size
    LvScreen {
        LvTopBar(title = "Revision", onBack = onBack, serif = true)
        BasicText("Spaced revision asks a question just before you would forget it. It is built from your notes.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 18.dp) {
            Row(verticalAlignment = Alignment.Bottom) {
                BasicText(if (total == 0) "0" else "$ok", style = LvType.title.copy(fontSize = 42.sp, color = c.ink))
                BasicText(" / $total answers right", modifier = Modifier.padding(start = 6.dp, bottom = 6.dp), style = LvType.small.copy(color = c.grey))
            }
        }
        Spacer(Modifier.height(12.dp))
        LvPill("Start a revision session", { onPage("rev") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        LvPill("Questions due today", { onPage("rev") }, secondary = true, modifier = Modifier.fillMaxWidth())
        LvSectionTitle("How it works")
        listOf(
            "A quiz is made from a note you saved.",
            "Right answers wait longer; wrong answers come back sooner.",
            "An alarm can ask questions before it stops."
        ).forEach { line ->
            BasicText(line, modifier = Modifier.padding(bottom = 7.dp), style = LvType.body.copy(color = c.ink))
        }
    }
}

@Composable
fun RlogScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    val chats = remember { Chats.all(ctx).take(6) }
    LvScreen {
        LvTopBar(title = "Activity", onBack = onBack, serif = true)
        BasicText("A quiet log of what changed on this phone.", style = LvType.body.copy(color = c.grey))
        LvSectionTitle("Recent notes")
        if (state.notes.length() == 0) BasicText("No notes yet.", style = LvType.small.copy(color = c.grey))
        for (i in 0 until minOf(8, state.notes.length())) {
            val o = state.notes.optJSONObject(i) ?: continue
            BasicText("• " + o.optString("title", "Untitled"), modifier = Modifier.padding(vertical = 4.dp), style = LvType.body.copy(color = c.ink))
        }
        LvSectionTitle("Recent chats")
        if (chats.isEmpty()) BasicText("No chats yet.", style = LvType.small.copy(color = c.grey))
        chats.forEach { ch ->
            BasicText("• " + ch.optString("title", "Chat"), modifier = Modifier.padding(vertical = 4.dp), style = LvType.body.copy(color = c.ink))
        }
        LvSectionTitle("Quiz")
        BasicText("${state.qlog.size} answers saved in the revision history.", style = LvType.body.copy(color = c.ink))
    }
}
