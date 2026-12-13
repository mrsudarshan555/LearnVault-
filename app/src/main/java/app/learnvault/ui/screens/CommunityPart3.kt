package app.learnvault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.CommunityApi
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.openUrl
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/*
 * Community part 3: Projects, Champions (monthly championship), Tools. Same worker routes as community2.js:
 * GET /community/projects[?uid=], /project/:id, /champ, /tools?cat=&q=; POST /project, /project/update, /collab, /champ/enter, /champ/vote, /tool;
 * DELETE /project/:id, /tool/:id.
 */

private val STATUSES: List<String> = listOf("Idea", "Building", "Testing", "Launched")
private val TOOL_CATS: List<String> = listOf("AI", "Dev tools", "Free offers", "Study", "Design", "Other")

private fun jlist(a: JSONArray?): List<JSONObject> {
    val out = ArrayList<JSONObject>()
    if (a != null) for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
    return out
}

private fun plural(n: Int, one: String, many: String): String = n.toString() + " " + (if (n == 1) one else many)

@Composable
private fun Badge(text: String) {
    val c = LvTheme.colors
    Box(modifier = Modifier.clip(RoundedCornerShape(percent = 50)).background(c.chip).padding(horizontal = 9.dp, vertical = 3.dp)) {
        BasicText(text, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
    }
}

@Composable
private fun Meter(pct: Int) {
    val c = LvTheme.colors
    Box(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(5.dp)).background(c.bar)) {
        Box(modifier = Modifier.fillMaxWidth(pct.coerceIn(0, 100) / 100f).height(5.dp).clip(RoundedCornerShape(5.dp)).background(c.orange))
    }
}

@Composable
private fun Note(text: String) {
    GCard { BasicText(text, style = LvType.small.copy(color = LvTheme.colors.grey)) }
}

// ------------------------------------------------------------------ Projects

@Composable
fun ProjectsView(myUid: String, onOpenUser: (String) -> Unit, onChat: (String) -> Unit) {
    val ctx = LocalContext.current
    var mineOnly by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var openId by remember { mutableStateOf<String?>(null) }
    var showNew by remember { mutableStateOf(false) }

    LaunchedEffect(mineOnly, reload) {
        loading = true; failed = false
        val r = CommunityApi.call(ctx, "GET", "/community/projects" + (if (mineOnly) "?uid=$myUid" else ""))
        if (r.ok) list = jlist(r.json?.optJSONArray("projects")) else failed = true
        loading = false
    }

    Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LvChip("+ New project", on = true, onClick = { showNew = true })
        LvChip(if (mineOnly) "All projects" else "My projects", onClick = { mineOnly = !mineOnly })
    }
    if (loading && list.isEmpty()) Note("Loading…")
    else if (failed) { Note("Could not load."); Spacer(Modifier.height(8.dp)); LvChip("Retry", onClick = { reload++ }) }
    else if (list.isEmpty()) Note("No projects yet. Add yours.")
    else for (p in list) key(p.optString("id")) {
        val c = LvTheme.colors
        Box(modifier = Modifier.lvClick(onClick = { openId = p.optString("id") })) {
            GCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BasicText(p.optString("title"), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = LvType.title.copy(fontSize = 18.sp, color = c.ink))
                    Badge(p.optString("status"))
                }
                BasicText(
                    p.optString("name").ifEmpty { "Learner" } + (if (p.optString("tech").isNotEmpty()) " · " + p.optString("tech") else "") + " · " + ago(p.optLong("at")),
                    style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 3.dp).lvClick(onClick = { onOpenUser(p.optString("uid")) })
                )
                if (p.optString("about").isNotEmpty()) BasicText(p.optString("about").take(140), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                Meter(p.optInt("progress"))
            }
        }
    }

    val id = openId
    if (id != null) ProjectSheet(id = id, onDismiss = { openId = null }, onOpenUser = { openId = null; onOpenUser(it) }, onChat = { openId = null; onChat(it) }, onChanged = { reload++ })
    if (showNew) NewProjectSheet(onDismiss = { showNew = false }, onCreated = { showNew = false; reload++ })
}

@Composable
private fun ProjectSheet(id: String, onDismiss: () -> Unit, onOpenUser: (String) -> Unit, onChat: (String) -> Unit, onChanged: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var p by remember(id) { mutableStateOf<JSONObject?>(null) }
    var failed by remember(id) { mutableStateOf(false) }
    var reload by remember(id) { mutableStateOf(0) }
    var status by remember(id) { mutableStateOf("") }
    var prog by remember(id) { mutableStateOf(0) }
    var body by remember(id) { mutableStateOf("") }
    var collab by remember(id) { mutableStateOf(false) }
    var confirmDelete by remember(id) { mutableStateOf(false) }
    var busy by remember(id) { mutableStateOf(false) }

    LaunchedEffect(id, reload) {
        val r = CommunityApi.call(ctx, "GET", "/community/project/$id")
        if (r.ok && r.json != null) { p = r.json; status = r.json?.optString("status") ?: ""; prog = r.json?.optInt("progress") ?: 0 } else failed = true
    }

    LvSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 600.dp).verticalScroll(rememberScrollState())) {
            val q = p
            if (q == null) {
                BasicText(if (failed) "Could not open this project" else "Loading…", style = LvType.small.copy(color = c.grey))
            } else {
                val mine = q.optBoolean("mine")
                BasicText(q.optString("title"), style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
                BasicText(
                    q.optString("name").ifEmpty { "Learner" } + " · " + q.optString("status") + (if (q.optString("tech").isNotEmpty()) " · " + q.optString("tech") else ""),
                    style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 3.dp).lvClick(onClick = { onOpenUser(q.optString("uid")) })
                )
                Spacer(Modifier.height(10.dp))
                Meter(q.optInt("progress"))
                BasicText(
                    q.optInt("progress").toString() + "% done · " + (if (q.optBoolean("open")) "Open source" else "Private"),
                    style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 4.dp)
                )
                if (q.optString("link").isNotEmpty()) BasicText("Demo / link", style = LvType.label.copy(fontSize = 13.sp, color = c.orange), modifier = Modifier.padding(top = 4.dp).lvClick(onClick = { openUrl(ctx, q.optString("link")) }))
                if (q.optString("about").isNotEmpty()) BasicText(q.optString("about"), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(10.dp))
                if (!mine) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LvChip("🤝 Collaborate", on = true, onClick = { collab = true })
                        LvChip("✉️ Message owner", onClick = { onChat(q.optString("uid")) })
                    }
                } else {
                    Column(modifier = Modifier.fillMaxWidth().background(c.chip, RoundedCornerShape(18.dp)).padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (s in STATUSES) LvChip(s, on = status == s, onClick = { status = s })
                        }
                        BasicText("Progress: $prog%", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 8.dp))
                        ProgressBar(value = prog, onChange = { prog = it })
                        LvInput(value = body, onValueChange = { if (it.length <= 500) body = it }, placeholder = "What did you do today?")
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            LvChip(if (busy) "Posting…" else "Post update", on = true, enabled = !busy, onClick = {
                                busy = true
                                scope.launch {
                                    val r = CommunityApi.call(ctx, "POST", "/community/project/update", JSONObject().put("id", id).put("status", status).put("progress", prog).put("body", body.trim()))
                                    busy = false
                                    if (r.ok) { toast(ctx, "Updated"); body = ""; reload++; onChanged() } else toast(ctx, "Could not update, try again")
                                }
                            })
                            Spacer(Modifier.weight(1f))
                            LvChip("🗑 Delete", onClick = { confirmDelete = true })
                        }
                    }
                }
                BasicText("Updates", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
                val ups = jlist(q.optJSONArray("updates"))
                if (ups.isEmpty()) BasicText("No updates yet.", style = LvType.small.copy(color = c.grey))
                for (u in ups) {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BasicText(u.optString("body"), modifier = Modifier.weight(1f), style = LvType.body.copy(fontSize = 14.sp, color = c.ink))
                        BasicText(ago(u.optLong("at")), style = LvType.small.copy(color = c.grey))
                    }
                }
            }
        }
    }

    val q2 = p
    if (collab && q2 != null) CollabSheet(projectId = id, ownerUid = q2.optString("uid"), onDismiss = { collab = false }, onSent = { collab = false; onChat(q2.optString("uid")) })
    if (confirmDelete) {
        LvSheet(onDismiss = { confirmDelete = false }) {
            BasicText("Delete this project?", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(6.dp))
            BasicText("Its updates are removed too.", style = LvType.body.copy(fontSize = 14.sp, color = c.grey))
            Spacer(Modifier.height(14.dp))
            LvPill("Delete", modifier = Modifier.fillMaxWidth(), onClick = {
                confirmDelete = false
                scope.launch {
                    val r = CommunityApi.call(ctx, "DELETE", "/community/project/$id")
                    if (r.ok) { toast(ctx, "Deleted"); onChanged(); onDismiss() } else toast(ctx, "Could not delete")
                }
            })
            Spacer(Modifier.height(8.dp))
            LvPill("Cancel", onClick = { confirmDelete = false }, modifier = Modifier.fillMaxWidth(), secondary = true)
        }
    }
}

@Composable
private fun CollabSheet(projectId: String, ownerUid: String, onDismiss: () -> Unit, onSent: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LvSheet(onDismiss = onDismiss) {
        BasicText("Collaborate", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        BasicText("Tell the owner how you can help. They get it as a message.", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
        LvInput(value = note, onValueChange = { if (it.length <= 300) note = it }, placeholder = "I can help with the UI design…", singleLine = false, minHeight = 80.dp, maxLines = 5)
        Spacer(Modifier.height(12.dp))
        LvPill(if (busy) "Sending…" else "Send request", enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            busy = true
            scope.launch {
                val r = CommunityApi.call(ctx, "POST", "/community/collab", JSONObject().put("project_id", projectId).put("note", note.trim()))
                busy = false
                if (r.ok) { toast(ctx, "Request sent"); onSent() }
                else toast(ctx, when (r.error) {
                    "already_sent" -> "You already sent a request recently"
                    "own_project" -> "This is your project"
                    else -> "Could not send"
                })
            }
        })
    }
}

@Composable
private fun NewProjectSheet(onDismiss: () -> Unit, onCreated: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(STATUSES[0]) }
    var prog by remember { mutableStateOf(0) }
    var tech by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    LvSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 580.dp).verticalScroll(rememberScrollState())) {
            BasicText("New project", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(10.dp))
            LvInput(value = title, onValueChange = { if (it.length <= 80) title = it }, placeholder = "Project name")
            Spacer(Modifier.height(8.dp))
            LvInput(value = about, onValueChange = { if (it.length <= 1000) about = it }, placeholder = "What is it about?", singleLine = false, minHeight = 84.dp, maxLines = 6)
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in STATUSES) LvChip(s, on = status == s, onClick = { status = s })
            }
            BasicText("Progress: $prog%", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 10.dp))
            ProgressBar(value = prog, onChange = { prog = it })
            LvInput(value = tech, onValueChange = { if (it.length <= 100) tech = it }, placeholder = "Tech used (e.g. Kotlin, Notion)")
            Spacer(Modifier.height(8.dp))
            LvInput(value = link, onValueChange = { if (it.length <= 200) link = it }, placeholder = "Demo link (https://…)")
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LvChip("Open source", on = open, onClick = { open = true })
                LvChip("Private", on = !open, onClick = { open = false })
            }
            Spacer(Modifier.height(14.dp))
            LvPill(if (busy) "Saving…" else "Create", enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                busy = true
                scope.launch {
                    val body = JSONObject().put("title", title.trim()).put("about", about.trim()).put("status", status).put("progress", prog)
                        .put("tech", tech.trim()).put("link", link.trim()).put("open", open)
                    val r = CommunityApi.call(ctx, "POST", "/community/project", body)
                    busy = false
                    if (r.ok) { toast(ctx, "Project added"); onCreated() }
                    else toast(ctx, when (r.error) {
                        "bad_title" -> "Give it a name (3+ letters)"
                        "limit" -> "Project limit reached"
                        else -> "Could not save"
                    })
                }
            })
        }
    }
}

// ------------------------------------------------------------------ Champions

@Composable
fun ChampionsView(myUid: String, onOpenUser: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var cat by remember { mutableStateOf("") }
    var entering by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        failed = false
        val r = CommunityApi.call(ctx, "GET", "/community/champ")
        if (r.ok && r.json != null) data = r.json else failed = true
    }

    val d = data
    if (d == null) { Note(if (failed) "Could not load." else "Loading…"); if (failed) { Spacer(Modifier.height(8.dp)); LvChip("Retry", onClick = { reload++ }) }; return }
    val cats = ArrayList<String>()
    d.optJSONArray("cats")?.let { for (i in 0 until it.length()) cats.add(it.optString(i)) }
    val sel = if (cats.contains(cat)) cat else (cats.firstOrNull() ?: "")
    val entries = jlist(d.optJSONArray("entries")).filter { it.optString("cat") == sel }
    val myvotes = d.optJSONObject("myvotes")
    val voted = myvotes?.optString(sel).orEmpty().let { if (it == "null") "" else it }
    val daysLeft = d.optInt("daysLeft")

    GCard {
        BasicText("🏆 Championship", style = LvType.title.copy(fontSize = 20.sp, color = c.ink))
        BasicText(d.optString("month") + " · " + plural(daysLeft, "day", "days") + " left · one vote per category", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 3.dp))
        BasicText(
            "Enter a project in a category. Everyone gets one vote in each category. The most votes at month end makes that month's Verified Champion, and the trophy stays on the profile for good.",
            style = LvType.body.copy(fontSize = 13.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp)
        )
    }
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (x in cats) LvChip(x, on = x == sel, onClick = { cat = x })
    }
    Spacer(Modifier.height(10.dp))
    LvChip("Enter $sel", on = true, onClick = { entering = true })

    if (entries.isEmpty()) Note("No entries in $sel yet. Be the first.")
    entries.forEachIndexed { i, x ->
        key(x.optString("id")) {
            GCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BasicText((i + 1).toString(), style = LvType.title.copy(fontSize = 24.sp, color = c.ink), modifier = Modifier.width(30.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            BasicText(x.optString("title").ifEmpty { "Project" }, modifier = Modifier.weight(1f, fill = false), maxLines = 2, overflow = TextOverflow.Ellipsis, style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                            if (x.optString("status").isNotEmpty()) Badge(x.optString("status"))
                        }
                        BasicText(
                            "by " + x.optString("name").ifEmpty { "Learner" } + " · " + plural(x.optInt("votes"), "vote", "votes"),
                            style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 2.dp).lvClick(onClick = { onOpenUser(x.optString("uid")) })
                        )
                    }
                    val mineEntry = myUid.isNotEmpty() && x.optString("uid") == myUid
                    val isMyVote = voted.isNotEmpty() && voted == x.optString("id")
                    LvChip(
                        if (isMyVote) "Voted ✓" else if (mineEntry) "Yours" else "Vote", on = isMyVote,
                        enabled = voted.isEmpty() && !mineEntry,
                        onClick = {
                            scope.launch {
                                val r = CommunityApi.call(ctx, "POST", "/community/champ/vote", JSONObject().put("entry_id", x.optString("id")))
                                if (r.ok) { toast(ctx, "Vote counted"); reload++ }
                                else toast(ctx, when (r.error) {
                                    "already_voted" -> "You already voted in this category"
                                    "own_entry" -> "You cannot vote for your own project"
                                    else -> "Could not vote"
                                })
                            }
                        }
                    )
                }
            }
        }
    }
    val winners = jlist(d.optJSONArray("winners"))
    if (winners.isNotEmpty()) {
        BasicText("✅ Verified Champions, " + d.optString("winnersMonth"), style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 22.dp))
        for (w in winners) GCard {
            BasicText("🏅 " + w.optString("cat"), style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
            BasicText(
                w.optString("name").ifEmpty { "Learner" } + " · " + w.optString("title") + " · " + plural(w.optInt("votes"), "vote", "votes"),
                style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 2.dp).lvClick(onClick = { onOpenUser(w.optString("uid")) })
            )
        }
    }
    if (entering) EnterChampSheet(myUid = myUid, cat = sel, onDismiss = { entering = false }, onEntered = { entering = false; reload++ })
}

@Composable
private fun EnterChampSheet(myUid: String, cat: String, onDismiss: () -> Unit, onEntered: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var projects by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    LaunchedEffect(Unit) {
        val r = CommunityApi.call(ctx, "GET", "/community/projects?uid=$myUid")
        if (r.ok) projects = jlist(r.json?.optJSONArray("projects")) else failed = true
        loading = false
    }
    LvSheet(onDismiss = onDismiss) {
        BasicText("Enter $cat", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        Column(modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (loading) BasicText("Loading your projects…", style = LvType.small.copy(color = c.grey))
            else if (failed) BasicText("Could not load", style = LvType.small.copy(color = c.grey))
            else if (projects.isEmpty()) BasicText("You need a project first. Add one in the Projects tab.", style = LvType.small.copy(color = c.grey))
            else {
                BasicText("Pick the project to enter. You can enter up to 3 categories a month.", style = LvType.small.copy(color = c.grey))
                for (p in projects) LvPill(p.optString("title") + " · " + p.optString("status"), secondary = true, modifier = Modifier.fillMaxWidth(), onClick = {
                    scope.launch {
                        val r = CommunityApi.call(ctx, "POST", "/community/champ/enter", JSONObject().put("project_id", p.optString("id")).put("cat", cat))
                        if (r.ok) { toast(ctx, "Entered"); onEntered() }
                        else toast(ctx, when (r.error) {
                            "already_entered" -> "You already entered this category"
                            "limit" -> "Up to 3 entries a month"
                            else -> "Could not enter"
                        })
                    }
                })
            }
        }
    }
}

// ------------------------------------------------------------------ Tools

@Composable
fun ToolsView() {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cat by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var list by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    var showNew by remember { mutableStateOf(false) }

    LaunchedEffect(cat, query, reload) {
        delay(if (query.isEmpty()) 0L else 350L)   // wait for the typing to pause, like the old page (350 ms)
        loading = true; failed = false
        val q = "/community/tools?cat=" + URLEncoder.encode(cat, "UTF-8") + "&q=" + URLEncoder.encode(query.trim(), "UTF-8")
        val r = CommunityApi.call(ctx, "GET", q)
        if (r.ok) list = jlist(r.json?.optJSONArray("tools")) else failed = true
        loading = false
    }

    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LvChip("All", on = cat.isEmpty(), onClick = { cat = "" })
        for (x in TOOL_CATS) LvChip(x, on = cat == x, onClick = { cat = x })
    }
    Spacer(Modifier.height(10.dp))
    LvInput(value = query, onValueChange = { if (it.length <= 40) query = it }, placeholder = "Search tools", minHeight = 44.dp)
    Spacer(Modifier.height(8.dp))
    LvChip("+ Add a tool", on = true, onClick = { showNew = true })

    if (loading && list.isEmpty()) Note("Loading…")
    else if (failed) { Note("Could not load."); Spacer(Modifier.height(8.dp)); LvChip("Retry", onClick = { reload++ }) }
    else if (list.isEmpty()) Note("No tools here yet. Add the first one.")
    else for (t in list) key(t.optString("id")) {
        GCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(t.optString("title"), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = LvType.title.copy(fontSize = 18.sp, color = c.ink))
                Badge(t.optString("category"))
            }
            if (t.optString("about").isNotEmpty()) BasicText(t.optString("about"), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BasicText("Open link", style = LvType.label.copy(fontSize = 13.sp, color = c.orange), modifier = Modifier.lvClick(onClick = { openUrl(ctx, t.optString("link")) }))
                BasicText("by " + t.optString("name").ifEmpty { "Learner" }, style = LvType.small.copy(color = c.grey), modifier = Modifier.weight(1f))
                if (t.optBoolean("mine")) LvChip("🗑", onClick = {
                    scope.launch {
                        val r = CommunityApi.call(ctx, "DELETE", "/community/tool/" + t.optString("id"))
                        if (r.ok) reload++ else toast(ctx, "Could not delete")
                    }
                })
            }
        }
    }
    if (showNew) NewToolSheet(onDismiss = { showNew = false }, onAdded = { showNew = false; reload++ })
}

@Composable
private fun NewToolSheet(onDismiss: () -> Unit, onAdded: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(TOOL_CATS[0]) }
    var link by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LvSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            BasicText("Add a tool", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(10.dp))
            LvInput(value = title, onValueChange = { if (it.length <= 60) title = it }, placeholder = "Tool name")
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (x in TOOL_CATS) LvChip(x, on = cat == x, onClick = { cat = x })
            }
            Spacer(Modifier.height(10.dp))
            LvInput(value = link, onValueChange = { if (it.length <= 200) link = it }, placeholder = "Link (https://…)")
            Spacer(Modifier.height(8.dp))
            LvInput(value = about, onValueChange = { if (it.length <= 200) about = it }, placeholder = "What is it good for?")
            Spacer(Modifier.height(14.dp))
            LvPill(if (busy) "Adding…" else "Add", enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                busy = true
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/tool", JSONObject().put("title", title.trim()).put("category", cat).put("link", link.trim()).put("about", about.trim()))
                    busy = false
                    if (r.ok) { toast(ctx, "Tool added"); onAdded() }
                    else toast(ctx, if (r.error == "daily_limit") "Daily limit reached" else "Add a name and an https:// link")
                }
            })
        }
    }
}
