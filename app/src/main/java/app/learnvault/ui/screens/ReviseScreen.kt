package app.learnvault.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.AiJobs
import app.learnvault.data.ItemsRepo
import app.learnvault.data.LvState
import app.learnvault.data.NotesRepo
import app.learnvault.data.QuizRepo
import app.learnvault.data.Repo
import app.learnvault.data.Srs
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.human
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ReviseScreen(onPage: (String) -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    var pending by remember { mutableStateOf(setOf<String>()) }

    val docs = remember(items, state.notes) { NotesRepo.docs(items, state.notes) }
    val valid = remember(docs) { docs.map { it.id }.toSet() }
    val now = System.currentTimeMillis().toDouble()
    val refs = remember(state.q, valid) { QuizRepo.refs(state, valid) }
    val due = remember(refs, now / 60000) { QuizRepo.dueList(refs, now) }
    val recall = remember(state.qlog) { QuizRepo.recall(state, now) }
    val mastered = remember(refs) { QuizRepo.mastered(refs) }
    val mode = state.cfgString("rmode", "quiz")

    val sources = remember(docs, items, state.notes) {
        val out = ArrayList<Triple<String, String, QuizRepo.Source>>()
        for (d in docs) {
            val src = QuizRepo.source(items, state.notes, d.id) ?: continue
            if (src.ok) out.add(Triple(d.id, d.title, src))
            if (out.size >= 15) break
        }
        out
    }

    fun setMode(m: String) {
        Repo.update { st ->
            val c = JSONObject(st.cfg.toString())
            c.put("rmode", m)
            st.copy(cfg = c)
        }
    }

    fun buildQueue(st: LvState, its: List<JSONObject>): List<ScreenState.RevItem> {
        val ds = NotesRepo.docs(its, st.notes)
        val vs = ds.map { it.id }.toSet()
        val rs = QuizRepo.refs(st, vs)
        return QuizRepo.dueList(rs, System.currentTimeMillis().toDouble()).take(10)
            .map { ScreenState.RevItem(it.id, it.index, it.title) }
    }

    fun start() {
        val q = due.take(10).map { ScreenState.RevItem(it.id, it.index, it.title) }
        if (q.isNotEmpty()) {
            ScreenState.revQueue = q
            ScreenState.revSessionMode = mode
            onPage("rev")
            return
        }
        if (!hasKey(ctx)) {
            toast(ctx, "Add your Gemini key first, then Quiz me works")
            return
        }
        val src = sources.firstOrNull { QuizRepo.questionsFor(state, it.first) == 0 } ?: sources.firstOrNull()
        if (src == null) {
            toast(ctx, "Make a note first (add a link), then Quiz me works")
            return
        }
        val (id, title, source) = src
        toast(ctx, "Making your quiz from “${title.take(30)}”…")
        pending = pending + id
        val st = AiJobs.quiz(ctx, id, source.title, source.text) { data, err ->
            pending = pending - id
            if (err != null || data == null) {
                toast(ctx, errMsg(err)); return@quiz
            }
            var added = 0
            Repo.update { cur ->
                val (ns, n) = QuizRepo.mergeQuiz(cur, id, source.title, source.k, data)
                added = n
                ns
            }
            if (added <= 0) { toast(ctx, "No new questions came back. Try again."); return@quiz }
            toast(ctx, "$added questions ready")
            val q2 = buildQueue(Repo.state.value, ItemsRepo.items.value)
            if (q2.isNotEmpty()) {
                ScreenState.revQueue = q2
                ScreenState.revSessionMode = mode
                onPage("rev")
            }
        }
        if (st != "ok") {
            pending = pending - id
            toast(ctx, if (st == "nokey") "Add your Gemini key in Settings first" else "Wi-Fi only is on. Connect to Wi-Fi first")
        }
    }

    fun makeQuiz(id: String, title: String, source: QuizRepo.Source) {
        if (pending.contains(id)) return
        pending = pending + id
        val st = AiJobs.quiz(ctx, id, source.title, source.text) { data, err ->
            pending = pending - id
            if (err != null || data == null) { toast(ctx, errMsg(err)); return@quiz }
            var added = 0
            Repo.update { cur ->
                val (ns, n) = QuizRepo.mergeQuiz(cur, id, source.title, source.k, data)
                added = n
                ns
            }
            toast(ctx, if (added > 0) "$added questions ready" else "No new questions came back. Try again.")
        }
        if (st != "ok") {
            pending = pending - id
            toast(ctx, if (st == "nokey") "Add your Gemini key in Settings first" else "Wi-Fi only is on. Connect to Wi-Fi first")
        }
    }

    LvScreen {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    "Revise",
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 32.sp, color = LvTheme.colors.ink)
                )
                BasicText(
                    "Quiz yourself so it stays in your head",
                    style = LvType.small.copy(color = LvTheme.colors.grey)
                )
            }
            LvCircleButton("set", onSettings, description = "Settings")
        }

        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile("Due now", due.size.toString(), "questions", Modifier.weight(1f))
            Tile("Recall", recall?.let { "$it%" } ?: "—", "last 30 days", Modifier.weight(1f))
            Tile("Mastered", mastered.toString(), "of ${refs.size}", Modifier.weight(1f))
        }

        Row(Modifier.padding(top = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip("Quiz", onClick = { setMode("quiz") }, on = mode != "cards")
            LvChip("Flashcards", onClick = { setMode("cards") }, on = mode == "cards")
        }

        if (due.isNotEmpty()) {
            LvPill(
                "Start · ${minOf(due.size, 10)} of ${due.size} questions",
                { start() },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            LvCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
                BasicText(
                    if (refs.isNotEmpty()) "Nothing to revise right now" else "No questions yet",
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink)
                )
                BasicText(
                    if (refs.isNotEmpty()) "Next questions come back " + human2(QuizRepo.nextDue(refs, now)) + "."
                    else "Pick a note below and tap “Make quiz”. Saathi writes 5 questions from it.",
                    style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 19.sp),
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }

        BasicText(
            "Make a quiz from",
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = LvTheme.colors.ink),
            modifier = Modifier.padding(top = 24.dp, bottom = 8.dp, start = 2.dp)
        )
        if (!hasKey(ctx)) {
            BasicText(
                "Add your Gemini key in Settings to make questions.",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 19.sp),
                modifier = Modifier.padding(start = 2.dp, bottom = 10.dp)
            )
        }
        if (sources.isEmpty()) {
            BasicText(
                "Your video notes and written notes will show up here.",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey),
                modifier = Modifier.padding(start = 2.dp, top = 6.dp)
            )
        }
        sources.forEach { (id, title, src) ->
            val n = QuizRepo.questionsFor(state, id)
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    .background(LvTheme.colors.card, RoundedCornerShape(22.dp))
                    .border(1.dp, LvTheme.colors.line, RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    val d = docs.firstOrNull { it.id == id }
                    BasicText(
                        (d?.sub ?: "") + (if (d != null) " · " + human(d.t) else ""),
                        style = LvType.small.copy(fontSize = 11.sp, color = LvTheme.colors.grey)
                    )
                    BasicText(
                        title.ifBlank { "Untitled" },
                        style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = LvTheme.colors.ink),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    if (n > 0) {
                        BasicText("$n questions", style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey), modifier = Modifier.padding(top = 2.dp))
                    }
                }
                if (pending.contains(id)) {
                    BasicText("Writing…", style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey))
                } else {
                    LvChip(if (n > 0) "More" else "Make quiz", onClick = { makeQuiz(id, title, src) })
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Tile(label: String, value: String, sub: String, modifier: Modifier) {
    LvCard(modifier = modifier, padding = 12.dp) {
        BasicText(label, style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey))
        BasicText(
            value,
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 28.sp, color = LvTheme.colors.ink),
            modifier = Modifier.padding(top = 5.dp)
        )
        BasicText(sub, style = LvType.small.copy(fontSize = 11.sp, color = LvTheme.colors.grey))
    }
}

@Composable
fun RevSessionScreen(onBack: () -> Unit) {
    val state by Repo.state.collectAsState()
    val initial = remember { ScreenState.revQueue }
    var queue by remember { mutableStateOf(initial) }
    var idx by remember { mutableIntStateOf(0) }
    var sel by remember { mutableStateOf<Int?>(null) }
    var show by remember { mutableStateOf(false) }
    var right by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableIntStateOf(0) }
    val mode = remember { ScreenState.revSessionMode }

    fun finish() {
        ScreenState.revQueue = emptyList()
        onBack()
    }

    fun record(ok: Boolean) {
        if (idx >= queue.size) return
        val item = queue[idx]
        if (item.retry) return
        Repo.update { st ->
            QuizRepo.record(st, QuizRepo.Ref(item.id, item.index, item.title, "item", Srs.Card()), ok, System.currentTimeMillis().toDouble())
        }
        if (ok) right++ else {
            wrong++
            queue = queue + item.copy(retry = true)
        }
    }

    LvScreen {
        LvTopBar("Revision", onBack = { finish() }, serif = true, titleSize = 28)
        if (idx >= queue.size) {
            val n = right + wrong
            val p = if (n > 0) Math.round(100.0 * right / n).toInt() else 0
            LvCard(modifier = Modifier.fillMaxWidth(), padding = 22.dp) {
                BasicText(
                    "$right / $n",
                    style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 44.sp, color = LvTheme.colors.ink),
                    modifier = Modifier.fillMaxWidth()
                )
                BasicText(
                    if (p >= 80) "Strong recall" else if (p >= 50) "Getting there" else "These need another look",
                    style = LvType.small.copy(fontSize = 14.sp, color = LvTheme.colors.grey)
                )
            }
            BasicText(
                "Questions you got right come back after a longer gap (1, 3, 7, 14, then 30 days). Missed ones come back tomorrow.",
                style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 19.sp),
                modifier = Modifier.padding(horizontal = 2.dp, vertical = 14.dp)
            )
            LvPill("Done", { finish() }, modifier = Modifier.fillMaxWidth())
            return@LvScreen
        }

        val item = queue[idx]
        val set = state.q.optJSONObject(item.id)
        val q = set?.optJSONArray("qs")?.optJSONObject(item.index)
        if (q == null) {
            BasicText("This question was removed.", style = LvType.small.copy(color = LvTheme.colors.grey))
            LvPill("Next", { idx++; sel = null; show = false }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            return@LvScreen
        }

        BasicText(
            "${idx + 1} / ${queue.size}" + (if (item.retry) " · try again" else "") + " · " + (set.optString("t")),
            style = LvType.small.copy(fontSize = 12.5.sp, color = LvTheme.colors.grey)
        )
        BasicText(
            q.optString("q"),
            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 23.sp, color = LvTheme.colors.ink, lineHeight = 30.sp),
            modifier = Modifier.padding(top = 10.dp, bottom = 18.dp)
        )

        val options = q.optJSONArray("o")
        val answer = q.optInt("a", 0)
        if (mode == "cards") {
            if (!show) {
                LvPill("Show answer", { show = true }, modifier = Modifier.fillMaxWidth())
            } else {
                LvCard(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp), padding = 16.dp) {
                    BasicText("Answer", style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey))
                    BasicText(
                        options?.optString(answer) ?: "",
                        style = LvType.strong.copy(fontSize = 16.sp, color = LvTheme.colors.ink, lineHeight = 23.sp),
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    if (q.optString("e").isNotBlank()) {
                        BasicText(
                            q.optString("e"),
                            style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey, lineHeight = 19.sp),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LvPill("Not yet", {
                        record(false); idx++; sel = null; show = false
                    }, modifier = Modifier.weight(1f), secondary = true)
                    LvPill("Knew it", {
                        record(true); idx++; sel = null; show = false
                    }, modifier = Modifier.weight(1f))
                }
            }
            return@LvScreen
        }

        listOf(0, 1, 2, 3).forEach { k ->
            val isSel = sel == k
            val correct = sel != null && k == answer
            val wrongPick = sel != null && isSel && k != answer
            val bg = when {
                correct -> Color(0xFF2E9E5B).copy(alpha = 0.12f)
                wrongPick -> Color(0xFFE5484D).copy(alpha = 0.10f)
                else -> LvTheme.colors.card
            }
            val border = when {
                correct -> Color(0xFF2E9E5B)
                wrongPick -> Color(0xFFE5484D)
                else -> LvTheme.colors.line
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    .lvClick(enabled = sel == null) {
                        sel = k
                        record(k == answer)
                    }
                    .background(bg, RoundedCornerShape(20.dp))
                    .border(1.5.dp, border, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                BasicText(
                    "ABCD"[k].toString(),
                    style = LvType.strong.copy(fontSize = 15.sp, color = LvTheme.colors.grey),
                    modifier = Modifier.padding(end = 8.dp)
                )
                BasicText(
                    options?.optString(k) ?: "",
                    style = LvType.body.copy(fontSize = 15.sp, color = LvTheme.colors.ink, lineHeight = 21.sp)
                )
            }
        }

        if (sel != null) {
            if (q.optString("e").isNotBlank()) {
                BasicText(
                    (if (sel == answer) "Correct. " else "Not quite. ") + q.optString("e"),
                    style = LvType.small.copy(fontSize = 13.5.sp, color = LvTheme.colors.grey, lineHeight = 20.sp),
                    modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp)
                )
            }
            LvPill(
                if (idx + 1 >= queue.size) "Finish" else "Next",
                { idx++; sel = null; show = false },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

private fun errMsg(err: String?): String = when (err) {
    "key" -> "Could not reach the server. Try again."
    "network" -> "No internet. Try again."
    else -> "Could not make the quiz. Try again."
}

private fun hasKey(ctx: Context): Boolean = try {
    app.learnvault.Store(ctx).key.isNotBlank()
} catch (e: Throwable) { false }

private fun human2(t: Double): String {
    if (t <= 0.0) return "later"
    val now = System.currentTimeMillis()
    val c = Calendar.getInstance()
    c.timeInMillis = now
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    val today = c.timeInMillis
    val clock = SimpleDateFormat("h:mm a", Locale.US).format(Date(t.toLong()))
    if (t < now + 3600000L) return "soon"
    if (t < today + 86400000L) return "today at $clock"
    if (t < today + 2 * 86400000L) return "tomorrow"
    return "on " + SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(t.toLong()))
}
