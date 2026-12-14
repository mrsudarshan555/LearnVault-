package app.learnvault.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.ItemsRepo
import app.learnvault.data.LvState
import app.learnvault.data.QuizRepo
import app.learnvault.data.Repo
import app.learnvault.data.Srs
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import androidx.compose.ui.platform.LocalContext

private const val DAYMS = 86_400_000L

private fun day0(t: Long): Long {
    val c = Calendar.getInstance(); c.timeInMillis = t
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

private fun pct(a: Double, b: Int): Int = if (b == 0) 0 else Math.floor(100.0 * a / b + 0.5).toInt()
private fun dlabel(t: Long): String = SimpleDateFormat("d MMM", Locale.UK).format(Date(t))

private class PRow(val l: String, val v: IntArray)
private class PStats(
    val c: IntArray, val tot: Int, val quality: Int, val rows: List<PRow>, val topics: List<Pair<String, Int>>,
    val ans: Int, val right: Int, val recall: Int?, val days: Int, val span: Int
)

/** HTML stats(a, b): the videos, notes and quiz answers between a and b. */
private fun stats(items: List<JSONObject>, state: LvState, a: Long, b: Long): PStats {
    val its = items.filter { val t = it.optLong("t", 0L); t in a until b }
    val nts = ArrayList<JSONObject>()
    for (i in 0 until state.notes.length()) state.notes.optJSONObject(i)?.let { n -> val t = n.optLong("t", 0L); if (t in a until b) nts.add(n) }
    val c = IntArray(3)
    its.forEach { c[it.optInt("cls", 0).coerceIn(0, 2)]++ }
    val tot = c[0] + c[1] + c[2]
    val span = Math.max(1, Math.round((b - a).toDouble() / DAYMS).toInt())
    val group = if (span > 31) 7 else 1
    val rows = ArrayList<PRow>()
    var s = a
    while (s < b) {
        val e = Math.min(b, s + group * DAYMS)
        val v = IntArray(3)
        its.forEach { x -> val t = x.optLong("t", 0L); if (t >= s && t < e) v[x.optInt("cls", 0).coerceIn(0, 2)]++ }
        val label = if (group > 1) dlabel(s) else if (span <= 7) SimpleDateFormat("EEE d", Locale.UK).format(Date(s)) else dlabel(s)
        rows.add(PRow(label, v))
        s += group * DAYMS
    }
    val top = LinkedHashMap<String, Int>()
    (its + nts).forEach { x ->
        val k = x.optString("folder").ifBlank { x.optString("topic") }
        if (k.isNotBlank()) top[k] = (top[k] ?: 0) + 1
    }
    val topics = top.entries.sortedByDescending { it.value }.take(6).map { it.key to it.value }
    val ql = state.qlog.filter { it.t >= a && it.t < b }
    val right = ql.sumOf { it.ok }
    val days = (its + nts).map { day0(it.optLong("t", 0L)) }.toSet().size
    return PStats(c, tot, pct(c[0] + c[1] / 2.0, tot), rows, topics, ql.size, right, if (ql.isEmpty()) null else pct(right.toDouble(), ql.size), days, span)
}

/** HTML insights(cur, prev, rc). */
private fun insights(cur: PStats, prev: PStats, rc: Int?): List<String> {
    val o = ArrayList<String>()
    if (cur.tot > 0 && prev.tot > 0) {
        val d = cur.tot - prev.tot
        o.add("You counted ${cur.tot} videos, reels and shorts" + (if (d > 0) " ($d more than the period before)." else if (d < 0) " (${-d} fewer than the period before)." else ", the same as the period before."))
    } else if (cur.tot > 0) o.add("You counted ${cur.tot} videos, reels and shorts in this period.")
    if (cur.tot >= 3) {
        val u = pct(cur.c[2].toDouble(), cur.tot)
        if (u >= 40) o.add("Useless videos are $u% of what you watched. Try swapping a few for something that fits your goal.")
        else if (pct(cur.c[0].toDouble(), cur.tot) >= 50) o.add("Good videos are ${pct(cur.c[0].toDouble(), cur.tot)}% of what you watched. That is a strong mix.")
    }
    if (cur.tot > 0 && prev.tot > 0 && cur.quality != prev.quality) o.add("Content quality is ${cur.quality}% (${if (cur.quality > prev.quality) "up" else "down"} from ${prev.quality}%).")
    if (cur.days > 0) o.add("You learned something on ${cur.days} of ${cur.span} days.")
    if (rc != null) o.add("You answered ${cur.ans} quiz questions and got $rc% right.")
    else if (cur.tot >= 3) o.add("No quiz answers yet in this period. Quizzing is what makes it stick.")
    return o
}

private class ScorePart(val l: String, val v: Int?, val d: String)
private class Score(val total: Int, val ready: Boolean, val parts: List<ScorePart>)

/** HTML learnScore(): 35% subjects understood, 35% quiz accuracy, 30% memory kept. */
private fun learnScore(state: LvState, items: List<JSONObject>): Score {
    val now = System.currentTimeMillis().toDouble()
    val folderIds = LinkedHashMap<String, MutableList<String>>()
    val valid = HashSet<String>()
    items.forEach { x ->
        val id = x.optString("id"); valid.add(id)
        val k = x.optString("folder").ifBlank { x.optString("topic") }.trim().lowercase()
        if (k.isNotEmpty()) folderIds.getOrPut(k) { ArrayList() }.add(id)
    }
    for (i in 0 until state.notes.length()) state.notes.optJSONObject(i)?.let { n ->
        val id = n.optString("id"); valid.add(id)
        val k = n.optString("folder").trim().lowercase()
        if (k.isNotEmpty()) folderIds.getOrPut(k) { ArrayList() }.add(id)
    }
    val refs = QuizRepo.refs(state, valid)
    var und = 0
    folderIds.values.forEach { ids -> if (refs.any { it.id in ids && it.card.st >= 1 }) und++ }
    val labels = folderIds.size
    val c30 = now - 30.0 * DAYMS
    val ql = state.qlog.filter { it.t >= c30 }
    val acc = if (ql.isEmpty()) null else Math.floor(100.0 * ql.sumOf { it.ok } / ql.size + 0.5).toInt()
    val aq = refs.filter { it.card.n > 0 }
    val kept = aq.count { it.card.st >= 2 && (it.card.due ?: 0.0) >= now - 7.0 * DAYMS }
    val ret = if (aq.isEmpty()) null else Math.floor(100.0 * kept / aq.size + 0.5).toInt()
    val topicsP = if (labels == 0) null else Math.floor(100.0 * und / labels + 0.5).toInt()
    val ready = ql.isNotEmpty() || aq.isNotEmpty()
    val total = if (ready) Math.floor(0.35 * (topicsP ?: 0) + 0.35 * (acc ?: 0) + 0.30 * (ret ?: 0) + 0.5).toInt() else 0
    return Score(total, ready, listOf(
        ScorePart("Subjects understood", topicsP, if (labels > 0) "$und of $labels subjects have a question you got right" else "Give your notes a subject (folder) first"),
        ScorePart("Quiz accuracy", acc, if (ql.isNotEmpty()) "${ql.size} answers in the last 30 days" else "No quiz answers yet"),
        ScorePart("Memory kept", ret, if (aq.isNotEmpty()) "$kept of ${aq.size} questions you remember on repeat" else "Do a revision to measure this")
    ))
}

@Composable
fun ProgressScreen(onBack: () -> Unit, onPage: (String) -> Unit = {}) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    var range by remember { mutableStateOf(7) }
    var ownAsk by remember { mutableStateOf(false) }
    var ownText by remember { mutableStateOf("30") }

    val now = System.currentTimeMillis()
    val b = day0(now) + DAYMS
    val a = b - range * DAYMS
    val cur = stats(items, state, a, b)
    val prev = stats(items, state, a - range * DAYMS, a)
    val ins = insights(cur, prev, cur.recall)
    val ret = Srs.recall(state.qlog, now.toDouble())
    val score = learnScore(state, items)
    val good = Color(0xFF2FA463); val amber = Color(0xFFE8A33A); val red = Color(0xFFE5484D)
    val cols = listOf(c.good, c.medium, c.useless)
    val labels = listOf("Good", "Medium", "Useless")

    LvScreen {
        LvTopBar(title = "Progress", onBack = onBack, serif = true, titleSize = 32)

        // ---------- Real Learning Score (HTML scoreCard) ----------
        LvCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val track = c.line
                Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(96.dp)) {
                        val sw = (if (score.ready) 10.dp else 8.dp).toPx()
                        val inset = sw / 2
                        val sz = Size(size.width - sw, size.height - sw)
                        drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = sz, style = Stroke(sw))
                        if (score.ready) drawArc(Color(0xFFFF7A1A), -90f, score.total * 3.6f, false, topLeft = Offset(inset, inset), size = sz, style = Stroke(sw, cap = StrokeCap.Butt))
                    }
                    BasicText(
                        if (score.ready) "${score.total}" else "\u2014",
                        style = TextStyle(fontFamily = LvFonts.serif, fontSize = if (score.ready) 30.sp else 26.sp, color = if (score.ready) c.ink else c.grey)
                    )
                }
                Column(Modifier.weight(1f)) {
                    BasicText("Real Learning Score", style = TextStyle(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink))
                    BasicText(
                        if (score.ready) "Out of 100. It counts what you understood and remember, not how many videos you watched."
                        else "Answer a few quiz questions to unlock your score. Videos watched are not counted in it.",
                        style = LvType.small.copy(fontSize = 12.5.sp, lineHeight = 18.sp, color = c.grey), modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
            score.parts.forEach { p ->
                val col = when { p.v == null -> c.line; p.v >= 70 -> good; p.v >= 40 -> amber; else -> red }
                Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText(p.l, style = LvType.body.copy(fontSize = 13.5.sp, color = c.ink))
                    BasicText(if (p.v == null) "\u2014" else "${p.v}%", style = LvType.body.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = c.ink))
                }
                Box(Modifier.fillMaxWidth().padding(top = 6.dp).height(6.dp).clip(RoundedCornerShape(6.dp)).background(c.line)) {
                    Box(Modifier.fillMaxWidth(((p.v ?: 0).coerceIn(0, 100)) / 100f).fillMaxHeight().background(col))
                }
                BasicText(p.d, style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey), modifier = Modifier.padding(top = 4.dp))
            }
        }

        // ---------- range chips ----------
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip("7 days", onClick = { range = 7 }, on = range == 7)
            LvChip("30 days", onClick = { range = 30 }, on = range == 30)
            val own = range != 7 && range != 30
            LvChip(if (own) "$range days" else "\u270E Your own", onClick = { ownText = if (own) "$range" else "30"; ownAsk = true }, on = own)
        }

        // ---------- two tiles ----------
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DsTile("Content quality", if (cur.tot > 0) "${cur.quality}%" else "\u2014", "Good = 1, Medium = \u00BD", Modifier.weight(1f))
            DsTile("Recall", if (ret == null) "\u2014" else "$ret%", "quiz answers, 30 days", Modifier.weight(1f))
        }

        // ---------- Day by day ----------
        LvCard(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                BasicText("Day by day", style = TextStyle(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink))
                BasicText("${cur.tot} total", style = LvType.small.copy(color = c.grey))
            }
            val rows = cur.rows
            val mx = Math.max(1, rows.maxOfOrNull { it.v[0] + it.v[1] + it.v[2] } ?: 1)
            val gap = if (rows.size > 14) 2.dp else 5.dp
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).height(130.dp), horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
                rows.forEach { r ->
                    val t = r.v[0] + r.v[1] + r.v[2]
                    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom) {
                        if (t == 0) Box(Modifier.fillMaxWidth().height(2.dp).background(c.line))
                        else for (k in intArrayOf(2, 1, 0)) if (r.v[k] > 0) Box(Modifier.fillMaxWidth().height((130f * r.v[k] / mx).dp).background(cols[k]))
                    }
                }
            }
            val every = if (rows.size > 10) Math.ceil(rows.size / 6.0).toInt() else 1
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(gap)) {
                rows.forEachIndexed { i, r ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        BasicText(if (i % every == 0) r.l.split(" ")[0] else "", maxLines = 1, softWrap = false,
                            style = LvType.small.copy(fontSize = if (rows.size > 10) 9.sp else 10.sp, color = c.grey))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                labels.forEachIndexed { i, l ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(cols[i]))
                        BasicText("$l ${cur.c[i]}", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                    }
                }
            }
        }

        // ---------- Top subjects ----------
        if (cur.topics.isNotEmpty()) {
            LvCard(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), padding = 16.dp) {
                BasicText("Top subjects", style = TextStyle(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink), modifier = Modifier.padding(bottom = 8.dp))
                cur.topics.forEach { (name, n) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        BasicText(name, style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.weight(1f))
                        BasicText("$n", style = LvType.body.copy(fontSize = 14.sp, color = c.ink))
                    }
                }
            }
        }

        // ---------- What stands out ----------
        LvCard(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), padding = 16.dp) {
            BasicText("What stands out", style = TextStyle(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink), modifier = Modifier.padding(bottom = 6.dp))
            if (ins.isNotEmpty()) BasicText(ins.joinToString("\n") { "\u2022 $it" }, style = LvType.body.copy(fontSize = 13.5.sp, lineHeight = 21.sp, color = c.ink))
            else BasicText("Count a few videos and this fills up.", style = LvType.small.copy(fontSize = 13.sp, color = c.grey))
        }

        LvPill("Make a report (PDF)", { onPage("rep") }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))

        Spacer(Modifier.height(8.dp))
        ProgressFocusBlock()
        Spacer(Modifier.height(10.dp))
    }

    if (ownAsk) {
        LvSheet({ ownAsk = false }) {
            BasicText("How many days back?", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = c.ink))
            BasicText("From 1 to 365 days.", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
            LvInput(ownText, { ownText = it.filter { ch -> ch.isDigit() }.take(3) }, number = true)
            LvPill("Show", {
                val n = ownText.toIntOrNull()
                if (n == null || n < 1 || n > 365) toast(ctx, "Type a number from 1 to 365")
                else { range = n; ownAsk = false }
            }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            LvPill("Cancel", { ownAsk = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }
}
