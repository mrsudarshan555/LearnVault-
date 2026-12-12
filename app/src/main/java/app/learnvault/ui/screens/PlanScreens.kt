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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.DailySummary
import app.learnvault.StudyPlan
import app.learnvault.data.DayStats
import app.learnvault.data.ItemsRepo
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

@Composable
fun PlanScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val plan = remember { StudyPlan.get(ctx) }
    LvScreen {
        LvTopBar(title = "Study plan", onBack = onBack, serif = true, titleSize = 32)
        BasicText("A plan turns your goal into sessions that ring on time. Each session can name what to study that day.",
            style = LvType.body.copy(color = c.grey))
        if (plan == null) {
            LvCard(modifier = Modifier.padding(top = 14.dp), padding = 18.dp) {
                BasicText("No plan yet", style = LvType.strong.copy(fontSize = 19.sp, color = c.ink))
                BasicText("Choose a subject, a start date and daily times.", style = LvType.small.copy(color = c.grey))
                Spacer(Modifier.height(12.dp))
                LvPill("Make a plan", { onPage("planform") }, modifier = Modifier.fillMaxWidth())
            }
        } else {
            val sessions = plan.optJSONArray("sessions") ?: JSONArray()
            LvSectionTitle("${plan.optInt("days")} days from ${plan.optString("start")}")
            sessions.let {
                for (i in 0 until it.length()) {
                    val s = it.optJSONObject(i) ?: continue
                    LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                        BasicText(s.optString("subject", "Study"), style = LvType.strong.copy(color = c.ink))
                        BasicText("${s.optString("from")} to ${s.optString("to")}", style = LvType.small.copy(color = c.grey))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LvChip("New plan", onClick = { onPage("planform") })
                LvChip("Cancel plan", onClick = {
                    StudyPlan.cancel(ctx); toast(ctx, "Plan cancelled"); onBack()
                })
            }
        }
    }
}

@Composable
fun PlanFormScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var subject by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())) }
    var days by remember { mutableStateOf("30") }
    var from by remember { mutableStateOf("18:00") }
    var to by remember { mutableStateOf("19:00") }

    LvScreen {
        LvTopBar(title = "New plan", onBack = onBack)
        BasicText("Keep it small enough to follow. One subject and one daily block is a good start.",
            style = LvType.body.copy(color = c.grey))
        LvSectionTitle("Subject")
        LvInput(subject, { subject = it }, placeholder = "e.g. Polity, Python, Editing")
        LvSectionTitle("Dates and time")
        BasicText("Start", style = LvType.small.copy(color = c.grey))
        LvInput(start, { start = it }, placeholder = "2026-12-11")
        Spacer(Modifier.height(8.dp))
        BasicText("How many days", style = LvType.small.copy(color = c.grey))
        LvInput(days, { days = it }, placeholder = "30")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Column(Modifier.weight(1f)) {
                BasicText("From", style = LvType.small.copy(color = c.grey))
                LvInput(from, { from = it }, placeholder = "18:00")
            }
            Column(Modifier.weight(1f)) {
                BasicText("To", style = LvType.small.copy(color = c.grey))
                LvInput(to, { to = it }, placeholder = "19:00")
            }
        }
        Spacer(Modifier.height(16.dp))
        LvPill("Save plan", {
            val n = days.toIntOrNull() ?: 0
            val session = JSONObject().put("subject", subject.trim().ifBlank { "Study" }).put("from", from.trim()).put("to", to.trim())
                .put("items", JSONArray())
            val plan = JSONObject().put("start", start.trim()).put("days", n).put("sessions", JSONArray().put(session))
            val err = StudyPlan.save(ctx, plan)
            if (err != null) toast(ctx, err) else { toast(ctx, "Plan saved"); onBack() }
        }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun ProgressScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    val counts = remember { DailySummary.counts(ctx) }
    val stats = remember(items.size) {
        DayStats.compute(
            items.mapNotNull { o ->
                val t = o.optLong("t", 0L) / 1000.0
                if (t <= 0.0) null
                else DayStats.Item(t, o.optInt("cls", 1), 0, o.optString("topic").ifBlank { null }, o.optString("summary").isNotBlank())
            },
            System.currentTimeMillis() / 1000.0,
            java.util.TimeZone.getDefault()
        )
    }
    LvScreen {
        LvTopBar(title = "Progress", onBack = onBack, serif = true, titleSize = 32)
        LvCard(padding = 18.dp) {
            Row(verticalAlignment = Alignment.Bottom) {
                BasicText("${counts.optInt("focus")}", style = LvType.title.copy(fontSize = 44.sp, color = c.ink))
                BasicText(" / ${counts.optInt("target", 60)} min focus today", modifier = Modifier.padding(start = 6.dp, bottom = 7.dp),
                    style = LvType.small.copy(color = c.grey))
            }
            Box(Modifier.fillMaxWidth().height(8.dp).background(c.chip, RoundedCornerShape(50))) {
                Box(Modifier.fillMaxWidth((counts.optInt("pct").coerceIn(0, 100)) / 100f).height(8.dp).background(c.orange, RoundedCornerShape(50)))
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Stat("Notes", "${counts.optInt("notes")}")
                Stat("Videos", "${counts.optInt("videos")}")
                Stat("Quiz", "${counts.optInt("right")}/${counts.optInt("answered")}")
                Stat("Streak", "${counts.optInt("streak")}d")
            }
        }
        LvSectionTitle("Last 7 days")
        LvCard(padding = 16.dp) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
                stats.days.forEachIndexed { i, d ->
                    val total = d.sum()
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier.size(width = 22.dp, height = (12 + Math.min(48, total * 8)).dp)
                                .background(if (i == 6) c.orange else c.soft, RoundedCornerShape(7.dp))
                        )
                        Spacer(Modifier.height(5.dp))
                        BasicText(if (i == 6) "Today" else "-${6 - i}d", style = LvType.small.copy(color = c.grey, fontSize = 10.sp))
                    }
                }
            }
        }
        LvSectionTitle("What you saved")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            StatCard("Good", "${stats.week[0]}", c.good, Modifier.weight(1f))
            StatCard("Medium", "${stats.week[1]}", c.medium, Modifier.weight(1f))
            StatCard("Useless", "${stats.week[2]}", c.useless, Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        LvCard(padding = 14.dp) {
            BasicText("${state.notes.length()} notes · ${stats.topics} topics · ${state.qlog.size} quiz answers", style = LvType.body.copy(color = c.ink))
        }
    }
}

@Composable
private fun Stat(name: String, value: String) {
    val c = LvTheme.colors
    Column {
        BasicText(value, style = LvType.strong.copy(fontSize = 18.sp, color = c.ink))
        BasicText(name, style = LvType.small.copy(color = c.grey))
    }
}

@Composable
private fun StatCard(name: String, value: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    val c = LvTheme.colors
    Column(
        modifier = modifier.background(c.card, RoundedCornerShape(16.dp)).padding(14.dp)
    ) {
        BasicText(value, style = LvType.title.copy(fontSize = 28.sp, color = color))
        BasicText(name, style = LvType.small.copy(color = c.grey))
    }
}

@Composable
fun DsumScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val st = remember { DailySummary.status(ctx) }
    var on by remember { mutableStateOf(st.optBoolean("on")) }
    var time by remember { mutableStateOf(st.optString("time", "21:00")) }
    var target by remember { mutableStateOf(st.optInt("target", 60).toString()) }
    var ai by remember { mutableStateOf(st.optBoolean("ai")) }

    LvScreen {
        LvTopBar(title = "Daily summary", onBack = onBack)
        BasicText("One short recap each evening: focus minutes, notes, videos and quiz. No note text is sent.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Evening summary", style = LvType.label.copy(color = c.ink))
                    BasicText("At $time", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = on, onChange = { on = it })
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Warm AI line", style = LvType.label.copy(color = c.ink))
                    BasicText("One sentence about the best thing today.", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = ai, onChange = { ai = it })
            }
        }
        LvSectionTitle("Time and target")
        BasicText("Summary time", style = LvType.small.copy(color = c.grey))
        LvInput(time, { time = it }, placeholder = "21:00")
        Spacer(Modifier.height(8.dp))
        BasicText("Daily focus target (minutes)", style = LvType.small.copy(color = c.grey))
        LvInput(target, { target = it }, placeholder = "60")
        Spacer(Modifier.height(14.dp))
        LvPill("Save", {
            val err = DailySummary.save(ctx, JSONObject().put("on", on).put("time", time.trim())
                .put("empty", false).put("ai", ai).put("target", target.toIntOrNull() ?: 60).toString())
            if (err != null) toast(ctx, err.take(160)) else toast(ctx, "Summary saved")
        }, modifier = Modifier.fillMaxWidth())
        if (st.optString("ai_line").isNotBlank()) {
            LvSectionTitle("Today")
            BasicText(st.optString("ai_line"), style = LvType.body.copy(color = c.ink))
        }
    }
}
