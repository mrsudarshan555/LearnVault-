package app.learnvault.ui.screens

// Routine and alarms (HTML index.html 3407 to 3440: PGS.plan, PGS.planform, PGS.alarmform).
// Not compiled here. Run CI and send the log if there is an error.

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Alarms
import app.learnvault.StudyPlan
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvLabel
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

private val DOWN = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")   // day 1 = Monday, like the HTML

private fun isoDay(c: Calendar) =
    String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

data class RtSess(
    val subject: String = "",
    val from: String = "18:00",
    val to: String = "20:00",
    val dows: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    val items: String = ""
)

/** The routine the form is editing (HTML global PF). */
object RoutineDraft {
    var edit: Boolean = false
    var title by mutableStateOf("")
    var start by mutableStateOf("")
    var days by mutableStateOf("7")
    val ss = mutableStateListOf<RtSess>()

    fun openNew() {
        edit = false; title = ""; start = isoDay(Calendar.getInstance()); days = "7"
        ss.clear(); ss.add(RtSess())
    }

    fun openEdit(ctx: android.content.Context) {
        val p = StudyPlan.get(ctx)
        if (p == null) { openNew(); return }
        edit = true
        title = p.optString("title"); start = p.optString("start"); days = p.optInt("days", 7).toString()
        ss.clear()
        val arr = p.optJSONArray("sessions") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val z = arr.optJSONObject(i) ?: continue
            val d = z.optJSONArray("dows")
            val set = if (d != null && d.length() > 0) (0 until d.length()).map { d.optInt(it) }.toSet() else setOf(1, 2, 3, 4, 5, 6, 7)
            val its = z.optJSONArray("items") ?: JSONArray()
            ss.add(RtSess(z.optString("subject"), z.optString("from"), z.optString("to"), set, (0 until its.length()).joinToString("\n") { k -> its.optString(k) }))
        }
        if (ss.isEmpty()) ss.add(RtSess())
    }

    fun ensure() { if (ss.isEmpty()) openNew() }
}

// ---------- small shared pieces ----------

@Composable
private fun RtDays(sel: Set<Int>, onChange: (Set<Int>) -> Unit) {
    val c = LvTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (n in 1..7) {
            val on = n in sel
            Box(
                Modifier.weight(1f).height(38.dp)
                    .background(if (on) c.pill else c.chip, RoundedCornerShape(percent = 50))
                    .lvClick { onChange(if (on) sel - n else sel + n) },
                contentAlignment = Alignment.Center
            ) {
                BasicText(DOWN[n - 1], style = LvType.label.copy(fontSize = 12.sp, color = if (on) c.pillText else c.ink), maxLines = 1)
            }
        }
    }
}

@Composable
private fun RtTime(value: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.lvClick {
            val p = value.split(":")
            val h = p.getOrNull(0)?.toIntOrNull() ?: 18
            val m = p.getOrNull(1)?.toIntOrNull() ?: 0
            android.app.TimePickerDialog(ctx, { _, hh, mm -> onPick(String.format(Locale.US, "%02d:%02d", hh, mm)) }, h, m, true).show()
        }.background(c.card, shape).border(1.dp, c.line, shape).padding(16.dp)
    ) { BasicText(value.ifBlank { "--:--" }, style = LvType.body.copy(fontSize = 15.sp, color = c.ink)) }
}

@Composable
private fun RtDate(value: String, placeholder: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.lvClick {
            val p = value.split("-")
            val now = Calendar.getInstance()
            val y = p.getOrNull(0)?.toIntOrNull() ?: now.get(Calendar.YEAR)
            val mo = (p.getOrNull(1)?.toIntOrNull() ?: (now.get(Calendar.MONTH) + 1)) - 1
            val d = p.getOrNull(2)?.toIntOrNull() ?: now.get(Calendar.DAY_OF_MONTH)
            android.app.DatePickerDialog(ctx, { _, yy, mm, dd -> onPick(String.format(Locale.US, "%04d-%02d-%02d", yy, mm + 1, dd)) }, y, mo, d).show()
        }.background(c.card, shape).border(1.dp, c.line, shape).padding(16.dp)
    ) {
        BasicText(
            value.ifBlank { placeholder },
            style = LvType.body.copy(fontSize = 15.sp, color = if (value.isBlank()) c.grey else c.ink)
        )
    }
}

@Composable
private fun RtConfirm(text: String, onYes: () -> Unit, onNo: () -> Unit) {
    val c = LvTheme.colors
    LvSheet(onNo) {
        BasicText(text, style = LvType.body.copy(color = c.ink, fontSize = 15.sp, lineHeight = 21.sp), modifier = Modifier.padding(bottom = 14.dp))
        LvPill("Continue", onYes, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        LvPill("Cancel", onNo, modifier = Modifier.fillMaxWidth(), secondary = true)
    }
}

// ---------- Routine and alarms (PGS.plan) ----------

@Composable
fun PlanScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var rev by remember { mutableIntStateOf(0) }
    val plan = remember(rev) { StudyPlan.get(ctx) }
    val alarms = remember(rev) { Alarms.describe(ctx) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    LvScreen {
        LvTopBar(title = "Routine and alarms", onBack = onBack, serif = true, titleSize = 32)

        Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip("+ Add routine", on = true, onClick = { RoutineDraft.openNew(); onPage("planform") })
            LvChip("+ Add alarm", onClick = { onPage("alarmform") })
        }

        if (plan == null) {
            BasicText(
                "No routine yet. Open the talk screen and say it, for example: \u201C30 days, every day 6 to 8 in the evening, day 1 lesson 1, second subject at 9 pm\u201D. " +
                    "Your helper makes the plan, reads it back, and saves it after you say yes. For one alarm, say for example: \u201Ctomorrow 6 am, Bharat is on\u201D.",
                style = LvType.body.copy(color = c.grey, fontSize = 14.sp, lineHeight = 22.sp)
            )
        } else {
            val days = plan.optInt("days")
            val start = plan.optString("start")
            val di = dayIndex(start)
            val status = when {
                di == null -> ""
                di >= 0 && di < days -> " \u00B7 today is day " + (di + 1)
                di < 0 -> " \u00B7 starts in " + (-di) + " day(s)"
                else -> " \u00B7 finished"
            }
            BasicText(
                plan.optString("title").ifBlank { "My routine" },
                style = TextStyle(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink)
            )
            BasicText(
                "$days days from $start$status",
                style = LvType.small.copy(color = c.grey, fontSize = 13.sp),
                modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
            )
            val sessions = plan.optJSONArray("sessions") ?: JSONArray()
            for (zi in 0 until sessions.length()) {
                val z = sessions.optJSONObject(zi) ?: continue
                val dows = z.optJSONArray("dows")
                val dowText = if (dows != null && dows.length() in 1..6)
                    " \u00B7 " + (0 until dows.length()).joinToString(", ") { DOWN.getOrElse(dows.optInt(it) - 1) { "?" } }
                else " every day"
                val items = z.optJSONArray("items")
                val today = if (di != null && di >= 0 && di < days && items != null) items.optString(di, "") else ""
                LvCard(modifier = Modifier.padding(bottom = 10.dp), padding = 14.dp) {
                    BasicText(z.optString("subject"), style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                    BasicText(
                        z.optString("from") + " to " + z.optString("to") + dowText,
                        style = LvType.small.copy(color = c.grey, fontSize = 13.sp)
                    )
                    if (today.isNotBlank()) BasicText(
                        "Today: $today",
                        style = LvType.body.copy(fontSize = 14.sp, color = c.ink),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LvChip("Edit", onClick = { RoutineDraft.openEdit(ctx); onPage("planform") })
                        LvChip("Remove", onClick = {
                            if (sessions.length() <= 1) {
                                confirm = "This is the last session. Stop the whole routine?" to {
                                    StudyPlan.cancel(ctx); toast(ctx, "Routine stopped"); rev += 1
                                }
                            } else {
                                confirm = "Remove this session?" to {
                                    sessions.remove(zi)
                                    val err = StudyPlan.save(ctx, plan)
                                    toast(ctx, err ?: "Session removed"); rev += 1
                                }
                            }
                        })
                    }
                }
            }
            BasicText(
                "If alarms do not ring, set LearnVault to \u201CBattery: no restrictions\u201D in your phone settings.",
                style = LvType.small.copy(color = c.grey, fontSize = 12.5.sp, lineHeight = 19.sp)
            )
            Spacer(Modifier.height(6.dp))
            LvChip("Stop this routine", onClick = {
                StudyPlan.cancel(ctx); toast(ctx, "Routine stopped"); rev += 1
            })
        }

        if (alarms.length() > 0) {
            BasicText(
                "Single alarms",
                style = TextStyle(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink),
                modifier = Modifier.padding(top = 22.dp, bottom = 10.dp)
            )
            for (i in 0 until alarms.length()) {
                val a = alarms.optJSONObject(i) ?: continue
                val rd = a.optJSONArray("repeats_days")
                val sb = StringBuilder()
                if (a.optString("time").isNotBlank()) {
                    sb.append(a.optString("time"))
                    if (rd != null && rd.length() > 0) sb.append(" \u00B7 ").append((0 until rd.length()).joinToString(", ") { DOWN.getOrElse(rd.optInt(it) - 1) { "?" } })
                    sb.append(" \u00B7 ")
                }
                sb.append("next: ").append(a.optString("next"))
                if (a.optBoolean("gentle")) sb.append(" \u00B7 soft start ").append(a.optInt("rise_seconds")).append(" s")
                LvCard(modifier = Modifier.padding(bottom = 10.dp), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            BasicText(a.optString("label").ifBlank { "Alarm" }, style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                            BasicText(sb.toString(), style = LvType.small.copy(color = c.grey, fontSize = 13.sp))
                        }
                        LvChip("Remove", onClick = {
                            Alarms.cancel(ctx, a.optInt("id").toString()); toast(ctx, "Alarm removed"); rev += 1
                        })
                    }
                }
            }
        }
    }

    confirm?.let { (msg, yes) ->
        RtConfirm(msg, onYes = { confirm = null; yes() }, onNo = { confirm = null })
    }
}

/** Days from the plan's start date to today (HTML: Math.round((today - start) / 864e5)). */
private fun dayIndex(start: String): Int? = try {
    val p = start.split("-")
    val s = Calendar.getInstance().apply { clear(); set(p[0].toInt(), p[1].toInt() - 1, p[2].toInt(), 0, 0, 0) }
    val t = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
    Math.round((t.timeInMillis - s.timeInMillis) / 86_400_000.0).toInt()
} catch (e: Exception) { null }

// ---------- My routine form (PGS.planform) ----------

@Composable
fun PlanFormScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    RoutineDraft.ensure()
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    fun save() {
        val d = RoutineDraft
        val days = d.days.toIntOrNull() ?: 0
        if (days !in 1..366) { toast(ctx, "Days must be from 1 to 366"); return }
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d.start)) { toast(ctx, "Choose the start date"); return }
        val title = d.title.trim().ifBlank { "My routine" }
        val arr = JSONArray()
        for (z in d.ss) {
            if (z.from.isBlank() || z.to.isBlank()) { toast(ctx, "Choose the from and to time"); return }
            if (z.dows.isEmpty()) { toast(ctx, "Choose at least one day"); return }
            val lines = z.items.split("\n").map { it.trim() }.toMutableList()
            while (lines.isNotEmpty() && lines.last().isEmpty()) lines.removeAt(lines.size - 1)
            val o = JSONObject().put("from", z.from).put("to", z.to).put("subject", z.subject.trim().ifBlank { title })
                .put("items", JSONArray(lines))
            if (z.dows.size < 7) o.put("dows", JSONArray(z.dows.sorted()))
            arr.put(o)
        }
        val plan = JSONObject().put("title", title).put("start", d.start).put("days", days).put("sessions", arr)
        val doSave = {
            val err = StudyPlan.save(ctx, plan)
            if (err == null) { toast(ctx, "Routine saved"); onBack() } else toast(ctx, err)
        }
        if (StudyPlan.get(ctx) != null && !d.edit) {
            confirm = "You already have a routine. Saving this one replaces it. Continue?" to doSave
        } else doSave()
    }

    LvScreen {
        LvTopBar(title = "My routine", onBack = onBack, serif = true, titleSize = 32)

        LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) {
            LvLabel("Name (anything: Math, Gym, Guitar)", top = 0.dp)
            LvInput(RoutineDraft.title, { RoutineDraft.title = it }, placeholder = "Math")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    LvLabel("Start date")
                    RtDate(RoutineDraft.start, "Choose", { RoutineDraft.start = it }, Modifier.fillMaxWidth())
                }
                Column(Modifier.weight(1f)) {
                    LvLabel("How many days (1 to 366)")
                    LvInput(RoutineDraft.days, { RoutineDraft.days = it.filter { ch -> ch.isDigit() }.take(3) }, placeholder = "7")
                }
            }
        }

        RoutineDraft.ss.forEachIndexed { i, z ->
            LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Session " + (i + 1), style = LvType.strong.copy(fontSize = 15.sp, color = c.ink), modifier = Modifier.weight(1f))
                    if (RoutineDraft.ss.size > 1) LvChip("Remove", onClick = { RoutineDraft.ss.removeAt(i) })
                }
                LvLabel("Subject or activity")
                LvInput(z.subject, { RoutineDraft.ss[i] = RoutineDraft.ss[i].copy(subject = it) }, placeholder = "Math")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) {
                        LvLabel("From")
                        RtTime(z.from, { RoutineDraft.ss[i] = RoutineDraft.ss[i].copy(from = it) }, Modifier.fillMaxWidth())
                    }
                    Column(Modifier.weight(1f)) {
                        LvLabel("To")
                        RtTime(z.to, { RoutineDraft.ss[i] = RoutineDraft.ss[i].copy(to = it) }, Modifier.fillMaxWidth())
                    }
                }
                LvLabel("Which days")
                RtDays(z.dows) { RoutineDraft.ss[i] = RoutineDraft.ss[i].copy(dows = it) }
                LvLabel("Topic for each day (optional, one per line, line 1 = day 1)")
                LvInput(
                    z.items, { RoutineDraft.ss[i] = RoutineDraft.ss[i].copy(items = it) },
                    placeholder = "Lesson 1\nLesson 2", singleLine = false, minHeight = 100.dp
                )
                Spacer(Modifier.height(8.dp))
                val lg = app.learnvault.data.Repo.state.value.lang
                val word = if (lg == "Hindi") "पाठ" else if (lg == "Hinglish") "Paath" else "Lesson"
                LvChip("Auto-fill Lesson 1, 2, 3\u2026", onClick = {
                    val n = (RoutineDraft.days.toIntOrNull() ?: 1).coerceIn(1, 366)
                    RoutineDraft.ss[i] = RoutineDraft.ss[i].copy(items = (1..n).joinToString("\n") { "$word $it" })
                })
            }
        }

        LvChip("+ Add another session", onClick = { RoutineDraft.ss.add(RtSess()) }, modifier = Modifier.padding(bottom = 14.dp))
        LvPill("Save routine", { save() }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        LvChip("Cancel", onClick = onBack)
    }

    confirm?.let { (msg, yes) ->
        RtConfirm(msg, onYes = { confirm = null; yes() }, onNo = { confirm = null })
    }
}

// ---------- Alarm form (PGS.alarmform) ----------

@Composable
fun AlarmFormScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var time by remember { mutableStateOf("06:00") }
    var date by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var speak by remember { mutableStateOf("") }
    var dows by remember { mutableStateOf(setOf<Int>()) }
    var rise by remember { mutableIntStateOf(0) }

    LvScreen {
        LvTopBar(title = "Alarm", onBack = onBack, serif = true, titleSize = 32)
        LvCard(padding = 14.dp) {
            LvLabel("Name (optional)", top = 0.dp)
            LvInput(label, { label = it }, placeholder = "Wake up")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    LvLabel("Time")
                    RtTime(time, { time = it }, Modifier.fillMaxWidth())
                }
                Column(Modifier.weight(1f)) {
                    LvLabel("Date (empty = next time)")
                    RtDate(date, "Next time", { date = it }, Modifier.fillMaxWidth())
                    if (date.isNotBlank()) BasicText(
                        "Clear date", style = LvType.small.copy(color = c.grey, fontSize = 12.sp),
                        modifier = Modifier.padding(top = 4.dp).lvClick { date = "" }
                    )
                }
            }
            LvLabel("Repeat on these days (optional, the date is then ignored)")
            RtDays(dows) { dows = it }
            LvLabel("What should it say? (optional)")
            LvInput(speak, { speak = it }, placeholder = "Time to start")
            LvLabel("How loud when it rings?")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Full at once", 15 to "Soft start 15 s", 30 to "Soft start 30 s", 60 to "Soft start 60 s").forEach { (v, t) ->
                    Box(
                        Modifier.weight(1f).height(48.dp)
                            .background(if (rise == v) c.pill else c.chip, RoundedCornerShape(16.dp))
                            .lvClick { rise = v }.padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(
                            t, maxLines = 2,
                            style = LvType.label.copy(fontSize = 11.5.sp, lineHeight = 14.sp, color = if (rise == v) c.pillText else c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        )
                    }
                }
            }
            BasicText(
                "Soft start: the alarm begins quiet and grows to your phone alarm volume. After 5 minutes later it starts soft again.",
                style = LvType.small.copy(color = c.grey, fontSize = 12.5.sp, lineHeight = 18.sp),
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(Modifier.height(16.dp))
            LvPill("Save alarm", {
                if (time.isBlank()) { toast(ctx, "Choose the time"); return@LvPill }
                val o = JSONObject().put("time", time).put("label", label.trim().ifBlank { "Alarm" })
                if (speak.isNotBlank()) o.put("speak", speak.trim())
                if (dows.isNotEmpty()) o.put("days", JSONArray(dows.sorted())) else if (date.isNotBlank()) o.put("date", date)
                if (rise > 0) { o.put("gentle", true); o.put("rise_seconds", rise) }
                val r = Alarms.set(ctx, o)
                if (r.optBoolean("ok")) {
                    toast(ctx, "Alarm set for " + r.optString("rings_at")); onBack()
                } else toast(ctx, r.optString("error", "Could not set it"))
            }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            LvChip("Cancel", onClick = onBack)
        }
    }
}
