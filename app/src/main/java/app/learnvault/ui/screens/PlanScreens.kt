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
import androidx.compose.ui.text.TextStyle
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
import app.learnvault.ui.components.LvLabel
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** The focus-today block that used to be the whole Progress page. It now sits under the HTML-style learning report (ProgressPage.kt). */
@Composable
internal fun ProgressFocusBlock() {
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
    Column(Modifier.fillMaxWidth()) {
        LvSectionTitle("Focus today")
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
internal fun DsTile(label: String, value: String, sub: String, modifier: Modifier) {
    val c = LvTheme.colors
    LvCard(modifier = modifier, padding = 14.dp) {
        BasicText(label, style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
        BasicText(value, modifier = Modifier.padding(top = 6.dp), style = TextStyle(fontFamily = LvFonts.serif, fontSize = 32.sp, lineHeight = 35.sp, color = c.ink))
        BasicText(sub, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
    }
}

private fun dsMin(m: Int): String { val h = m / 60; val r = m % 60; return if (h > 0) "${h}h" + (if (r > 0) " ${r}m" else "") else "$r min" }

/** Daily summary page, copy of the HTML PGS.dsum (index.html 3757): the day in numbers first, then the evening settings. */
@Composable
fun DsumScreen(onBack: () -> Unit, onPage: (String) -> Unit = {}) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var rev by remember { mutableStateOf(0) }
    val st = remember(rev) { DailySummary.status(ctx) }
    val d = remember(rev) { DailySummary.counts(ctx) }
    var on by remember { mutableStateOf(st.optBoolean("on")) }
    var time by remember { mutableStateOf(st.optString("time", "21:00")) }
    var target by remember { mutableStateOf(st.optInt("target", 60)) }
    var empty by remember { mutableStateOf(st.optBoolean("empty")) }
    var ai by remember { mutableStateOf(st.optBoolean("ai")) }
    val state by Repo.state.collectAsState()
    val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    var todayNotes = 0; var firstTag = ""
    for (i in 0 until state.notes.length()) {
        val n = state.notes.optJSONObject(i) ?: continue
        if (n.optLong("t") >= today) { if (todayNotes == 0) firstTag = n.optJSONArray("tags")?.optString(0) ?: ""; todayNotes++ }
    }
    val videos = d.optInt("videos")
    val memLine = if (todayNotes > 0) "Today: $todayNotes note" + (if (todayNotes > 1) "s" else "") + " on #" + firstTag.ifBlank { "notes" } + "."
        else if (videos > 0) "Today: $videos video" + (if (videos > 1) "s" else "") + " saved, no own note yet." else ""
    val dateText = java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.ENGLISH).format(java.util.Date())
    val nextText = if (st.optBoolean("on") && st.optLong("next_at") > 0L) {
        val t = st.optLong("next_at")
        " Next: " + java.text.SimpleDateFormat("EEE", java.util.Locale.ENGLISH).format(java.util.Date(t)) + " " +
            java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(java.util.Date(t)) + "."
    } else ""
    val hint = LvType.small.copy(fontSize = 12.5.sp, lineHeight = 18.sp, color = c.grey)

    LvScreen {
        LvTopBar(title = "Daily summary", onBack = onBack, serif = true)
        LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 16.dp) {
            BasicText("Your day today", style = TextStyle(fontFamily = LvFonts.serif, fontSize = 19.sp, color = c.ink))
            BasicText("$dateText. Everything here is counted on this phone.", modifier = Modifier.padding(top = 6.dp), style = hint)
        }
        if (st.optString("ai_line").isNotBlank()) {
            LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) { BasicText(st.optString("ai_line"), style = LvType.body.copy(fontSize = 14.sp, lineHeight = 21.sp, color = c.ink)) }
        }
        if (memLine.isNotBlank()) {
            LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) { BasicText(memLine, style = LvType.body.copy(fontSize = 13.5.sp, lineHeight = 20.sp, color = c.ink)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DsTile("Focus", dsMin(d.optInt("focus")), d.optInt("pct").toString() + "% of your " + dsMin(d.optInt("target", 60)) + " goal", Modifier.weight(1f))
            DsTile("Notes made", d.optInt("notes").toString(), "your own notes today", Modifier.weight(1f))
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DsTile("Videos and reels", videos.toString(), "counted today", Modifier.weight(1f))
            DsTile("Revise", d.optInt("right").toString() + " / " + d.optInt("answered"), "answered right", Modifier.weight(1f))
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val sk = d.optInt("streak")
            DsTile("Streak", sk.toString() + (if (sk == 1) " day" else " days"), "in a row, something done", Modifier.weight(1f))
            DsTile("Tomorrow", d.optInt("due_tomorrow").toString(), "quiz questions to revise", Modifier.weight(1f))
        }
        if (d.optInt("due_tomorrow") > 0) LvChip("Revise now", onClick = { onPage("rev") }, on = true, modifier = Modifier.padding(top = 12.dp))

        BasicText("Every evening", modifier = Modifier.padding(top = 18.dp, bottom = 8.dp), style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
        LvCard(padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Evening summary", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                LvChip(if (on) "On" else "Off", onClick = { on = !on }, on = on)
            }
            BasicText("A short notification at the time you choose. Tap it to open this page.$nextText", modifier = Modifier.padding(top = 6.dp), style = hint)
            LvLabel("Time")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BasicText("Send at", style = LvType.small.copy(color = c.grey))
                LvChip(time, onClick = {
                    val hh = time.substringBefore(":").toIntOrNull() ?: 21; val mm = time.substringAfter(":", "0").toIntOrNull() ?: 0
                    android.app.TimePickerDialog(ctx, { _, h, m -> time = String.format(java.util.Locale.US, "%02d:%02d", h, m) }, hh, mm, false).show()
                })
            }
            LvLabel("Daily focus goal")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 60, 90).forEach { m -> LvChip(dsMin(m), onClick = { target = m }, on = target == m) }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(120, 180).forEach { m -> LvChip(dsMin(m), onClick = { target = m }, on = target == m) }
            }
            BasicText("The goal % in the summary is your focus minutes divided by this.", modifier = Modifier.padding(top = 6.dp), style = hint)
            LvLabel("If nothing was done today")
            LvChip(if (empty) "Still send it" else "Do not send", onClick = { empty = !empty }, on = empty)
            LvLabel("One line from the AI")
            LvChip(if (ai) "On" else "Off", onClick = { ai = !ai }, on = ai)
            BasicText("A short line about the best thing you did today. Only the numbers are sent, no notes and no goal text. It uses one AI call a day. Without it, or with no internet, you still get the full summary.",
                modifier = Modifier.padding(top = 6.dp), style = hint)
            if (on && !st.optBoolean("notif", true)) {
                BasicText("Notifications are off for LearnVault in the phone Settings. You can still open this page from here.", modifier = Modifier.padding(top = 10.dp), style = hint)
            }
            if (on && !st.optBoolean("exact", true)) {
                LvChip("Allow exact alarms", onClick = { onPage("alarmperm") }, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(16.dp))
            LvPill("Save", {
                if (time.isBlank()) toast(ctx, "Choose the time")
                else {
                    val err = DailySummary.save(ctx, JSONObject().put("on", on).put("time", time.trim())
                        .put("empty", empty).put("ai", ai).put("target", target).toString())
                    if (err != null) toast(ctx, err.take(160)) else { toast(ctx, if (on) "Daily summary is on" else "Daily summary is off"); rev++ }
                }
            }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            LvChip("Show the notification now", onClick = {
                val r = try { DailySummary.preview(ctx) } catch (e: Throwable) { "err" }
                toast(ctx, if (r == null) "Sent. Look at your notifications" else r.take(120))
            })
        }
    }
}
