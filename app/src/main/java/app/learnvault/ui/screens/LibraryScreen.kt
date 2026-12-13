package app.learnvault.ui.screens

import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.learnvault.ui.components.LvEmpty
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvThumb
import app.learnvault.ui.components.human
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.ratingColor
import app.learnvault.ui.components.ratingLabel
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone


@Composable
fun LibraryScreen(onPage: (String) -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var day by remember { mutableIntStateOf(6) }
    var folders by remember { mutableStateOf(ScreenState.libraryFolders) }
    var deleteId by remember { mutableStateOf<String?>(null) }

    val docs = remember(items, state.notes) { NotesRepo.docs(items, state.notes) }
    val labels = remember(docs) { NotesRepo.topLabels(docs) }
    val zone = TimeZone.getDefault()
    val now = System.currentTimeMillis()
    val startToday = remember(now / 60000) { midnight(now, zone) }
    val dayStart = startToday - (6 - day) * 86400000L
    val dayEnd = dayStart + 86400000L
    val dayItems = remember(items, dayStart) {
        items.filter { it.optLong("t", 0L) in dayStart until dayEnd }.sortedByDescending { it.optLong("t", 0L) }
    }
    val week = remember(items) {
        val arr = IntArray(3)
        val today = midnight(now, zone)
        for (i in 6 downTo 0) {
            val a = today - i * 86400000L
            val b = a + 86400000L
            items.forEach {
                val t = it.optLong("t", 0L)
                if (t in a until b) arr[it.optInt("cls", 1).coerceIn(0, 2)]++
            }
        }
        arr
    }

    val searching = query.trim().isNotEmpty()
    val results = remember(docs, query) { searchDocs(docs, query) }

    LvScreen {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    "Library",
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 32.sp, color = LvTheme.colors.ink)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LvCircleButton("star", { query = "★" }, description = "Favourites")
                LvCircleButton("plus", { ScreenState.noteId = null; ScreenState.noteCreate = true; onPage("note") }, description = "Write a note")
                LvCircleButton("set", onSettings, description = "Settings")
            }
        }

        SearchBar(query, { query = it })
        if (labels.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                labels.forEach { label ->
                    LvChip(label, onClick = { query = label })
                }
            }
        }

        if (searching) {
            if (results.isEmpty()) {
                LvEmpty("Nothing found for “${query.trim()}”.")
            } else {
                results.forEach { d ->
                    NoteRow(d, onOpen = { openDoc(d, onPage) }, onPin = { togglePin(d) })
                }
            }
            return@LvScreen
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in 0..6) {
                val t = startToday - (6 - i) * 86400000L
                val label = if (i == 6) "Today" else SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(t))
                LvChip(label, onClick = { day = i }, on = day == i)
            }
        }

        val dayLabel = if (day == 6) "Today" else SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(dayStart))
        val dayCounts = intArrayOf(
            dayItems.count { it.optInt("cls", 1) == 0 },
            dayItems.count { it.optInt("cls", 1) == 1 },
            dayItems.count { it.optInt("cls", 1) == 2 }
        )
        Box(Modifier.padding(top = 8.dp)) { MixCard(dayLabel, dayCounts) }

        BasicText(
            "Watched as",
            style = LvType.body.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = 18.sp, color = LvTheme.colors.ink),
            modifier = Modifier.padding(start = 2.dp, top = 16.dp, bottom = 8.dp)
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple("Videos", "vid", 0), Triple("Reels", "reel", 1), Triple("Shorts", "short", 2)).forEach { (name, icon, kind) ->
                LvCard(modifier = Modifier.weight(1f), padding = 0.dp, onClick = { onPage("vids") }) {
                    Column(Modifier.padding(horizontal = 11.dp, vertical = 9.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(30.dp).clip(CircleShape).background(LvTheme.colors.bar),
                                contentAlignment = Alignment.Center
                            ) { LvIcon(icon, size = 16.dp, tint = LvTheme.colors.orange) }
                            BasicText(name, style = LvType.small.copy(fontSize = 11.sp, color = LvTheme.colors.grey), maxLines = 1)
                        }
                        BasicText(
                            dayItems.count { it.optInt("kind", 0) == kind }.toString(),
                            style = LvType.body.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 31.sp, color = LvTheme.colors.ink),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ExportChip("Export this day · " + state.cfgString("fmt", "PDF"), Modifier.weight(1f)) {
                export(ctx, state, dayItems, notesIn(state, dayStart, dayEnd), ExportDocs.dayTitle(dayStart), onPage)
            }
            ExportChip("Export everything", Modifier.weight(1f)) {
                export(ctx, state, items, notesAll(state), ExportDocs.nowTitle(), onPage)
            }
        }

        Row(Modifier.padding(top = if (folders) 24.dp else 10.dp, bottom = if (folders) 10.dp else 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip("Folders", onClick = { folders = true; ScreenState.libraryFolders = true }, on = folders)
            LvChip("All notes", onClick = { folders = false; ScreenState.libraryFolders = false }, on = !folders)
        }

        if (folders) {
            val groups = items.groupBy { it.optString("platform").ifBlank { "Other" } }
                .toList()
                .sortedByDescending { (_, list) -> list.maxOfOrNull { it.optLong("t", 0L) } ?: 0L }
            if (groups.isEmpty()) {
                LvCard(modifier = Modifier.padding(top = 14.dp), padding = 16.dp) {
                    BasicText("Make your first note", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink))
                    BasicText(
                        "Share any video link to LearnVault, or tap the orange ✦ button and paste a link. Your note is ready in about a minute.",
                        style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 20.sp),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    LvPill("See an example note first", {
                        when (LinkFlow.addSample(ctx)) {
                            "ok", "dup" -> { LinkFlow.markSampleSeen(ctx); toast(ctx, "Your note is being written. Open Library in a minute") }
                            "nokey" -> toast(ctx, "Add your Gemini key in Settings first")
                            "wifi" -> toast(ctx, "Connect to the internet first")
                        }
                    }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                }
            } else {
                groups.forEach { (platform, list) ->
                    FolderRow(platform, list.size) {
                        ScreenState.appfPlatform = platform
                        ScreenState.appfKind = null
                        onPage("appf")
                    }
                }
            }
        }

        if (!folders) {
        BasicText(
            "What you watched",
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink),
            modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)
        )
        LvCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
          Column(Modifier.padding(vertical = 6.dp)) {
            if (dayItems.isEmpty()) {
                BasicText(
                    "Nothing yet. Share a video link to LearnVault, or tap ✦ then the link icon.",
                    style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                )
            } else {
                dayItems.forEachIndexed { i, x ->
                    if (i > 0) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(LvTheme.colors.line))
                    }
                    WatchedRow(x,
                        onOpen = { ScreenState.curId = x.optString("id"); onPage("item") },
                        onRate = {
                            ItemsRepo.setClass(x.optString("id"), (x.optInt("cls", 1) + 1) % 3)
                        },
                        onDelete = { deleteId = x.optString("id") }
                    )
                }
            }
          }
        }
        }

        BasicText(
            "Saved notes",
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink),
            modifier = Modifier.padding(top = 24.dp, bottom = 10.dp)
        )
        val notes = notesList(state.notes)
        if (notes.isEmpty()) {
            BasicText(
                "No notes yet. Tap the orange ✦ button, then “Write note”.",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey)
            )
        } else {
            val pinned = notes.filter { it.optBoolean("pinned", false) }
            val rest = notes.filter { !it.optBoolean("pinned", false) }
            if (pinned.isNotEmpty()) {
                BasicText(
                    "Pinned",
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = LvTheme.colors.ink),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                pinned.forEach { NoteCard(it, onPage) }
            }
            if (pinned.isNotEmpty() && rest.isNotEmpty()) {
                BasicText(
                    "All notes",
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = LvTheme.colors.ink),
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp)
                )
            }
            rest.forEach { NoteCard(it, onPage) }
        }
        Spacer(Modifier.height(10.dp))
    }

    if (deleteId != null) {
        LvSheet({ deleteId = null }) {
            BasicText("Remove this item?", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
            BasicText(
                "It will be removed from your counts.",
                style = LvType.small.copy(color = LvTheme.colors.grey),
                modifier = Modifier.padding(top = 8.dp, bottom = 16.dp)
            )
            LvPill("Remove", {
                deleteId?.let { ItemsRepo.delete(it) }
                deleteId = null
            }, modifier = Modifier.fillMaxWidth())
            LvPill("Cancel", { deleteId = null }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }
}

@Composable
private fun SearchBar(q: String, onChange: (String) -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    var focused by remember { mutableStateOf(false) }
    // input { background:var(--chip); border:1px solid var(--line); radius 999; padding 13px 18px }  focus: border orange
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp)
            .background(c.chip, shape).border(1.dp, if (focused) c.orange else c.line, shape)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        BasicTextField(
            value = q,
            onValueChange = onChange,
            modifier = Modifier.weight(1f).onFocusChanged { focused = it.isFocused },
            singleLine = true,
            textStyle = LvType.body.copy(fontSize = 15.sp, color = c.ink),
            cursorBrush = SolidColor(c.orange),
            decorationBox = { inner ->
                Box {
                    if (q.isEmpty()) BasicText("Search notes, topics, tags…", style = LvType.body.copy(fontSize = 15.sp, color = c.grey))
                    inner()
                }
            }
        )
        if (q.isNotEmpty()) {
            LvIcon("x", size = 16.dp, tint = c.grey, modifier = Modifier.lvClick { onChange("") })
        }
    }
}

@Composable
private fun MixCard(sub: String, counts: IntArray) {
    val c = LvTheme.colors
    val total = (counts[0] + counts[1] + counts[2]).coerceAtLeast(1)
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier.fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line, shape)
    ) {
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color.Transparent, Color(0x40FFD9C0)))))
        Column(Modifier.padding(16.dp)) {
            BasicText("Your Video Mix", style = LvType.body.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = 20.sp, color = c.ink))
            BasicText(sub, style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(bottom = 12.dp))
            val soft = listOf(c.gs, c.ms, c.us)
            listOf("Good", "Medium", "Useless").forEachIndexed { i, label ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText(label, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                    BasicText(
                        counts[i].toString() + (if (counts[i] == 1) " video" else " videos"),
                        style = LvType.body.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = c.ink)
                    )
                }
                Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp).height(5.dp).clip(RoundedCornerShape(5.dp)).background(c.bar)) {
                    Box(
                        Modifier.fillMaxWidth(counts[i].toFloat() / total).height(5.dp)
                            .clip(RoundedCornerShape(5.dp)).background(soft[i])
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderRow(platform: String, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LvTheme.colors
    LvCard(modifier = modifier.fillMaxWidth().padding(bottom = 10.dp), padding = 0.dp, onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PlatformBadge(platform, 44.dp)
            Column(Modifier.weight(1f)) {
                BasicText(platform, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = 19.sp, color = c.ink))
                BasicText("$count note" + (if (count == 1) "" else "s"), style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
            }
            BasicText("›", style = LvType.body.copy(fontSize = 15.sp, color = c.grey))
        }
    }
}

@Composable
fun PlatformBadge(platform: String, size: androidx.compose.ui.unit.Dp = 44.dp) {
    app.learnvault.ui.components.LvPlatformIcon(platform, size)
}

@Composable
private fun WatchedRow(item: JSONObject, onOpen: () -> Unit, onRate: () -> Unit, onDelete: () -> Unit) {
    val c = LvTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LvThumb(item)
        Column(Modifier.weight(1f).lvClick(onClick = onOpen)) {
            BasicText(
                item.optString("title").ifBlank { item.optString("platform") },
                style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = c.ink),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            BasicText(
                kindSingular(item) + " · " + timeOf(item.optLong("t", 0L)) + (item.optString("topic").takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""),
                style = LvType.small.copy(fontSize = 11.sp, color = c.grey),
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val sum = item.optString("why").ifBlank { item.optString("summary") }
            if (sum.isNotBlank()) {
                BasicText(
                    sum,
                    style = LvType.small.copy(fontSize = 12.sp, color = c.grey, lineHeight = 16.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
        Row(
            Modifier.lvClick(onClick = onRate),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(Modifier.size(7.dp).clip(RoundedCornerShape(percent = 50)).background(ratingColor(item.optInt("cls", 1))))
            BasicText(ratingLabel(item.optInt("cls", 1)), style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
        }
        LvIcon("trash", size = 16.dp, tint = c.grey, modifier = Modifier.padding(start = 6.dp).lvClick(onClick = onDelete))
    }
}

private fun kindSingular(item: JSONObject): String = when (item.optInt("kind", 0)) {
    1 -> "Reel"
    2 -> "Short"
    else -> "Video"
}

@Composable
private fun NoteCard(n: JSONObject, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val tags = NotesRepo.tagsOf(n)
    val meta = buildString {
        append(human(n.optLong("t", 0L)))
        if (n.optBoolean("fav")) append(" · ★")
        if (n.optBoolean("pinned")) append(" · Pinned")
        if (n.optString("folder").isNotBlank()) append(" · ").append(n.optString("folder"))
        if (tags.isNotEmpty()) append(" · ").append(NotesRepo.tagStr(tags))
    }
    LvCard(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp), padding = 16.dp) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(
                Modifier.weight(1f).lvClick {
                    ScreenState.noteId = n.optString("id"); ScreenState.noteCreate = false; onPage("note")
                }
            ) {
                BasicText(meta, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                BasicText(
                    n.optString("title").ifBlank { "Untitled" },
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 18.sp, color = c.ink)
                )
                BasicText(
                    n.optString("body"),
                    style = LvType.small.copy(fontSize = 13.sp, color = c.grey, lineHeight = 18.sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            PinBtn(on = n.optBoolean("pinned"), iconSize = 16.dp) {
                Repo.update { st -> NotesRepo.toggleNoteFlag(st, n.optString("id"), "pinned") }
            }
        }
    }
}

@Composable
private fun PinBtn(on: Boolean, iconSize: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.size(40.dp).lvClick(onClick = onClick).background(if (on) c.orange else c.chip, shape),
        contentAlignment = Alignment.Center
    ) { LvIcon("pin", size = iconSize, tint = if (on) Color.White else c.grey) }
}

@Composable
private fun NoteRow(d: NotesRepo.Doc, onOpen: () -> Unit, onPin: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .background(c.card, shape).border(1.dp, c.line, shape)
            .padding(start = 16.dp, end = 10.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f).lvClick(onClick = onOpen)) {
            BasicText(
                d.sub + " · " + human(d.t) + (if (d.fav) " · ★" else "") + (if (d.pinned) " · Pinned" else ""),
                style = LvType.small.copy(fontSize = 11.sp, color = c.grey)
            )
            BasicText(
                d.title,
                style = LvType.strong.copy(fontSize = 16.sp, lineHeight = 21.6.sp, fontWeight = FontWeight.SemiBold, color = c.ink),   // .v3res .serif: sans 600 16px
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
        PinBtn(on = d.pinned, iconSize = 17.dp, onClick = onPin)
    }
}

@Composable
private fun ExportChip(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Row(
        modifier = modifier.height(34.dp)
            .shadow(4.dp, shape, ambientColor = Color(0x0D000000), spotColor = Color(0x0D000000))
            .clip(shape).background(c.chip, shape).lvClick(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
    ) {
        LvIcon("doc", size = 16.dp, tint = c.ink)
        BasicText(text, style = LvType.label.copy(fontSize = 13.sp, color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun searchDocs(docs: List<NotesRepo.Doc>, qRaw: String): List<NotesRepo.Doc> {
    val q = qRaw.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    if (q == "★") return docs.filter { it.fav }.sortedByDescending { it.t }.take(60)
    val raw = q.split(Regex("\\s+")).filter { it.isNotBlank() }
    val want = raw.filter { it.startsWith("#") }.map { NotesRepo.normTag(it) }.filter { it.isNotBlank() }
    val toks = raw.filter { !it.startsWith("#") }
    return docs.filter { d ->
        if (want.any { !d.tags.contains(it) }) return@filter false
        toks.all { t -> d.hay.contains(t) || d.folder.lowercase() == t }
    }.sortedByDescending { it.t }.take(60)
}

private fun openDoc(d: NotesRepo.Doc, onPage: (String) -> Unit) {
    if (d.k == "note") {
        ScreenState.noteId = d.id
        ScreenState.noteCreate = false
        onPage("note")
    } else {
        ScreenState.curId = d.id
        onPage("item")
    }
}

private fun togglePin(d: NotesRepo.Doc) {
    if (d.k == "note") {
        Repo.update { st -> NotesRepo.toggleNoteFlag(st, d.id, "pinned") }
    } else {
        ItemsRepo.update(d.id, JSONObject().put("pinned", !d.pinned))
    }
}

private fun notesList(a: JSONArray): List<JSONObject> {
    val out = ArrayList<JSONObject>()
    for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
    return out.sortedWith(compareByDescending<JSONObject> { it.optBoolean("pinned") }.thenByDescending { it.optLong("t", 0L) })
}

private fun notesIn(state: app.learnvault.data.LvState, a: Long, b: Long): List<JSONObject> =
    notesList(state.notes).filter { it.optLong("t", 0L) in a until b }

private fun notesAll(state: app.learnvault.data.LvState): List<JSONObject> = notesList(state.notes)

private fun midnight(now: Long, zone: TimeZone): Long {
    val c = Calendar.getInstance(zone)
    c.timeInMillis = now
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

private fun timeOf(t: Long): String =
    SimpleDateFormat("h:mm a", Locale.US).format(Date(t))

private fun export(ctx: Context, state: app.learnvault.data.LvState, items: List<JSONObject>, notes: List<JSONObject>, title: String, onPage: (String) -> Unit) {
    val docs = ExportDocs.build(state, items, notes, title)
    if (docs == null) { toast(ctx, "Nothing to export yet"); return }
    val fmt = when (state.cfgString("fmt", "PDF")) {
        "Article" -> "html"
        "Markdown" -> "md"
        "Plain text" -> "txt"
        else -> "pdf"
    }
    toast(ctx, "Making your ${fmt.uppercase()}…")
    Thread {
        try {
            val res = Exporter.export(ctx.applicationContext, fmt, docs)
            if (fmt == "pdf") {
                PdfFile.openFile(ctx.applicationContext, res.file, res.file.name)
                mainPost { onPage("pdf") }
            } else {
                mainPost {
                    try {
                        ctx.startActivity(Intent.createChooser(res.share, "LearnVault").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) { }
                    toast(ctx, res.msg)
                }
            }
        } catch (e: Throwable) {
            mainPost { toast(ctx, "Export failed: " + (e.message ?: "error")) }
        }
    }.start()
}

private fun mainPost(f: () -> Unit) {
    android.os.Handler(android.os.Looper.getMainLooper()).post(f)
}
