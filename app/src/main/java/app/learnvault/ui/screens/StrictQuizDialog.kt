package app.learnvault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.learnvault.data.Repo
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import app.learnvault.ui.components.LvPill

private class SQ(val q: String, val o: List<String>, val a: Int)

/** Strict mode: ending early means passing a quiz (up to 20 questions from the user's own saved quizzes, 75% right). */
@Composable
fun StrictQuizDialog(onPassed: () -> Unit, onClose: () -> Unit) {
    val c = LvTheme.colors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val fkey = remember { ctx.getSharedPreferences("lv_native", android.content.Context.MODE_PRIVATE).getString("friend_key", "") ?: "" }
    var phrase by remember { mutableStateOf("") }
    val qs = remember {
        val all = ArrayList<SQ>()
        val root = Repo.state.value.q
        val ks = root.keys()
        while (ks.hasNext()) {
            val arr = root.optJSONObject(ks.next())?.optJSONArray("qs") ?: continue
            for (i in 0 until arr.length()) {
                val x = arr.optJSONObject(i) ?: continue
                val o = x.optJSONArray("o") ?: continue
                if (o.length() != 4) continue
                all.add(SQ(x.optString("q"), (0 until 4).map { o.optString(it) }, x.optInt("a", 0)))
            }
        }
        all.shuffled().take(20)
    }
    var idx by remember { mutableStateOf(0) }
    var right by remember { mutableStateOf(0) }
    var picked by remember { mutableStateOf(-1) }
    val need = (qs.size * 3 + 3) / 4
    Dialog(onDismissRequest = onClose, properties = DialogProperties(dismissOnClickOutside = false)) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(max = 640.dp).clip(RoundedCornerShape(22.dp)).background(c.base)
                .padding(18.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (qs.size < 5) {
                BasicText("Strict quiz", style = LvType.strong.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.ink))
                BasicText("You need at least 5 quiz questions saved in Revise before you can end a strict session with a quiz. Finish the timer instead.", style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey))
                LvPill("Back to timer", onClose, modifier = Modifier.fillMaxWidth())
                if (fkey.isNotEmpty()) FriendBox(fkey, phrase, { phrase = it }, onPassed)
            } else if (idx >= qs.size) {
                val pass = right >= need
                BasicText(if (pass) "Passed: $right of ${qs.size}" else "Not passed: $right of ${qs.size}", style = LvType.strong.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.ink))
                BasicText(if (pass) "You can end the session now." else "You need $need right. The session keeps running.", style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey))
                LvPill(if (pass) "End session" else "Back to timer", { if (pass) onPassed() else onClose() }, modifier = Modifier.fillMaxWidth())
            } else {
                val q = qs[idx]
                BasicText("Question ${idx + 1} of ${qs.size} · need $need right", style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey))
                BasicText(q.q, style = LvType.strong.copy(fontSize = 16.sp, color = c.ink))
                for (i in 0 until 4) {
                    val shown = picked >= 0
                    val label = q.o[i] + if (shown && i == q.a) "  ✓" else if (shown && i == picked) "  ✗" else ""
                    LvPill(label, {
                        if (picked < 0) { picked = i; if (i == q.a) right++ }
                    }, modifier = Modifier.fillMaxWidth(), secondary = !(shown && i == q.a))
                }
                if (picked >= 0) LvPill(if (idx == qs.size - 1) "See result" else "Next", { idx++; picked = -1 }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                else LvPill("Give up", onClose, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), secondary = true)
                if (fkey.isNotEmpty() && picked < 0) FriendBox(fkey, phrase, { phrase = it }, onPassed)
            }
        }
    }
}

@Composable
private fun FriendBox(key: String, phrase: String, onPhrase: (String) -> Unit, onPassed: () -> Unit) {
    val c = LvTheme.colors
    val ctx = androidx.compose.ui.platform.LocalContext.current
    BasicText("Or ask your friend for a 4-word unlock phrase", style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey), modifier = Modifier.padding(top = 8.dp))
    app.learnvault.ui.components.LvInput(phrase, onPhrase, "four words")
    LvPill("Use phrase", {
        when (val r = app.learnvault.FriendUnlock.check(ctx, key, phrase)) {
            is app.learnvault.FriendUnlock.Result.Valid -> { app.learnvault.FriendUnlock.markUsed(ctx, r.phrase); onPassed() }
            app.learnvault.FriendUnlock.Result.Expired -> app.learnvault.ui.components.toast(ctx, "This phrase has expired")
            app.learnvault.FriendUnlock.Result.Used -> app.learnvault.ui.components.toast(ctx, "This phrase was already used")
            else -> app.learnvault.ui.components.toast(ctx, "Wrong phrase")
        }
    }, modifier = Modifier.fillMaxWidth(), secondary = true)
}
