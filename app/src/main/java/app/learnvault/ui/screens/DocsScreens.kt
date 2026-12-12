package app.learnvault.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.ItemsRepo
import app.learnvault.data.NotesRepo
import app.learnvault.data.Repo
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvEmpty
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvThumb
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.dayLabel
import app.learnvault.ui.components.human
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.platformColor
import app.learnvault.ui.components.ratingColor
import app.learnvault.ui.components.ratingLabel
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject

private val KINDS = listOf("Videos" to 0, "Shorts" to 2, "Reels" to 1)

@Composable
fun AllNotesScreen(onPage: (String) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    val docs = remember(items, state.notes) { NotesRepo.docs(items, state.notes) }
    val counts = remember(docs) { NotesRepo.tagCounts(docs) }
    var selected by remember { mutableStateOf(setOf<String>()) }
    var manage by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var askDelete by remember { mutableStateOf<String?>(null) }

    val filtered = if (selected.isEmpty()) docs else docs.filter { d -> selected.all { d.tags.contains(it) } }
    val pinned = filtered.filter { it.pinned }
    val rest = filtered.filter { !it.pinned }

    LvScreen {
        LvTopBar("Notes", onBack = onBack, serif = true, titleSize = 28)
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(
                "${docs.size} notes · ${docs.count { it.pinned }} pinned",
                style = LvType.small.copy(color = LvTheme.colors.grey),
                modifier = Modifier.weight(1f)
            )
            if (counts.isNotEmpty()) {
                LvChip("Manage tags", onClick = { manage = true })
            }
        }
        if (counts.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                counts.take(20).forEach { (tag, n) ->
                    LvChip("#$tag · $n", onClick = {
                        selected = if (selected.contains(tag)) selected - tag else selected + tag
                    }, on = selected.contains(tag))
                }
                if (selected.isNotEmpty()) LvChip("Clear tags", onClick = { selected = emptySet() }, on = true)
            }
        }

        if (filtered.isEmpty()) {
            if (selected.isNotEmpty()) {
                LvEmpty("No notes with " + selected.map { "#$it" }.joinToString(" + ") + ".")
            } else {
                LvEmpty("No notes yet. Count a video, or tap “+ Write a note” on the Notes tab.")
            }
        } else {
            if (pinned.isNotEmpty()) {
                BasicText(
                    "Pinned",
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink),
                    modifier = Modifier.padding(top = 6.dp, bottom = 8.dp, start = 2.dp)
                )
                pinned.forEach { d -> DocRow(d, onOpen = { openDoc(d, onPage) }, onPin = { togglePin(d) }) }
            }
            if (rest.isNotEmpty()) {
                if (pinned.isNotEmpty()) {
                    BasicText(
                        "All notes",
                        style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink),
                        modifier = Modifier.padding(top = 18.dp, bottom = 8.dp, start = 2.dp)
                    )
                }
                rest.forEach { d -> DocRow(d, onOpen = { openDoc(d, onPage) }, onPin = { togglePin(d) }) }
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (manage) {
        LvSheet({ manage = false; renaming = null; askDelete = null }) {
            val ren = renaming
            val del = askDelete
            if (ren != null) {
                BasicText("Rename tag", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
                BasicText(
                    "#$ren will change on every note.",
                    style = LvType.small.copy(color = LvTheme.colors.grey),
                    modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
                )
                LvInput(renameText, { renameText = it }, placeholder = "Tag name")
                LvPill("Save", {
                    val nn = NotesRepo.normTag(renameText)
                    if (nn.isBlank()) { toast(ctx, "Write a tag name") }
                    else {
                        val n = renameTag(ctx, ren, nn)
                        selected = selected.map { if (it == ren) nn else it }.toSet()
                        renaming = null; manage = false
                        toast(ctx, "Tag renamed")
                    }
                }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                LvPill("Back", { renaming = null }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
            } else if (del != null) {
                BasicText("Delete tag #$del?", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
                BasicText(
                    "It will be removed from every note. The notes stay.",
                    style = LvType.small.copy(color = LvTheme.colors.grey),
                    modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
                )
                LvPill("Delete", {
                    deleteTag(ctx, del)
                    selected = selected - del
                    askDelete = null; manage = false
                    toast(ctx, "Tag deleted")
                }, modifier = Modifier.fillMaxWidth())
                LvPill("Cancel", { askDelete = null }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
            } else {
                BasicText("Tags", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
                BasicText(
                    "Rename or delete a tag on every note at once. The notes themselves stay.",
                    style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 19.sp),
                    modifier = Modifier.padding(top = 8.dp, bottom = 10.dp)
                )
                if (counts.isEmpty()) {
                    LvEmpty("No tags yet. Type tags in a note (separate with commas).")
                } else {
                    counts.forEach { (tag, n) ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BasicText(
                                "#$tag",
                                style = LvType.strong.copy(fontSize = 14.sp, color = LvTheme.colors.ink),
                                modifier = Modifier.weight(1f)
                            )
                            BasicText("$n", style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey))
                            LvChip("Rename", onClick = { renaming = tag; renameText = tag })
                            LvChip("Delete", onClick = { askDelete = tag })
                        }
                    }
                }
                LvPill("Close", { manage = false }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp), secondary = true)
            }
        }
    }
}

@Composable
fun TopicsScreen(onPage: (String) -> Unit, onBack: () -> Unit) {
    val items by ItemsRepo.items.collectAsState()
    var openTopic by remember { mutableStateOf(ScreenState.topic) }
    var sort by remember { mutableStateOf("most") }
    var sortOpen by remember { mutableStateOf(false) }

    val groups = remember(items) {
        val map = LinkedHashMap<String, Pair<String, MutableList<JSONObject>>>()
        items.forEach { x ->
            val raw = x.optString("topic").trim()
            if (raw.isNotEmpty()) {
                val key = raw.lowercase()
                val e = map[key]
                if (e == null) map[key] = raw to mutableListOf(x) else e.second.add(x)
            }
        }
        map.values.map { (name, list) -> name to list.sortedByDescending { it.optLong("t", 0L) } }
    }
    val sorted = remember(groups, sort) {
        when (sort) {
            "az" -> groups.sortedBy { it.first.lowercase() }
            "new" -> groups.sortedByDescending { (_, list) -> list.maxOfOrNull { it.optLong("t", 0L) } ?: 0L }
            else -> groups.sortedWith(compareByDescending<Pair<String, List<JSONObject>>> { it.second.size }
                .thenByDescending { (_, list) -> list.maxOfOrNull { it.optLong("t", 0L) } ?: 0L })
        }
    }

    LvScreen {
        LvTopBar("Topics", onBack = onBack, serif = true, titleSize = 28, actions = {
            if (openTopic.isBlank()) LvCircleButton("dots", { sortOpen = true }, description = "Sort topics")
        })
        if (openTopic.isNotBlank()) {
            val entry = groups.firstOrNull { it.first.equals(openTopic, ignoreCase = true) }
            LvChip("← All topics", onClick = { openTopic = ""; ScreenState.topic = "" })
            BasicText(
                entry?.first ?: openTopic,
                style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 26.sp, color = LvTheme.colors.ink),
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
            )
            BasicText(
                "${entry?.second?.size ?: 0} watched",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            entry?.second?.forEach { x -> VidRow(x) { openItem(x, onPage) } }
        } else if (sorted.isEmpty()) {
            LvEmpty("No topics yet. A topic appears when a note is written for a video. Add your Gemini key in Settings, then count a video.")
        } else {
            BasicText(
                "${sorted.size} topics from the videos you counted. Tap one to see which videos.",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            sorted.forEach { (name, list) ->
                val good = list.count { it.optInt("cls", 1) == 0 }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).lvClick {
                        openTopic = name; ScreenState.topic = name
                    }.background(LvTheme.colors.card, RoundedCornerShape(22.dp))
                        .border(1.dp, LvTheme.colors.line, RoundedCornerShape(22.dp))
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(LvTheme.colors.chip),
                        contentAlignment = Alignment.Center
                    ) { LvIcon("folder", size = 20.dp, tint = LvTheme.colors.sky) }
                    Column(Modifier.weight(1f)) {
                        BasicText(name, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 19.sp, color = LvTheme.colors.ink))
                        BasicText(
                            "${list.size}" + (if (list.size == 1) " video" else " videos") + " · $good good",
                            style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey)
                        )
                    }
                    LvIcon("chev", size = 18.dp, tint = LvTheme.colors.grey)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (sortOpen) {
        LvSheet({ sortOpen = false }) {
            BasicText("Topics", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 22.sp, color = LvTheme.colors.ink))
            LvPill("Open all topics", { sortOpen = false }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), secondary = true)
            BasicText(
                "Sort by",
                style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey),
                modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
            )
            listOf("most" to "Most notes", "new" to "Newest", "az" to "A to Z").forEach { (k, label) ->
                BasicText(
                    label + (if (sort == k) "  ✓" else ""),
                    modifier = Modifier.fillMaxWidth().lvClick { sort = k; sortOpen = false }.padding(vertical = 11.dp),
                    style = LvType.body.copy(fontSize = 15.sp, color = LvTheme.colors.ink)
                )
            }
            LvPill("Close", { sortOpen = false }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), secondary = true)
        }
    }
}

@Composable
fun VidsScreen(onPage: (String) -> Unit, onBack: () -> Unit) {
    val items by ItemsRepo.items.collectAsState()
    var vf by remember { mutableStateOf(ScreenState.vidsFilter) }
    val all = remember(items) { items.sortedByDescending { it.optLong("t", 0L) } }
    val cnt = remember(all) {
        val c = IntArray(3)
        all.forEach { c[it.optInt("cls", 1).coerceIn(0, 2)]++ }
        c
    }
    val list = if (vf < 0) all else all.filter { it.optInt("cls", 1) == vf }

    LvScreen {
        LvTopBar("Videos watched", onBack = onBack, serif = true, titleSize = 28)
        BasicText(
            "${all.size} counted so far. Tap one to open its note.",
            style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey),
            modifier = Modifier.padding(bottom = 10.dp)
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LvChip("All · ${all.size}", onClick = { vf = -1; ScreenState.vidsFilter = -1 }, on = vf < 0)
            listOf(0, 1, 2).forEach { i ->
                LvChip(
                    ratingLabel(i) + " · ${cnt[i]}",
                    onClick = { vf = i; ScreenState.vidsFilter = i },
                    on = vf == i,
                    dot = ratingColor(i)
                )
            }
        }
        if (list.isEmpty()) {
            LvEmpty("Nothing here yet. Share a video link to LearnVault, or tap ✦ then the link icon.")
        } else {
            var last = ""
            list.forEach { x ->
                val d = dayLabel(x.optLong("t", 0L))
                if (d != last) {
                    last = d
                    BasicText(
                        d,
                        style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 19.sp, color = LvTheme.colors.ink),
                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp, start = 2.dp)
                    )
                }
                VidRow(x) { openItem(x, onPage) }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun AppfScreen(onPage: (String) -> Unit, onBack: () -> Unit) {
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    val platform = ScreenState.appfPlatform
    var kind by remember { mutableStateOf(ScreenState.appfKind) }
    val my = platform == "\u0000my" || platform == "My notes"
    val its = remember(items, platform) { items.filter { it.optString("platform").ifBlank { "Other" } == platform } }

    LvScreen {
        LvTopBar("Library", onBack = onBack, serif = true, titleSize = 28)
        if (my) {
            BasicText(
                "My notes",
                style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink),
                modifier = Modifier.padding(bottom = 10.dp)
            )
            val notes = remember(state.notes) {
                val out = ArrayList<JSONObject>()
                for (i in 0 until state.notes.length()) state.notes.optJSONObject(i)?.let { out.add(it) }
                out.sortedByDescending { it.optLong("t", 0L) }
            }
            if (notes.isEmpty()) LvEmpty("Nothing here yet.")
            notes.forEach { n ->
                SmallDocRow("Note", n.optLong("t", 0L), n.optString("title").ifBlank { "Untitled" }, n.optBoolean("fav")) {
                    ScreenState.noteId = n.optString("id"); ScreenState.noteCreate = false; onPage("note")
                }
            }
        } else if (kind == null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                Box(
                    Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(platformColor(platform)),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        (platform.firstOrNull() ?: '?').uppercase(),
                        style = LvType.strong.copy(fontSize = 18.sp, color = Color.White)
                    )
                }
                BasicText(platform, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
            }
            val shown = KINDS.filter { (_, k) -> its.any { it.optInt("kind", 0) == k } }
            if (shown.isEmpty()) {
                BasicText("Nothing here yet.", style = LvType.small.copy(color = LvTheme.colors.grey))
            }
            shown.forEach { (name, k) ->
                val n = its.count { it.optInt("kind", 0) == k }
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 10.dp).lvClick { kind = k; ScreenState.appfKind = k }
                        .background(LvTheme.colors.card, RoundedCornerShape(22.dp))
                        .border(1.dp, LvTheme.colors.line, RoundedCornerShape(22.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    LvIcon("folder", size = 28.dp, tint = LvTheme.colors.ink)
                    Column(Modifier.weight(1f)) {
                        BasicText(name, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 19.sp, color = LvTheme.colors.ink))
                        BasicText("$n note" + (if (n == 1) "" else "s"), style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey))
                    }
                    BasicText("›", style = LvType.body.copy(fontSize = 20.sp, color = LvTheme.colors.grey))
                }
            }
        } else {
            val k = kind ?: 0
            LvChip("‹ $platform", onClick = { kind = null; ScreenState.appfKind = null })
            BasicText(
                KINDS.firstOrNull { it.second == k }?.first ?: "Videos",
                style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 22.sp, color = LvTheme.colors.ink),
                modifier = Modifier.padding(top = 10.dp, bottom = 8.dp)
            )
            its.filter { it.optInt("kind", 0) == k }.sortedByDescending { it.optLong("t", 0L) }.forEach { x ->
                SmallDocRow(NotesRepo.labelOf(x.optInt("cls", 1)), x.optLong("t", 0L), x.optString("title").ifBlank { x.optString("platform") }, x.optBoolean("fav")) {
                    openItem(x, onPage)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun DocRow(d: NotesRepo.Doc, onOpen: () -> Unit, onPin: () -> Unit) {
    val c = LvTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .background(c.card, RoundedCornerShape(22.dp)).border(1.dp, c.line, RoundedCornerShape(22.dp))
            .padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).lvClick(onClick = onOpen)) {
            BasicText(
                d.sub + " · " + human(d.t) + (if (d.fav) " · ★" else "") + (if (d.pinned) " · Pinned" else ""),
                style = LvType.small.copy(fontSize = 11.sp, color = c.grey)
            )
            BasicText(
                d.title.ifBlank { "Untitled" },
                style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 18.sp, color = c.ink),
                modifier = Modifier.padding(top = 2.dp)
            )
            if (d.folder.isNotBlank() || d.tags.isNotEmpty()) {
                BasicText(
                    listOf(d.folder, NotesRepo.tagStr(d.tags)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = LvType.small.copy(fontSize = 12.sp, color = c.grey),
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        LvCircleButton("pin", onPin, size = 32.dp, border = false, bg = Color.Transparent, tint = if (d.pinned) c.orange else c.grey)
    }
}

@Composable
private fun SmallDocRow(type: String, t: Long, title: String, fav: Boolean, onClick: () -> Unit) {
    val c = LvTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).lvClick(onClick = onClick)
            .background(c.card, RoundedCornerShape(22.dp)).border(1.dp, c.line, RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        BasicText(
            type + " · " + human(t) + (if (fav) " · ★" else ""),
            style = LvType.small.copy(fontSize = 11.sp, color = c.grey)
        )
        BasicText(
            title.ifBlank { "Untitled" },
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 18.sp, color = c.ink),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun VidRow(x: JSONObject, onClick: () -> Unit) {
    val c = LvTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).lvClick(onClick = onClick)
            .background(c.card, RoundedCornerShape(22.dp)).border(1.dp, c.line, RoundedCornerShape(22.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LvThumb(x)
        Column(Modifier.weight(1f)) {
            BasicText(
                x.optString("platform") + " · " + NotesRepo.kindOf(x) + " · " + human(x.optLong("t", 0L)),
                style = LvType.small.copy(fontSize = 11.sp, color = c.grey),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            BasicText(
                x.optString("title").ifBlank { x.optString("platform") },
                style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 18.sp, color = c.ink),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
            if (x.optString("topic").isNotBlank()) {
                BasicText(
                    x.optString("topic"),
                    style = LvType.small.copy(fontSize = 12.sp, color = c.grey),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(percent = 50)).background(ratingColor(x.optInt("cls", 1))))
    }
}

private fun openItem(x: JSONObject, onPage: (String) -> Unit) {
    ScreenState.curId = x.optString("id")
    onPage("item")
}

private fun openDoc(d: NotesRepo.Doc, onPage: (String) -> Unit) {
    if (d.k == "note") {
        ScreenState.noteId = d.id; ScreenState.noteCreate = false; onPage("note")
    } else {
        ScreenState.curId = d.id; onPage("item")
    }
}

private fun togglePin(d: NotesRepo.Doc) {
    if (d.k == "note") {
        Repo.update { st -> NotesRepo.toggleNoteFlag(st, d.id, "pinned") }
    } else {
        ItemsRepo.update(d.id, JSONObject().put("pinned", !d.pinned))
    }
}

private fun renameTag(ctx: Context, old: String, new: String): Int {
    var changed = 0
    Repo.update { st ->
        val notes = JSONArray(st.notes.toString())
        for (i in 0 until notes.length()) {
            val n = notes.optJSONObject(i) ?: continue
            val tags = NotesRepo.tagsOf(n).toMutableList()
            val idx = tags.indexOf(old)
            if (idx >= 0) {
                tags.removeAt(idx)
                if (!tags.contains(new)) tags.add(new)
                n.put("tags", NotesRepo.tagJson(tags))
                changed++
            }
        }
        st.copy(notes = notes)
    }
    ItemsRepo.items.value.forEach { x ->
        val tags = NotesRepo.tagsOf(x).toMutableList()
        val idx = tags.indexOf(old)
        if (idx >= 0) {
            tags.removeAt(idx)
            if (!tags.contains(new)) tags.add(new)
            ItemsRepo.update(x.optString("id"), JSONObject().put("tags", NotesRepo.tagJson(tags)))
            changed++
        }
    }
    return changed
}

private fun deleteTag(ctx: Context, tag: String) {
    Repo.update { st ->
        val notes = JSONArray(st.notes.toString())
        for (i in 0 until notes.length()) {
            val n = notes.optJSONObject(i) ?: continue
            val tags = NotesRepo.tagsOf(n)
            if (tags.contains(tag)) n.put("tags", NotesRepo.tagJson(tags.filter { it != tag }))
        }
        st.copy(notes = notes)
    }
    ItemsRepo.items.value.forEach { x ->
        val tags = NotesRepo.tagsOf(x)
        if (tags.contains(tag)) ItemsRepo.update(x.optString("id"), JSONObject().put("tags", NotesRepo.tagJson(tags.filter { it != tag })))
    }
}
