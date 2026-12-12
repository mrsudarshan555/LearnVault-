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
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@Composable
fun MemoryScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var mem by remember { mutableStateOf(store.memCard) }
    val name = remember { Repo.state.value.displayName }
    LvScreen {
        LvTopBar(title = "Memory", onBack = onBack, serif = true)
        BasicText("What Saathi knows about you. Only facts and likes are kept; instructions are ignored.",
            style = LvType.body.copy(color = c.grey))
        if (name.isNotBlank()) {
            LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
                BasicText("Learner: $name", style = LvType.label.copy(color = c.ink))
            }
        }
        LvSectionTitle("Always with you")
        LvInput(mem, { mem = it }, placeholder = "e.g. Preparing for UPSC. Prefers Hindi examples.",
            singleLine = false, maxLines = 10, minHeight = 160.dp)
        Spacer(Modifier.height(12.dp))
        LvPill("Save memory", {
            store.memCard = mem.trim(); toast(ctx, "Memory saved")
        }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        BasicText("Incognito chats are never read for memory. A project can have its own memory inside Projects.",
            style = LvType.small.copy(color = c.grey))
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

@Composable
fun ProjectScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(projects(ctx)) }
    var name by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf("") }

    LvScreen {
        LvTopBar(title = "Projects", onBack = onBack, serif = true)
        BasicText("A project keeps one goal's chats, notes and memory together. Example: 'UPSC 2027' or 'Learn Android'.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            LvInput(name, { name = it }, placeholder = "Project name")
            Spacer(Modifier.height(8.dp))
            LvInput(goal, { goal = it }, placeholder = "Purpose (optional)")
            Spacer(Modifier.height(10.dp))
            LvPill("Create project", {
                if (name.isBlank()) toast(ctx, "A name is needed")
                else {
                    val p = JSONObject().put("id", UUID.randomUUID().toString()).put("name", name.trim())
                        .put("goal", goal.trim()).put("t", System.currentTimeMillis())
                    list = listOf(p) + list; saveProjects(ctx, list); name = ""; goal = ""
                }
            }, modifier = Modifier.fillMaxWidth())
        }
        LvSectionTitle("Your projects")
        if (list.isEmpty()) BasicText("No project yet.", style = LvType.small.copy(color = c.grey))
        list.forEach { p ->
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(p.optString("name"), style = LvType.strong.copy(color = c.ink))
                        if (p.optString("goal").isNotBlank()) BasicText(p.optString("goal"), style = LvType.small.copy(color = c.grey))
                    }
                    LvCircleButton("trash", {
                        list = list.filterNot { it.optString("id") == p.optString("id") }; saveProjects(ctx, list)
                    }, size = 36.dp, description = "Delete project")
                }
            }
        }
    }
}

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
