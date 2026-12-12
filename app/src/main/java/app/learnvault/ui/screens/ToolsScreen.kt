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
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray

private data class ToolGroup(val title: String, val note: String, val tools: List<Pair<String, String>>)

private val GROUPS = listOf(
    ToolGroup("Notes and memory", "Read and write what is on this phone.", listOf(
        "search_notes" to "Search saved notes", "get_note" to "Read a note", "make_note" to "Write a note",
        "remember" to "Remember a fact", "forget" to "Forget a fact", "list_tags" to "List tags"
    )),
    ToolGroup("Learning", "Quizzes, cards and revision.", listOf(
        "make_quiz" to "Make a quiz", "create_flashcards" to "Add flashcards", "ask_note" to "Ask about a note",
        "ask_pdf" to "Ask about a PDF", "get_countdown" to "Read the exam countdown"
    )),
    ToolGroup("The web", "Public information; links are always shown.", listOf(
        "web_search" to "Search the web", "youtube_search" to "Search YouTube", "youtube_video" to "Read a YouTube video",
        "define_word" to "Dictionary", "translate_text" to "Translate", "calculate" to "Calculator"
    )),
    ToolGroup("Study and focus", "Helps with the daily routine.", listOf(
        "set_exam_date" to "Set an exam date", "log_habit" to "Tick a habit", "get_habits" to "Read habits",
        "start_focus_block" to "Start focus", "get_usage" to "Today's usage", "open_screen" to "Open a screen"
    )),
    ToolGroup("Phone", "Every action asks for your yes first.", listOf(
        "get_setting" to "Read a setting", "set_setting" to "Change a setting", "set_bedtime" to "Set bedtime",
        "set_app_limit" to "Set an app limit", "call_contact" to "Call a contact", "send_sms" to "Write an SMS",
        "set_dnd" to "Do Not Disturb"
    ))
)

@Composable
fun ToolsScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    fun off(): MutableSet<String> = try {
        val s = HashSet<String>(); val a = JSONArray(store.toolsOff)
        for (i in 0 until a.length()) s.add(a.optString(i))
        s
    } catch (e: Exception) { HashSet() }
    var offs by remember { mutableStateOf(off()) }

    fun toggle(name: String, on: Boolean) {
        val s = offs.toMutableSet()
        if (on) s.remove(name) else s.add(name)
        offs = s
        val a = JSONArray(); s.forEach { a.put(it) }
        store.toolsOff = a.toString()
    }

    LvScreen {
        LvTopBar(title = "Tools", subtitle = "What Saathi may do", onBack = onBack, titleSize = 30)
        BasicText(
            "Switch anything off. A switched-off tool is never offered to the AI, even in the floating assistant.",
            style = LvType.body.copy(color = c.grey)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            LvChip("Connectors", onClick = { onPage("p5conn") })
            LvChip("Ask Saathi", onClick = { onPage("ask") })
        }
        GROUPS.forEach { g ->
            LvSectionTitle(g.title)
            BasicText(g.note, style = LvType.small.copy(color = c.grey))
            LvCard(modifier = Modifier.padding(top = 10.dp), padding = 14.dp) {
                g.tools.forEachIndexed { i, (name, label) ->
                    if (i > 0) Spacer(Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(label, modifier = Modifier.weight(1f), style = LvType.body.copy(color = c.ink))
                        LvSwitch(on = name !in offs, onChange = { on -> toggle(name, on) })
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        BasicText(
            "Risky phone actions always ask on screen before they run.",
            style = LvType.small.copy(color = c.grey)
        )
    }
}
