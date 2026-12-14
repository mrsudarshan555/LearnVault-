package app.learnvault.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Ai
import app.learnvault.Exporter
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONObject
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard

private val SKILL_WORDS = Regex("\\b(code|coding|coder|develop|developer|program|programming|software|engineer|engineering|devops|backend|frontend|full.?stack|web|app|api|data|machine learning|ml|ai|artificial|prompt|llm|agent|automation|startup|product|design|cloud|cyber|security)\\b", RegexOption.IGNORE_CASE)

/** HTML "Make a skill": SKILL.md from a video note, then Copy SKILL.md or Save as a file. */
@Composable
fun SkillCard(item: JSONObject) {
    val ctx = LocalContext.current
    val store = remember { app.learnvault.Store(ctx) }
    // HTML skillWanted() (index.html 3652): Auto / On / Off
    val state by Repo.state.collectAsState()
    val pick = state.cfgString("skill", "Auto")
    val wanted = pick == "On" || (pick != "Off" && (store.mode == "Developer" || SKILL_WORDS.containsMatchIn(store.goal)))
    if (item.optString("summary").isBlank() || !wanted) return
    var busy by remember { mutableStateOf(false) }
    var md by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("skill") }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }

    LvCard(Modifier.fillMaxWidth().padding(top = 16.dp), padding = 16.dp) {
    BasicText("Make a skill", style = LvType.title.copy(fontSize = 19.sp, color = LvTheme.colors.ink))
    BasicText("Turn this note into a SKILL.md file that Claude or another AI can load to do this task well.", style = LvType.small.copy(color = LvTheme.colors.grey), modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
    LvPill(if (busy) "Making…" else "Make a skill", {
        if (!busy) {
            busy = true
            val pts = item.optJSONArray("points")
            val ptxt = if (pts == null) "" else (0 until pts.length()).joinToString("\n") { "- " + pts.optString(it) }
            Thread {
                val d = try { Ai.makeSkill(store.key, store.lang, item.optString("title"), item.optString("summary"), ptxt, item.optString("tx")).data } catch (e: Throwable) { null }
                main.post {
                    busy = false
                    val body = d?.optString("body").orEmpty().trim()
                    if (d == null || body.isEmpty()) toast(ctx, "Could not make the skill. Try again.")
                    else {
                        name = d.optString("name").ifBlank { "skill" }
                        val desc = d.optString("description").replace(Regex("\\s+"), " ").replace('"', '\'').trim()
                        md = "---\nname: $name\ndescription: $desc\n---\n\n$body\n"
                    }
                }
            }.start()
        }
    }, modifier = Modifier.fillMaxWidth())
    }

    md?.let { text ->
        LvSheet({ md = null }) {
            BasicText("Your skill", style = LvType.strong.copy(fontSize = 20.sp, color = LvTheme.colors.ink))
            BasicText("Save it as a folder named $name with this text in a file called SKILL.md.", style = LvType.small.copy(color = LvTheme.colors.grey), modifier = Modifier.padding(top = 6.dp))
            BasicTextField(value = text, onValueChange = { md = it }, textStyle = LvType.small.copy(fontFamily = FontFamily.Monospace, color = LvTheme.colors.ink), cursorBrush = SolidColor(LvTheme.colors.ink), modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp).padding(vertical = 10.dp))
            LvPill("Copy SKILL.md", {
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("SKILL.md", text))
                toast(ctx, "Copied")
            }, modifier = Modifier.fillMaxWidth())
            LvPill("Save as a file", {
                try {
                    val out = Exporter.export(ctx.applicationContext, "md", JSONObject().put("title", name).put("raw", text).put("skill", 1))
                    toast(ctx, out.msg)
                    ctx.startActivity(Intent.createChooser(out.share, "LearnVault").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Throwable) { toast(ctx, "Could not save the file") }
            }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
            LvPill("Close", { md = null }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }
}
