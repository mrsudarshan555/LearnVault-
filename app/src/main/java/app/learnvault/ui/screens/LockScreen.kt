package app.learnvault.ui.screens

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.AppLock
import app.learnvault.Bedtime
import app.learnvault.ChannelGate
import app.learnvault.GoalGuard
import app.learnvault.LockAskActivity
import app.learnvault.LockService
import app.learnvault.LvAdmin
import app.learnvault.StudyLock
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONObject

/*
 * "Phone lock" (pg 'lock' of the old page). Every section, text and action of the old page; the actions call the same Kotlin
 * classes the old bridge called (StudyLock, GoalGuard, ChannelGate, LockService, Bedtime, AppLock).
 */

private fun lkRem(ms: Long): String {
    var t = Math.max(0L, Math.round(ms / 1000.0)); val d = t / 86400; t -= d * 86400
    val h = t / 3600; t -= h * 3600; val m = t / 60; t -= m * 60
    val o = ArrayList<String>()
    if (d > 0) o.add("${d}d"); if (h > 0) o.add("${h}h"); if (m > 0) o.add("${m}m")
    if (d == 0L && h == 0L && (t > 0 || m == 0L)) o.add("${t}s")
    return if (o.isEmpty()) "0s" else o.joinToString(" ")
}

private fun apLeft(until: Long): String {
    val m = Math.max(0L, Math.round((until - System.currentTimeMillis()) / 60000.0))
    return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min"
}

@Composable
private fun Grey(text: String, size: Float = 13f, top: Int = 0, line: Float = 1.5f) {
    BasicText(text, style = LvType.body.copy(fontSize = size.sp, lineHeight = (size * line).sp, color = LvTheme.colors.grey), modifier = Modifier.padding(top = top.dp))
}

@Composable
private fun Lbl(text: String, first: Boolean = false) {
    BasicText(text, style = LvType.small.copy(fontSize = 12.sp, color = LvTheme.colors.grey), modifier = Modifier.padding(top = if (first) 0.dp else 14.dp, bottom = 6.dp))
}

@Composable
private fun Gl(text: String) {
    BasicText(text, style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp))
}

/** .pill.full.sm : full width, 46 high, 15px */
@Composable
private fun SmPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = modifier.fillMaxWidth().height(46.dp).lvClick(onClick = onClick)
            .shadow(8.dp, shape, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000)).background(c.pill, shape),
        contentAlignment = Alignment.Center
    ) { BasicText(text, style = LvType.label.copy(fontSize = 15.sp, color = c.pillText)) }
}

/** .chip (dk = pill colours when on, plain = orange when on) */
@Composable
private fun Mini(text: String, on: Boolean = false, dk: Boolean = true, small: Boolean = false, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    val bg = if (on) (if (dk) c.pill else c.orange) else c.chip
    val fg = if (on) (if (dk) c.pillText else Color.White) else c.ink
    Box(
        modifier = Modifier.lvClick(onClick = onClick)
            .shadow(4.dp, shape, ambientColor = Color(0x0D000000), spotColor = Color(0x0D000000)).background(bg, shape)
            .padding(horizontal = if (small) 12.dp else 16.dp, vertical = if (small) 7.dp else 9.dp),
        contentAlignment = Alignment.Center
    ) { BasicText(text, style = LvType.label.copy(fontSize = 13.sp, color = fg), maxLines = 1) }
}

@Composable
private fun NumField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, center: Boolean = false, hint: String = "") {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Box(modifier.background(c.chip, shape).border(1.dp, c.line, shape).padding(horizontal = if (center) 8.dp else 16.dp, vertical = if (center) 12.dp else 14.dp)) {
        if (value.isEmpty() && hint.isNotEmpty()) BasicText(hint, style = LvType.body.copy(fontSize = 15.sp, color = c.grey, textAlign = if (center) TextAlign.Center else TextAlign.Start), modifier = Modifier.fillMaxWidth())
        BasicTextField(
            value = value, onValueChange = { v -> onChange(v.filter { it.isDigit() }.take(5)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = LvType.body.copy(fontSize = 15.sp, color = c.ink, textAlign = if (center) TextAlign.Center else TextAlign.Start),
            cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun TimeField(value: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier.lvClick(onClick = {
            val p = value.split(":")
            val h = p.getOrNull(0)?.toIntOrNull() ?: 18; val m = p.getOrNull(1)?.toIntOrNull() ?: 0
            TimePickerDialog(ctx, { _, hh, mm -> onPick(String.format("%02d:%02d", hh, mm)) }, h, m, true).show()
        }).background(c.chip, shape).border(1.dp, c.line, shape).padding(16.dp)
    ) { BasicText(value, style = LvType.body.copy(fontSize = 15.sp, color = c.ink)) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun LockScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    var rev by remember { mutableIntStateOf(0) }
    val snap = rev

    val d: JSONObject = remember(snap) { try { LockService.sync(ctx.applicationContext); StudyLock.status(ctx.applicationContext) } catch (e: Throwable) { JSONObject() } }
    val gate: JSONObject = remember(snap) { try { ChannelGate.status(ctx.applicationContext) } catch (e: Throwable) { JSONObject() } }
    val gg: JSONObject = remember(snap) { try { GoalGuard.status(ctx.applicationContext) } catch (e: Throwable) { JSONObject() } }
    val bed: JSONObject = remember(snap) { try { Bedtime.status(ctx.applicationContext) } catch (e: Throwable) { JSONObject() } }
    val al: JSONObject = remember(snap) { try { AppLock.status(ctx.applicationContext) } catch (e: Throwable) { JSONObject() } }

    val dur = d.optJSONObject("duration") ?: JSONObject()
    val day = d.optJSONObject("daily") ?: JSONObject()
    val reel = d.optJSONObject("reels") ?: JSONObject()
    val waste = d.optJSONObject("waste") ?: JSONObject()

    var cd by remember { mutableStateOf("") }; var ch by remember { mutableStateOf("") }; var cm by remember { mutableStateOf("") }; var cs by remember { mutableStateOf("") }
    var fromT by remember(snap) { mutableStateOf(day.optString("from").ifBlank { "18:00" }) }
    var toT by remember(snap) { mutableStateOf(day.optString("to").ifBlank { "20:00" }) }
    val initDays: Set<Int> = remember(snap) {
        val a = day.optJSONArray("days"); val s = HashSet<Int>()
        if (a != null && a.length() > 0) for (i in 0 until a.length()) s.add(a.optInt(i)) else for (i in 1..7) s.add(i)
        s
    }
    var days by remember(snap) { mutableStateOf(initDays) }
    var rLimit by remember(snap) { mutableStateOf((if (reel.optInt("limit") > 0) reel.optInt("limit") else 20).toString()) }
    var rMin by remember(snap) { mutableStateOf((if (reel.optInt("minutes") > 0) reel.optInt("minutes") else 30).toString()) }
    var wLimit by remember(snap) { mutableStateOf((if (waste.optInt("limit") > 0) waste.optInt("limit") else 15).toString()) }
    var wMin by remember(snap) { mutableStateOf((if (waste.optInt("minutes") > 0) waste.optInt("minutes") else 30).toString()) }
    var confirm by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var accSheet by remember { mutableStateOf(false) }

    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val callPerms = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { rev++ }
    fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            try { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) } catch (e: Exception) { }
    }
    fun result(r: String?, okText: String) { toast(ctx, if (r == null || r == "ok") okText else r); rev++ }
    fun startAct(i: Intent) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Throwable) { toast(ctx, "Works in the Android app") } }
    fun lockFor(sec: Long) {
        val go = {
            val r = if (sec % 60L == 0L) StudyLock.setDuration(ctx.applicationContext, (sec / 60).toInt()) else StudyLock.setDurationSeconds(ctx.applicationContext, sec)
            if (r == null) askNotif()
            result(r, "Phone lock is on")
        }
        if (sec >= 43200) confirm = ("This lock is " + lkRem(sec * 1000) + " long and cannot be stopped once it starts. Continue?") to go else go()
    }

    val hindi = state.lang == "Hindi"
    val dn = if (hindi) listOf("सोम", "मंगल", "बुध", "गुरु", "शुक्र", "शनि", "रवि") else listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val acc = d.optBoolean("accessibility"); val admin = d.optBoolean("admin")

    LvScreen {
        LvTopBar(title = "Phone lock", onBack = onBack, serif = true)
        if (!d.optBoolean("android9")) {
            Grey("Phone lock needs Android 9 (API 28) or newer. This phone cannot use it, so nothing here will be turned on.", 14f, line = 1.6f)
            return@LvScreen
        }
        // Right now
        val rules = ArrayList<String>()
        if (dur.optBoolean("on")) rules.add("Timer: about " + lkRem(dur.optLong("end") - System.currentTimeMillis()) + " left")
        if (day.optBoolean("on")) rules.add("Every day " + day.optString("from") + " to " + day.optString("to"))
        if (reel.optBoolean("on")) rules.add("After " + reel.optInt("limit") + " reels: locked " + reel.optInt("minutes") + " min")
        if (waste.optBoolean("on")) rules.add("After " + waste.optInt("limit") + " useless min: locked " + waste.optInt("minutes") + " min")
        LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) {
            Grey("Right now")
            BasicText(if (rules.isNotEmpty()) rules.joinToString(" · ") else "No rule is on", style = LvType.strong.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink), modifier = Modifier.padding(top = 4.dp))
            if (d.optBoolean("strict")) Grey("Strict lock is on", 12.5f, 4)
        }
        if (!acc) {
            val sh = RoundedCornerShape(26.dp)
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).background(c.card, sh).border(1.5.dp, c.orange, sh).padding(horizontal = 14.dp, vertical = 12.dp)) {
                BasicText("Accessibility is off", style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                Grey("Reels, shorts and videos cannot be counted or closed until LearnVault is turned on in Accessibility. The plain time lock works through Device admin (see Strict lock below).", 12.5f, 4, 1.4f)
                SmPill("Open Accessibility settings", Modifier.padding(top = 8.dp)) { accSheet = true }
            }
        }
        if (acc && reel.optBoolean("on") && !d.optBoolean("reel_counting")) {
            LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) {
                BasicText("Reel counting is off", style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                Grey("The reel limit only counts while tracking is on. Turn on Start tracking.", 12.5f, 4, 1.4f)
            }
        }
        Grey("The phone locks again every time you unlock it. In normal mode, emergency calls, the dialer, alarms, Settings and LearnVault are never locked.", 13f, 0, 1.45f)
        Spacer(Modifier.height(12.dp))

        Column(Modifier.alpha(if (!acc && !admin) 0.55f else 1f)) {
            Gl("Lock now for")
            LvCard(padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(30, 60, 120).forEach { m -> Mini(if (m < 60) "$m min" else "${m / 60} hour" + (if (m > 60) "s" else "")) { lockFor(m * 60L) } }
                }
                Lbl("Or type your own time")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple("Days", cd, 0), Triple("Hours", ch, 1), Triple("Minutes", cm, 2), Triple("Seconds", cs, 3)).forEach { (n, v, k) ->
                        Column(Modifier.weight(1f)) {
                            Lbl(n, true)
                            NumField(v, { x -> when (k) { 0 -> cd = x; 1 -> ch = x; 2 -> cm = x; else -> cs = x } }, center = true, hint = "0")
                        }
                    }
                }
                SmPill("Lock for this time", Modifier.padding(top = 12.dp)) {
                    val tot = (cd.toLongOrNull() ?: 0) * 86400 + (ch.toLongOrNull() ?: 0) * 3600 + (cm.toLongOrNull() ?: 0) * 60 + (cs.toLongOrNull() ?: 0)
                    if (tot < 10) toast(ctx, "Type at least 10 seconds") else if (tot > 366L * 86400) toast(ctx, "The longest is 366 days") else lockFor(tot)
                }
                if (dur.optBoolean("on")) {
                    Grey("On · about " + lkRem(dur.optLong("end") - System.currentTimeMillis()) + " left.", 13f, 10)
                    Box(Modifier.padding(top = 8.dp)) { Mini("Cancel this timer") { result(StudyLock.clear(ctx.applicationContext, "duration"), "Turned off") } }
                }
            }

            Gl("Every day, at this time")
            LvCard(padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Lbl("From", true); TimeField(fromT, { fromT = it }) }
                    Column(Modifier.weight(1f)) { Lbl("To", true); TimeField(toT, { toT = it }) }
                }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mini("Every day", small = true) { days = (1..7).toSet() }
                    Mini("Weekdays", small = true) { days = (1..5).toSet() }
                    Mini("Weekend", small = true) { days = setOf(6, 7) }
                }
                FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    dn.forEachIndexed { i, n ->
                        val on = days.contains(i + 1)
                        val sh = RoundedCornerShape(percent = 50)
                        Box(
                            Modifier.widthIn(min = 62.dp).lvClick(onClick = { days = if (on) days - (i + 1) else days + (i + 1) })
                                .background(if (on) c.orange else Color.Transparent, sh).border(1.5.dp, if (on) c.orange else c.line, sh).padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) { BasicText(n, style = LvType.body.copy(fontSize = 13.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) Color.White else c.ink)) }
                    }
                }
                SmPill("Save daily window", Modifier.padding(top = 12.dp)) {
                    val r = StudyLock.setDaily(ctx.applicationContext, fromT, toT, days.sorted().joinToString(","))
                    if (r == null) askNotif(); result(r, "Daily window saved")
                }
                if (day.optBoolean("on")) {
                    val n = day.optJSONArray("days")?.length() ?: 0
                    Grey("On: " + day.optString("from") + " to " + day.optString("to") + " · " + (if (n > 0) "$n chosen day(s)" else "every day") + ".", 12.5f, 8)
                    Box(Modifier.padding(top = 8.dp)) { Mini("Turn this off") { result(StudyLock.clear(ctx.applicationContext, "daily"), "Turned off") } }
                }
            }

            Gl("After too many reels and shorts")
            LvCard(padding = 14.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Lbl("Reels + Shorts in a day", true); NumField(rLimit, { rLimit = it }) }
                    Column(Modifier.weight(1f)) { Lbl("Lock for (minutes)", true); NumField(rMin, { rMin = it }) }
                }
                SmPill("Save reel limit", Modifier.padding(top = 12.dp)) {
                    val r = StudyLock.setReels(ctx.applicationContext, rLimit.toIntOrNull() ?: 0, rMin.toIntOrNull() ?: 0)
                    if (r == null) askNotif(); result(r, "Reel limit saved")
                }
                if (reel.optBoolean("on")) {
                    Grey("On: after " + reel.optInt("limit") + " reels, locked for " + reel.optInt("minutes") + " minutes. Counted today: " + reel.optInt("count") + ".", 12.5f, 8)
                    Box(Modifier.padding(top = 8.dp)) { Mini("Turn this off") { result(StudyLock.clear(ctx.applicationContext, "reels"), "Turned off") } }
                }
            }

            val gm = gg.optInt("mode"); val gt = gg.optJSONObject("today") ?: JSONObject()
            Gl("After too much useless watching")
            LvCard(padding = 14.dp) {
                Grey("Adds up the minutes you spend on reels, shorts and videos that are not for your goal. Needs Goal guard (below) to be on. Today: " + gt.optInt("bad_min") + " min useless, " + gt.optInt("mid_min") + " min medium, " + gt.optInt("good_min") + " min good.", 13f, 0, 1.5f)
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Lbl("Useless minutes in a day", true); NumField(wLimit, { wLimit = it }) }
                    Column(Modifier.weight(1f)) { Lbl("Lock for (minutes)", true); NumField(wMin, { wMin = it }) }
                }
                SmPill("Save useless-time limit", Modifier.padding(top = 12.dp)) {
                    val r = StudyLock.setWaste(ctx.applicationContext, wLimit.toIntOrNull() ?: 0, wMin.toIntOrNull() ?: 0)
                    if (r == null) askNotif(); result(r, "Useless-time limit saved")
                }
                if (waste.optBoolean("on")) {
                    Grey("On: after " + waste.optInt("limit") + " useless minutes, locked for " + waste.optInt("minutes") + " minutes. Counted today: " + waste.optInt("used_min") + " min.", 12.5f, 8)
                    Box(Modifier.padding(top = 8.dp)) { Mini("Turn this off") { result(StudyLock.clear(ctx.applicationContext, "waste"), "Turned off") } }
                }
            }

            Gl("Goal guard")
            LvCard(padding = 14.dp) {
                Grey("Checks every reel, short and YouTube video against your goal. A video or reel that is not for your goal is counted toward the limits above and, in Close mode, closed. Title and channel name of each one go to Gemini.", 13f, 0, 1.5f)
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Off", "Count only", "Close them").forEachIndexed { i, n ->
                        Mini(n, on = gm == i, dk = false) {
                            val r = GoalGuard.setMode(ctx.applicationContext, i)
                            result(r, if (i == 2) "On. What is not for your goal is closed" else if (i == 1) "On. Only what is not for your goal counts" else "Goal guard is off")
                        }
                    }
                }
                Grey(if (gm == 0) "Off: every reel and short counts." else if (gm == 1) "Count only: only reels and shorts not for your goal count." else "Close them: what is not for your goal is closed at once, and counted.", 12.5f, 8, 1.45f)
                if (gm > 0) {
                    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicText("When it is not sure", style = LvType.body.copy(fontSize = 13.5.sp, color = c.ink), modifier = Modifier.weight(1f))
                        Mini("Treat as not for me", on = gg.optBoolean("unsure_bad"), dk = false) { GoalGuard.setUnsureBad(ctx.applicationContext, true); rev++ }
                        Mini("Let it pass", on = !gg.optBoolean("unsure_bad"), dk = false) { GoalGuard.setUnsureBad(ctx.applicationContext, false); rev++ }
                    }
                }
                val list = gate.optJSONArray("list")
                if (list != null && list.length() > 0) {
                    Lbl("Channels seen")
                    for (i in 0 until list.length()) {
                        val ch0 = list.optJSONObject(i) ?: continue
                        val v = ch0.optString("v"); val s = ch0.optString("s"); val k = ch0.optString("k")
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                BasicText(ch0.optString("n"), maxLines = 1, overflow = TextOverflow.Ellipsis, style = LvType.body.copy(fontSize = 13.5.sp, color = c.ink))
                                BasicText((if (v == "good") "For my goal" else if (v == "bad") "Not for my goal" else "Not sure") + (if (s == "user") " · you chose" else " · Gemini"), style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                            }
                            Mini("Good", on = v == "good" && s == "user", dk = false) { ChannelGate.mark(ctx.applicationContext, k, "good"); rev++ }
                            Mini("Bad", on = v == "bad" && s == "user", dk = false) { ChannelGate.mark(ctx.applicationContext, k, "bad"); rev++ }
                            Mini("Ask again", dk = false) { ChannelGate.mark(ctx.applicationContext, k, "forget"); rev++ }
                        }
                    }
                }
            }

            Gl("Need a call while locked?")
            LvCard(padding = 14.dp) {
                Grey("While a lock is on, press the power button. An AI screen shows over the lock screen. Say or type who to call, for example: call Mummy. The AI places the call without unlocking the phone. It can only place calls, nothing else.", 13f, 0, 1.55f)
                Grey(if (d.optBoolean("call_perms")) "Calls and contacts: allowed." else "Calls and contacts: not allowed yet.", 12.5f, 10)
                if (!d.optBoolean("call_perms")) SmPill("Allow calls and contacts", Modifier.padding(top = 8.dp)) { try { callPerms.launch(arrayOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS)) } catch (e: Throwable) { } }
                Grey(if (d.optBoolean("overlay")) "Display over other apps: allowed." else "Display over other apps: not allowed yet. Without it the AI screen cannot show over the lock screen.", 12.5f, 10)
                if (!d.optBoolean("overlay")) SmPill("Allow Display over other apps", Modifier.padding(top = 8.dp)) {
                    val tries = listOf(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName)),
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                    )
                    var done = false
                    for (i in tries) { if (!done) try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); done = true } catch (e: Exception) { } }
                    if (!done) toast(ctx, "Open Settings, then Apps, then LearnVault, then Display over other apps")
                }
                Lbl("Keep calls open")
                Grey("On: the Phone and Contacts apps are not locked in strict mode, so you can call normally. Off: calls only through the AI.", 12.5f, 0, 1.5f)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Mini("On", on = d.optBoolean("allow_calls"), dk = false) { result(StudyLock.setAllowCalls(ctx.applicationContext, true), "Calls stay open") }
                    Mini("Off", on = !d.optBoolean("allow_calls"), dk = false) { result(StudyLock.setAllowCalls(ctx.applicationContext, false), "Calls only through the AI") }
                }
                Box(Modifier.padding(top = 12.dp)) { Mini("Try the AI call screen") { startAct(Intent(ctx, LockAskActivity::class.java)) } }
            }

            Gl("Bedtime")
            LvCard(padding = 14.dp) {
                Grey("Your sleep time and wake time. A reminder before bed, and the apps you chose stay closed all night.", 13f, 0, 1.5f)
                Grey(if (bed.optBoolean("on")) (if (bed.optBoolean("running")) "Running now" else if (bed.optBoolean("skipped")) "Tonight is skipped" else bed.optString("bed") + " to " + bed.optString("wake")) else "Off", 13f, 8)
                SmPill("Set up Bedtime", Modifier.padding(top = 10.dp)) { onPage("bedtime") }
            }

            Gl("Lock these apps")
            LvCard(padding = 14.dp) {
                Grey("Pick the apps you want closed. Opening one sends you straight back home.", 13f, 0, 1.5f)
                val pk = al.optJSONArray("pkgs")?.length() ?: 0
                Grey(if (al.optBoolean("on")) (pk.toString() + " app(s) locked" + (if (al.optLong("until") > 0) " · ends in " + apLeft(al.optLong("until")) else if (al.optString("from").isNotEmpty()) " · " + al.optString("from") + " to " + al.optString("to") else " · until I stop it") + (if (al.optBoolean("active")) " · running now" else "")) else "Off", 13f, 8)
                SmPill("Choose apps", Modifier.padding(top = 10.dp)) { onPage("applock") }
            }

            Gl("Stopping it")
            LvCard(padding = 14.dp) {
                val sw = d.optInt("stop_wait", -1)
                if (d.has("stop_wait") && sw > 0) {
                    BasicText("You asked to stop it", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                    Grey("Wait about " + Math.ceil(sw / 60.0).toInt() + " min, then come back and confirm. The wait is on purpose, so you do not quit on an impulse. You are never stuck.", 13f, 6, 1.5f)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Mini("Check again") { rev++ }
                        Mini("Keep the lock on", dk = false) { StudyLock.stopCancel(ctx.applicationContext); rev++ }
                    }
                } else if (d.has("stop_wait") && sw == 0) {
                    BasicText("Still want to stop?", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                    Grey("The wait is over. If you stop now, the whole lock is turned off.", 13f, 6, 1.5f)
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Mini("Yes, turn the whole lock off") { result(StudyLock.clear(ctx.applicationContext, "all"), "Turned off") }
                        Mini("No, keep it on", dk = false) { StudyLock.stopCancel(ctx.applicationContext); rev++ }
                    }
                } else {
                    Grey(if (d.optBoolean("active")) "You can always stop a lock: ask, wait 2 minutes, then confirm." else "No lock is running.", 13f, 0, 1.5f)
                    Box(Modifier.padding(top = 10.dp)) {
                        if (d.optBoolean("active")) Mini("I need to stop this lock") { val r = StudyLock.stopAsk(ctx.applicationContext); if (r == null || r == "ok") toast(ctx, "Wait 2 minutes, then confirm") else toast(ctx, r); rev++ }
                        else Mini("Turn the whole lock off") { result(StudyLock.clear(ctx.applicationContext, "all"), "Turned off") }
                    }
                }
            }
        }

        // Strict lock (red box)
        val red = Color(0xFFE5484D)
        val rs = RoundedCornerShape(22.dp)
        Column(Modifier.fillMaxWidth().padding(top = 26.dp).background(Color(0x21E5484D), rs).border(3.dp, red, rs).padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 16.dp)) {
            BasicText("Strict lock", style = LvType.strong.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = red))
            Grey("The phone locks again within a fraction of a second after every unlock, so you cannot even touch the home screen. While it runs the rules cannot be edited, but you can always stop it: tap “I need to stop this lock” and wait 2 minutes. Only emergency calls, alarms and, if you keep them open, the Phone and Contacts apps still work. For an urgent call, press the power button and tell the AI on the lock screen. It ends by itself when the time is over.", 13f, 6, 1.55f)
            val busy = d.optString("strict_busy")
            if (busy.isNotEmpty()) Box(Modifier.padding(top = 10.dp).fillMaxWidth().background(Color(0x2EE5484D), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                BasicText(busy, style = LvType.strong.copy(fontSize = 13.sp, color = c.ink))
            }
            Lbl("Step 1: Device admin")
            Grey(if (admin) "On. It can only lock the screen, nothing else. You can turn it off any time in Android Settings." else "Off. Needed: it makes the lock instant. It can only lock the screen, nothing else.", 12.5f, 0, 1.5f)
            if (!admin) SmPill("Turn on Device admin", Modifier.padding(top = 8.dp)) {
                startAct(Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, android.content.ComponentName(ctx.applicationContext, LvAdmin::class.java))
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "LearnVault only gets the power to lock the screen. It lets the lock work at once after every unlock. You can turn it off any time in Android Settings."))
            }
            Lbl("Strict mode")
            Grey("Always on. There is no switch for it.", 12.5f, 0, 1.5f)
            Lbl("To stop it or uninstall")
            Grey("You can stop a running lock above (ask, wait 2 minutes, confirm). LearnVault never blocks uninstalling. To uninstall: 1) open Settings, Security, Device admin apps, choose LearnVault and tap Deactivate, 2) uninstall the app as usual. Android asks for step 1 because the app uses device admin to lock your phone.", 12.5f, 0, 1.55f)
            Box(Modifier.padding(top = 10.dp)) {
                Mini("Open Device admin apps") {
                    try { ctx.startActivity(Intent().setClassName("com.android.settings", "com.android.settings.DeviceAdminSettings").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    catch (e: Throwable) { startAct(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                }
            }
        }
    }

    val cf = confirm
    if (cf != null) {
        LvSheet(onDismiss = { confirm = null }) {
            BasicText(cf.first, style = LvType.body.copy(fontSize = 15.sp, color = c.ink))
            Spacer(Modifier.height(14.dp))
            LvPill("Continue", onClick = { confirm = null; cf.second() }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            LvPill("Cancel", onClick = { confirm = null }, modifier = Modifier.fillMaxWidth(), secondary = true)
        }
    }
    if (accSheet) {
        LvSheet(onDismiss = { accSheet = false }) {
            BasicText("Accessibility access", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                BasicText(
                    "LearnVault asks for the Accessibility service. It is optional: notes, quizzes and revision work without it.\n\n" +
                        "What it is used for:\n" +
                        "• notice reels and Shorts on screen in apps such as YouTube and Instagram, count them, and warn you at your daily limit\n" +
                        "• close Shorts, reels or the apps you chose, and send you to the home screen, when you start App lock, Phone lock or a focus session\n" +
                        "• in YouTube Study Mode, read the title and channel of the video on screen to check it against your goal\n\n" +
                        "What it reads: the name of the open app and on-screen text, labels and ids, only for the jobs above. It skips password and text-entry fields. While tracking reels (Android 11+) it saves a small thumbnail of the reel on your phone only.\n\n" +
                        "What leaves your phone: only the video title and channel for Study Mode and Goal guard, sent through LearnVault’s server to Google Gemini. We do not keep them.\n\n" +
                        "You can turn it off any time in Android Settings > Accessibility.",
                    style = LvType.body.copy(fontSize = 14.sp, lineHeight = 21.sp, color = c.grey)
                )
            }
            Spacer(Modifier.height(14.dp))
            LvPill("Agree and continue", onClick = { accSheet = false; startAct(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            LvPill("No thanks", onClick = { accSheet = false }, modifier = Modifier.fillMaxWidth(), secondary = true)
        }
    }
}
