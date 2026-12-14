package app.learnvault.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Ai
import app.learnvault.data.ItemsRepo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONObject

/** HTML trkHtml() (index.html 3381): Trick batao / Another trick. Saved on the item as "trk". */
@Composable
fun TrickCard(item: JSONObject) {
    val ctx = LocalContext.current
    val c = LvTheme.colors
    val id = item.optString("id")
    var busy by remember(id) { mutableStateOf(false) }
    val a = item.optJSONObject("trk")
    val grey = LvType.small.copy(fontSize = 13.sp, color = c.grey, lineHeight = 19.sp)
    val body = LvType.small.copy(fontSize = 13.5.sp, color = c.ink, lineHeight = 21.sp)

    fun make() {
        if (busy) return
        val store = app.learnvault.Store(ctx)
        if (store.key.isBlank()) { toast(ctx, "Add your Gemini key in Settings first"); return }
        val sb = StringBuilder(item.optString("title")).append("\n\n").append(item.optString("summary")).append("\n").append(item.optString("body")).append("\n")
        item.optJSONArray("points")?.let { p -> for (i in 0 until p.length()) sb.append("- ").append(p.optString(i)).append("\n") }
        for ((key, first, second) in listOf(Triple("terms", "w", "m"), Triple("sections", "h", "p"))) {
            item.optJSONArray(key)?.let { list ->
                for (i in 0 until list.length()) {
                    val z = list.optJSONObject(i) ?: continue
                    sb.append(z.optString(first)).append(": ").append(z.optString(second)).append("\n")
                }
            }
        }
        busy = true
        Thread {
            val r = try { Ai.trick(store.key, store.lang, store.goal, store.mode, sb.toString(), "") } catch (e: Throwable) { Ai.Result(null, "format") }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                busy = false
                val d = r.data
                if (d != null) ItemsRepo.update(id, JSONObject().put("trk", d))
                else toast(ctx, when (r.error) { "key" -> "Could not reach the server"; "network" -> "No internet. Try again."; else -> "Could not make a trick. Try again." })
            }
        }.start()
    }

    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        BasicText("Memory trick", style = LvType.title.copy(fontSize = 18.sp, color = c.ink), modifier = Modifier.padding(bottom = 6.dp))
        if (a == null) {
            BasicText("A short way to remember this note. If it needs understanding, you get the logic instead of a trick.", style = grey, modifier = Modifier.padding(bottom = 10.dp))
        } else {
            LvCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                if (a.optString("kind") == "logic" && a.optString("logic").isNotBlank()) {
                    BasicText("Understand it, no trick needed", style = LvType.strong.copy(fontSize = 13.sp, color = c.grey))
                    BasicText(a.optString("logic"), style = body, modifier = Modifier.padding(top = 6.dp))
                } else {
                    val list = a.optJSONArray("tricks")
                    for (i in 0 until (list?.length() ?: 0)) {
                        val z = list?.optJSONObject(i) ?: continue
                        val col = when (z.optString("type").uppercase()) {
                            "ACRONYM", "SKELETON" -> Color(0xFF5B8DEF)
                            "STORY" -> Color(0xFFB05BEF)
                            "PLACE" -> Color(0xFF2FA463)
                            "RHYME" -> Color(0xFFE8A33A)
                            "NUMBER", "ELIMINATE" -> Color(0xFFE5484D)
                            else -> Color(0xFF8A8A8A)
                        }
                        Column(Modifier.padding(top = if (i == 0) 0.dp else 14.dp)) {
                            BasicText(z.optString("type"), style = LvType.strong.copy(fontSize = 12.sp, color = col))
                            BasicText(z.optString("hook"), style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                            BasicText(z.optString("how"), style = body, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                if (a.optString("note").isNotBlank()) BasicText(a.optString("note"), style = grey, modifier = Modifier.padding(top = 12.dp))
            }
        }
        LvChip(if (busy) "Thinking…" else if (a != null) "Another trick" else "Trick batao", onClick = { make() }, on = true)
    }
}
