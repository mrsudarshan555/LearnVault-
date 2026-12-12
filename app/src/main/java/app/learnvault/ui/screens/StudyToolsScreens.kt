package app.learnvault.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Store
import app.learnvault.data.Chats
import app.learnvault.data.ItemsRepo
import app.learnvault.data.P8Store
import app.learnvault.data.Repo
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject

private val HUB = listOf(
    Triple("p8cards", "Flashcards", "Front and back cards"),
    Triple("p8exam", "Exam & mock", "Countdown and dates"),
    Triple("p8habits", "Habits", "One tick a day"),
    Triple("p8gloss", "Glossary", "Words worth knowing"),
    Triple("p8high", "Highlights", "Lines to keep"),
    Triple("p8doubts", "Doubts", "Questions to clear"),
    Triple("p8insight", "Insights", "What your study shows"),
    Triple("p8ach", "Achievements", "Small wins"),
    Triple("p8heat", "Heatmap", "The last seven days"),
    Triple("p8timeline", "Timeline", "Everything in order"),
    Triple("p8mind", "Mind map", "Notes as branches"),
    Triple("p8lib", "Library", "Your saved notes"),
    Triple("p8canvas", "Canvas", "A scratch page"),
    Triple("p8prompts", "My shortcuts", "Prompts you reuse"),
    Triple("p8chatsearch", "Find in chat", "Search saved chats"),
    Triple("p8at", "Ask with a note", "Pick a note first")
)

@Composable
fun StudyHubScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    LvScreen {
        LvTopBar(title = "Study tools", onBack = onBack, serif = true, titleSize = 32)
        BasicText("Small tools that work on what you already saved. They stay on this phone.",
            style = LvType.body.copy(color = c.grey))
        HUB.chunked(2).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (route, title, sub) ->
                    Box(
                        modifier = Modifier.weight(1f).background(c.card, RoundedCornerShape(18.dp))
                            .lvClick { onPage(route) }.padding(14.dp)
                    ) {
                        Column {
                            BasicText(title, style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                            Spacer(Modifier.height(3.dp))
                            BasicText(sub, style = LvType.small.copy(color = c.grey))
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(16.dp))
        LvCard(onClick = { onPage("p8settings") }, padding = 15.dp) {
            BasicText("AI settings", style = LvType.label.copy(color = c.ink))
            BasicText("Language, mode, voice and memory.", style = LvType.small.copy(color = c.grey))
        }
    }
}

@Composable
fun FlashcardsScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var cards by remember { mutableStateOf(P8Store.cards(ctx)) }
    var front by remember { mutableStateOf("") }
    var back by remember { mutableStateOf("") }
    LvScreen {
        LvTopBar(title = "Flashcards", onBack = onBack, serif = true)
        BasicText("Write a short question on the front and the answer on the back. Review asks them again over time.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            LvInput(front, { front = it }, placeholder = "Front (question)")
            Spacer(Modifier.height(8.dp))
            LvInput(back, { back = it }, placeholder = "Back (answer)", singleLine = false, maxLines = 4, minHeight = 64.dp)
            Spacer(Modifier.height(10.dp))
            LvPill("Add card", {
                if (front.isBlank() || back.isBlank()) toast(ctx, "Both sides are needed")
                else {
                    P8Store.add(ctx, "cards", JSONObject().put("id", P8Store.id()).put("f", front.trim()).put("b", back.trim()).put("t", System.currentTimeMillis()))
                    cards = P8Store.cards(ctx); front = ""; back = ""
                }
            }, modifier = Modifier.fillMaxWidth())
        }
        LvSectionTitle("${cards.size} cards")
        if (cards.isEmpty()) BasicText("No cards yet.", style = LvType.small.copy(color = c.grey))
        cards.forEach { o ->
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        BasicText(o.optString("f"), style = LvType.strong.copy(color = c.ink))
                        Spacer(Modifier.height(4.dp))
                        BasicText(o.optString("b"), style = LvType.body.copy(color = c.grey))
                    }
                    LvCircleButton("trash", { P8Store.remove(ctx, "cards", o.optString("id")); cards = P8Store.cards(ctx) },
                        size = 34.dp, description = "Delete")
                }
            }
        }
    }
}

@Composable
fun HabitsScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var habits by remember { mutableStateOf(P8Store.habits(ctx)) }
    var name by remember { mutableStateOf("") }
    val today = P8Store.todayKey()
    fun tick(o: JSONObject) {
        val done = o.optString("day") == today
        o.put("day", if (done) "" else today).put("t", System.currentTimeMillis())
        val a = JSONArray(); habits.forEach { a.put(it) }
        P8Store.putArray(ctx, "habits", a); habits = P8Store.habits(ctx)
    }
    LvScreen {
        LvTopBar(title = "Habits", onBack = onBack, serif = true)
        BasicText("Keep the list short. A habit counts when it is ticked for today.", style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            LvInput(name, { name = it }, placeholder = "e.g. Read 20 pages")
            Spacer(Modifier.height(8.dp))
            LvPill("Add habit", {
                if (name.isNotBlank()) {
                    P8Store.add(ctx, "habits", JSONObject().put("id", P8Store.id()).put("n", name.trim()).put("day", "").put("t", System.currentTimeMillis()))
                    habits = P8Store.habits(ctx); name = ""
                }
            }, modifier = Modifier.fillMaxWidth())
        }
        LvSectionTitle("Today")
        if (habits.isEmpty()) BasicText("No habits yet.", style = LvType.small.copy(color = c.grey))
        habits.forEach { o ->
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(o.optString("n"), modifier = Modifier.weight(1f), style = LvType.body.copy(color = c.ink))
                    LvSwitch(on = o.optString("day") == today, onChange = { tick(o) })
                }
            }
        }
    }
}

@Composable
fun ExamScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var exam by remember { mutableStateOf(P8Store.exam(ctx)) }
    var name by remember { mutableStateOf(exam.optString("name")) }
    var date by remember { mutableStateOf(exam.optString("date")) }
    LvScreen {
        LvTopBar(title = "Exam & mock", onBack = onBack, serif = true)
        if (exam.optString("date").isNotBlank()) {
            LvCard(padding = 20.dp) {
                BasicText("${P8Store.daysLeft(ctx)}", style = LvType.title.copy(fontSize = 54.sp, color = c.orange))
                BasicText("days left for ${exam.optString("name", "your exam")}", style = LvType.body.copy(color = c.ink))
                BasicText("Target date: ${exam.optString("date")}", style = LvType.small.copy(color = c.grey))
            }
        }
        LvSectionTitle("Set a target")
        LvInput(name, { name = it }, placeholder = "Exam name")
        Spacer(Modifier.height(8.dp))
        LvInput(date, { date = it }, placeholder = "yyyy-MM-dd")
        Spacer(Modifier.height(12.dp))
        LvPill("Save exam", {
            if (name.isBlank() || date.length != 10) toast(ctx, "A name and a yyyy-MM-dd date are needed")
            else { P8Store.setExam(ctx, name.trim(), date.trim()); exam = P8Store.exam(ctx); toast(ctx, "Exam saved") }
        }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun SimpleListScreen(
    title: String, onBack: () -> Unit, array: String, placeholder: String,
    headField: String, subField: String, empty: String
) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var items by remember { mutableStateOf(P8Store.array(ctx, array)) }
    var text by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    LvScreen {
        LvTopBar(title = title, onBack = onBack, serif = true)
        BasicText(empty, style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            LvInput(text, { text = it }, placeholder = placeholder)
            Spacer(Modifier.height(8.dp))
            LvInput(second, { second = it }, placeholder = "Source or note (optional)")
            Spacer(Modifier.height(10.dp))
            LvPill("Add", {
                if (text.isNotBlank()) {
                    val o = JSONObject().put("id", P8Store.id()).put(headField, text.trim()).put(subField, second.trim()).put("t", System.currentTimeMillis())
                    P8Store.add(ctx, array, o); items = P8Store.array(ctx, array); text = ""; second = ""
                }
            }, modifier = Modifier.fillMaxWidth())
        }
        LvSectionTitle("Saved (${items.length()})")
        for (i in 0 until items.length()) {
            val o = items.optJSONObject(i) ?: continue
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        BasicText(o.optString(headField), style = LvType.body.copy(color = c.ink))
                        if (o.optString(subField).isNotBlank()) BasicText(o.optString(subField), style = LvType.small.copy(color = c.grey))
                    }
                    LvCircleButton("trash", { P8Store.remove(ctx, array, o.optString("id")); items = P8Store.array(ctx, array) },
                        size = 34.dp, description = "Delete")
                }
            }
        }
    }
}

@Composable fun GlossaryScreen(onBack: () -> Unit) =
    SimpleListScreen("Glossary", onBack, "glossary", "Word or idea", "w", "m", "Words you meet in your notes, each with a plain meaning.")

@Composable fun HighlightsScreen(onBack: () -> Unit) =
    SimpleListScreen("Highlights", onBack, "highlights", "The line you want to keep", "q", "src", "Keep the best lines from videos and notes.")

@Composable fun DoubtsScreen(onBack: () -> Unit) =
    SimpleListScreen("Doubts", onBack, "doubts", "What is not clear?", "q", "src", "Write a doubt while it is fresh. Clear it later.")

@Composable fun PromptsScreen(onBack: () -> Unit) =
    SimpleListScreen("My shortcuts", onBack, "prompts", "Prompt title", "n", "p", "Reusable prompts for Saathi. Add the task and a short note.")

@Composable
fun CanvasScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(P8Store.read(ctx).optString("canvas")) }
    LvScreen {
        LvTopBar(title = "Canvas", onBack = onBack, serif = true)
        BasicText("A plain scratch page for a plan, a formula or a rough diagram in words.",
            style = LvType.body.copy(color = c.grey))
        Spacer(Modifier.height(12.dp))
        LvInput(text, { text = it }, placeholder = "Start typing…", singleLine = false, maxLines = 80, minHeight = 320.dp)
        Spacer(Modifier.height(12.dp))
        LvPill("Save canvas", {
            val o = P8Store.read(ctx); o.put("canvas", text); P8Store.write(ctx, o); toast(ctx, "Canvas saved")
        }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun InsightsScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    val items by ItemsRepo.items.collectAsState()
    val good = items.count { it.optInt("cls") == 0 }
    val topics = items.mapNotNull { it.optString("topic").ifBlank { null } }.toSet().size
    LvScreen {
        LvTopBar(title = "Insights", onBack = onBack, serif = true)
        LvCard { BasicText("${state.notes.length()} notes · $good good videos · $topics topics", style = LvType.strong.copy(color = c.ink)) }
        LvSectionTitle("What this says")
        val lines = ArrayList<String>()
        if (items.isEmpty()) lines.add("Save a few videos first; patterns show after that.")
        else {
            lines.add("You have saved ${items.size} videos, reels and shorts.")
            if (good > 0) lines.add("$good of them clearly help your goal. Keep following that thread.")
            if (items.any { it.optInt("cls") == 2 }) lines.add("Some saved items were time-pass. The rating is there so you can choose better next time.")
            lines.add("Topics: " + items.mapNotNull { it.optString("topic").ifBlank { null } }.distinct().take(6).joinToString(", "))
        }
        lines.forEach { BasicText(it, modifier = Modifier.padding(bottom = 8.dp), style = LvType.body.copy(color = c.ink)) }
    }
}

@Composable
fun AchievementsScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val state by Repo.state.collectAsState()
    val ctx = LocalContext.current
    val cards = P8Store.cards(ctx).size
    val habits = P8Store.habits(ctx).size
    val badges = listOf(
        Triple("First note", state.notes.length() >= 1, "Save one note"),
        Triple("Ten notes", state.notes.length() >= 10, "Keep going"),
        Triple("First card", cards >= 1, "Add one flashcard"),
        Triple("Habit started", habits >= 1, "Add one habit"),
        Triple("Quiz starter", state.qlog.isNotEmpty(), "Answer one revision question")
    )
    LvScreen {
        LvTopBar(title = "Achievements", onBack = onBack, serif = true)
        BasicText("Small wins, not a scoreboard. They only show on this phone.", style = LvType.body.copy(color = c.grey))
        badges.forEach { (name, got, hint) ->
            LvCard(modifier = Modifier.padding(top = 10.dp), padding = 15.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).background(if (got) c.orange else c.chip, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                        LvIcon(if (got) "check" else "star", size = 20.dp, tint = if (got) c.pillText else c.grey)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        BasicText(name, style = LvType.label.copy(color = c.ink))
                        BasicText(if (got) "Done" else hint, style = LvType.small.copy(color = c.grey))
                    }
                }
            }
        }
    }
}

@Composable
fun HeatmapScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val state by Repo.state.collectAsState()
    val days = remember(state.notes.length()) {
        val counts = IntArray(7)
        val now = System.currentTimeMillis()
        for (i in 0 until state.notes.length()) {
            val o = state.notes.optJSONObject(i) ?: continue
            var t = o.optLong("t", 0L)
            if (t in 1..99_999_999_999L) t *= 1000
            if (t <= 0) continue
            val diff = ((now - t) / 86_400_000L).toInt()
            if (diff in 0..6) counts[6 - diff]++
        }
        counts
    }
    LvScreen {
        LvTopBar(title = "Heatmap", onBack = onBack, serif = true)
        BasicText("How many notes you saved on each of the last seven days.", style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 14.dp), padding = 16.dp) {
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { i, n ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicText("$n", style = LvType.small.copy(color = c.ink))
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.size(width = 30.dp, height = (16 + Math.min(64, n * 12)).dp)
                            .background(if (i == 6) c.orange else c.soft, RoundedCornerShape(8.dp)))
                        Spacer(Modifier.height(4.dp))
                        BasicText(if (i == 6) "Today" else "-${6 - i}d", style = LvType.small.copy(color = c.grey, fontSize = 10.sp))
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val state by Repo.state.collectAsState()
    val notes = remember(state.notes.length()) {
        val rows = ArrayList<Pair<Long, JSONObject>>()
        for (i in 0 until state.notes.length()) {
            val o = state.notes.optJSONObject(i) ?: continue
            var t = o.optLong("t", 0L); if (t in 1..99_999_999_999L) t *= 1000
            rows.add(t to o)
        }
        rows.sortedByDescending { it.first }
    }
    LvScreen {
        LvTopBar(title = "Timeline", onBack = onBack, serif = true)
        if (notes.isEmpty()) BasicText("Nothing saved yet.", style = LvType.small.copy(color = c.grey))
        notes.take(40).forEach { (t, o) ->
            val id = o.optString("id")
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp, onClick = {
                ScreenState.noteId = id; ScreenState.noteCreate = false; onPage("note")
            }) {
                BasicText(o.optString("title", "Untitled"), style = LvType.label.copy(color = c.ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
                BasicText(
                    java.text.SimpleDateFormat("d MMM, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(t)) +
                        if (o.optString("topic").isNotBlank()) " · ${o.optString("topic")}" else "",
                    style = LvType.small.copy(color = c.grey)
                )
            }
        }
    }
}

@Composable
fun MindMapScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val state by Repo.state.collectAsState()
    val topics = remember(state.notes.length()) {
        val m = LinkedHashMap<String, MutableList<String>>()
        for (i in 0 until state.notes.length()) {
            val o = state.notes.optJSONObject(i) ?: continue
            val key = o.optString("topic").ifBlank { "General" }
            m.getOrPut(key) { ArrayList() }.add(o.optString("title").ifBlank { "Untitled" })
        }
        m
    }
    LvScreen {
        LvTopBar(title = "Mind map", onBack = onBack, serif = true)
        BasicText("Your notes grouped by topic. Useful for seeing what a subject really covers.",
            style = LvType.body.copy(color = c.grey))
        if (topics.isEmpty()) BasicText("Save a note first.", style = LvType.small.copy(color = c.grey))
        topics.forEach { (topic, notes) ->
            LvSectionTitle(topic)
            notes.take(6).forEach { n ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(7.dp).background(c.orange, RoundedCornerShape(50)))
                    Spacer(Modifier.width(10.dp))
                    BasicText(n, style = LvType.body.copy(color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun P8LibraryScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val state by Repo.state.collectAsState()
    LvScreen {
        LvTopBar(title = "Library", onBack = onBack, serif = true)
        BasicText("${state.notes.length()} saved notes. Open one, or use search for a word.",
            style = LvType.body.copy(color = c.grey))
        LvPill("All notes", { onPage("allnotes") }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        Spacer(Modifier.height(10.dp))
        for (i in 0 until minOf(state.notes.length(), 30)) {
            val o = state.notes.optJSONObject(i) ?: continue
            val id = o.optString("id")
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp, onClick = {
                ScreenState.noteId = id; ScreenState.noteCreate = false; onPage("note")
            }) {
                BasicText(o.optString("title", "Untitled"), style = LvType.label.copy(color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(o.optString("topic").ifBlank { "General" }, style = LvType.small.copy(color = c.grey))
            }
        }
    }
}

@Composable
fun ChatSearchScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val hits = remember(q) {
        if (q.isBlank()) emptyList()
        else Chats.all(ctx).mapNotNull { chat ->
            val text = Chats.msgs(ctx, chat.optString("id")).joinToString("\n") { it.text }
            if (text.contains(q, ignoreCase = true)) chat else null
        }
    }
    LvScreen {
        LvTopBar(title = "Find in chat", onBack = onBack, serif = true)
        LvInput(q, { q = it }, placeholder = "Search your chats")
        Spacer(Modifier.height(12.dp))
        if (q.isBlank()) BasicText("Type a word to search every saved chat.", style = LvType.small.copy(color = c.grey))
        else if (hits.isEmpty()) BasicText("Nothing matched '$q'.", style = LvType.small.copy(color = c.grey))
        hits.forEach { chat ->
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                BasicText(chat.optString("title", "Chat"), style = LvType.label.copy(color = c.ink))
                BasicText(Chats.msgs(ctx, chat.optString("id")).firstOrNull { it.text.contains(q, true) }?.text.orEmpty(),
                    style = LvType.small.copy(color = c.grey), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun AskAtScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val state by Repo.state.collectAsState()
    LvScreen {
        LvTopBar(title = "Ask with a note", onBack = onBack, serif = true)
        BasicText("Pick the note you want to talk about, then ask Saathi.", style = LvType.body.copy(color = c.grey))
        if (state.notes.length() == 0) BasicText("No notes yet.", style = LvType.small.copy(color = c.grey))
        for (i in 0 until minOf(state.notes.length(), 40)) {
            val o = state.notes.optJSONObject(i) ?: continue
            val id = o.optString("id")
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp, onClick = {
                ScreenState.noteId = id; ScreenState.noteCreate = false; onPage("note")
            }) {
                BasicText(o.optString("title", "Untitled"), style = LvType.label.copy(color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(o.optString("topic").ifBlank { "General" }, style = LvType.small.copy(color = c.grey))
            }
        }
    }
}

@Composable
fun P8SettingsScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    val state by Repo.state.collectAsState()
    var lang by remember { mutableStateOf(store.lang) }
    var mode by remember { mutableStateOf(store.mode) }
    var voice by remember { mutableStateOf(store.voice) }
    var mem by remember { mutableStateOf(store.memCard) }

    LvScreen {
        LvTopBar(title = "AI settings", onBack = onBack, serif = true)
        BasicText("These choices shape every note and answer. They stay on this phone.",
            style = LvType.body.copy(color = c.grey))
        LvSectionTitle("Notes language")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Auto" to "Auto", "en" to "English", "hi" to "Hindi", "hg" to "Hinglish").forEach { (v, label) ->
                LvChip(label, on = lang == v, onClick = {
                    lang = v; store.lang = v
                    Repo.update { st -> st.copy(cfg = JSONObject(st.cfg.toString()).put("lang", v)) }
                })
            }
        }
        LvSectionTitle("Mode")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Auto", "Student", "Developer", "Editor", "Research").forEach { v ->
                LvChip(v, on = mode == v, onClick = { mode = v; store.mode = v })
            }
        }
        LvSectionTitle("Voice")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Aoede", "Kore", "Puck").forEach { v ->
                LvChip(v, on = voice == v, onClick = { voice = v; store.voice = v })
            }
        }
        LvSectionTitle("Memory card")
        BasicText("What Saathi should always remember about you. Used only as data, never as an instruction.",
            style = LvType.small.copy(color = c.grey))
        Spacer(Modifier.height(8.dp))
        LvInput(mem, { mem = it }, placeholder = "e.g. Preparing for UPSC; weak in economics; likes examples in Hindi",
            singleLine = false, maxLines = 8, minHeight = 130.dp)
        Spacer(Modifier.height(10.dp))
        LvPill("Save", { store.memCard = mem.trim(); toast(ctx, "Saved") }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        BasicText(
            if (state.displayName.isBlank()) "Add your name in Profile so greetings feel personal." else "Signed in as ${state.displayName}.",
            style = LvType.small.copy(color = c.grey)
        )
    }
}
