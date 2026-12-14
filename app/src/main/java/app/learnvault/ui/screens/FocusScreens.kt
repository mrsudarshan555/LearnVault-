package app.learnvault.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Alarms
import app.learnvault.AppLock
import app.learnvault.Bedtime
import app.learnvault.FocusGuard
import app.learnvault.Store
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvLabel
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import app.learnvault.ui.theme.LvFonts
import app.learnvault.Mindful
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.learnvault.ui.components.LvBlurWhile
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import app.learnvault.AppLimits
import app.learnvault.FocusSched
import app.learnvault.StudyAllow
import app.learnvault.data.FocusSession
import app.learnvault.data.FocusStore
import app.learnvault.ui.icons.LvIcon

private data class FocusPick(
    val title: String,
    val options: List<Pair<Int, String>>,
    val selected: Int,
    val onPick: (Int) -> Unit
)

private fun focusFm(minutes: Int): String {
    val h = minutes / 60
    val r = minutes % 60
    return when {
        h > 0 && r > 0 -> "$h hour${if (h == 1) "" else "s"} $r mins"
        h > 0 -> "$h hour${if (h == 1) "" else "s"}"
        else -> "$r mins"
    }
}

private fun focusBreaks(n: Int): String = "$n break${if (n == 1) "" else "s"}"

private fun focusTime(ms: Long): String {
    val s = ((ms + 999L) / 1000L).coerceAtLeast(0L)
    val h = s / 3600L
    val m = (s % 3600L) / 60L
    val sec = s % 60L
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec)
    else String.format(Locale.US, "%02d:%02d", m, sec)
}

private fun focusSchedText(s: JSONObject): String {
    if (!s.optBoolean("on", false)) return "Off"
    val days = s.optJSONArray("days") ?: JSONArray()
    val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val d = if (days.length() == 0) "Every day" else (0 until days.length()).mapNotNull { i -> names.getOrNull(days.optInt(i) - 1) }.joinToString(" ")
    return "${s.optString("time", "18:00")} · $d · ${focusFm(s.optInt("mins", 60))}"
}

@Composable
fun FocusScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val ctx = LocalContext.current
    var cfg by remember { mutableStateOf(FocusSession.cfg(ctx)) }
    var run by remember { mutableStateOf(FocusSession.state(ctx)) }
    LaunchedEffect(Unit) {
        FocusSession.recover(ctx)
        while (true) {
            run = try { FocusSession.state(ctx) } catch (e: Throwable) { JSONObject().put("on", false) }
            kotlinx.coroutines.delay(500)
        }
    }
    if (run.optBoolean("on", false)) {
        BackHandler(onBack = onBack)
        FocusRunningScreen(
            cfg = cfg,
            run = run,
            onBack = onBack,
            onRefresh = { run = FocusSession.state(ctx) }
        )
    } else {
        FocusSheet(
            cfg = cfg,
            onCfg = { key, value ->
                FocusSession.put(ctx, key, value)
                cfg = FocusSession.cfg(ctx)
            },
            onStart = {
                val err = FocusSession.start(ctx)
                if (err != null) toast(ctx, err.take(160)) else run = FocusSession.state(ctx)
            },
            onClose = onBack,
            onPage = onPage
        )
    }
}

@Composable
private fun FocusRunningScreen(
    cfg: JSONObject,
    run: JSONObject,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val done = run.optBoolean("done", false)
    val paused = run.optBoolean("paused", false)
    val strict = run.optBoolean("strict", false)
    val progress = run.optDouble("progress", 0.0).toFloat().coerceIn(0f, 1f)
    val left = run.optLong("left_ms", 0L)
    val ring = 260.dp
    Box(
        Modifier.fillMaxSize().background(c.base).statusBarsPadding().navigationBarsPadding().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            BasicText(
                run.optString("label", if (done) "Session complete" else "Focus"),
                style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, textAlign = TextAlign.Center)
            )
            Box(Modifier.size(ring), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 14.dp.toPx()
                    drawCircle(c.bar, radius = (size.minDimension - stroke) / 2f, style = Stroke(stroke))
                    if (progress > 0.001f) {
                        drawArc(
                            color = c.orange,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(stroke, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    BasicText(
                        if (done) "Done" else focusTime(left),
                        style = LvType.strong.copy(fontSize = 44.sp, fontWeight = FontWeight.SemiBold, color = c.ink, textAlign = TextAlign.Center)
                    )
                    if (paused) BasicText("Paused", style = LvType.small.copy(fontSize = 13.sp, color = c.grey))
                }
            }
            BasicText(
                run.optString("next"),
                style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, textAlign = TextAlign.Center)
            )
            val note = run.optString("note")
            if (note.isNotBlank()) {
                BasicText(note, style = LvType.label.copy(fontSize = 12.5.sp, color = c.ink, textAlign = TextAlign.Center))
            }
            if (done) {
                LvPill("Done", {
                    FocusSession.discard(ctx)
                    onBack()
                }, modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth())
            } else {
                Row(
                    Modifier.widthIn(max = 340.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!strict) {
                        FocusAction(if (paused) "Resume" else "Pause", Modifier.weight(1f)) {
                            if (paused) FocusSession.resume(ctx) else FocusSession.pause(ctx)
                            onRefresh()
                        }
                    }
                    if (run.optString("mode") == "sw" && run.optString("phase") == "f") {
                        FocusAction("Take break", Modifier.weight(1f), secondary = true) {
                            FocusSession.takeBreak(ctx)
                            onRefresh()
                        }
                    }
                    FocusAction(if (strict) "End with quiz" else "End", Modifier.weight(1f), secondary = true) {
                        if (strict) toast(ctx, "Strict mode is on. Finish the timer to end this session.")
                        else {
                            FocusSession.end(ctx)
                            onBack()
                        }
                    }
                }
                if (strict) {
                    BasicText(
                        "Strict mode is on. You can end early only by passing a quiz: 20 questions, 15 right.",
                        style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, textAlign = TextAlign.Center)
                    )
                }
                LvPill("Emergency call", {
                    try {
                        ctx.startActivity(
                            Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    } catch (e: Exception) { toast(ctx, "The dialer is not available") }
                }, modifier = Modifier.widthIn(max = 340.dp).fillMaxWidth(), secondary = true)
                if (!strict) {
                    BasicText(
                        "Opening a study app, taking a break or ending early starts a 20 second wait. It stops you doing it on an impulse.",
                        style = LvType.small.copy(fontSize = 12.sp, color = c.grey, textAlign = TextAlign.Center)
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusAction(text: String, modifier: Modifier = Modifier, secondary: Boolean = false, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier.height(56.dp).clip(shape)
            .background(if (secondary) c.chip else c.pill, shape)
            .border(1.dp, if (secondary) c.line else Color.Transparent, shape)
            .lvClick(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text,
            style = LvType.label.copy(fontSize = 15.sp, color = if (secondary) c.ink else c.pillText),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FocusSheet(
    cfg: JSONObject,
    onCfg: (String, Any) -> Unit,
    onStart: () -> Unit,
    onClose: () -> Unit,
    onPage: (String) -> Unit
) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var pane by remember { mutableStateOf("main") }
    var picker by remember { mutableStateOf<FocusPick?>(null) }
    var sched by remember {
        mutableStateOf(
            FocusSched.get(ctx).let {
                if (it.has("time")) it
                else JSONObject().put("on", false).put("time", "18:00").put("days", JSONArray()).put("mins", 60)
            }
        )
    }
    val sheet = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    // The page behind keeps its own colours: a light blur (LvBlurWhile, same as Ask) plus a soft dark tint, never a flat grey.
    LvBlurWhile(true)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enter by animateFloatAsState(if (shown) 1f else 0f, tween(260), label = "fsEnter")   // html @keyframes fsu: up from 60px + fade
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0x47000000))) {
        Box(Modifier.matchParentSize().lvClick(onClick = onClose))
        Column(
            Modifier.align(Alignment.BottomCenter)
                .graphicsLayer { translationY = (1f - enter) * 60.dp.toPx(); alpha = enter }
                .widthIn(max = 460.dp)
                .fillMaxWidth()
                .heightIn(max = maxHeight * 0.92f)
                .shadow(30.dp, sheet, ambientColor = Color(0x40000000), spotColor = Color(0x40000000))
                .clip(sheet)
                .background(c.base)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 16.dp)
        ) {
            Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 14.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.width(38.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c.soft.copy(alpha = 0.5f)))
            }

            when (pane) {
                "ultra" -> {
                    FocusTitle("Ultra Focus Settings")
                    FocusRows {
                        FocusToggle("Strict mode", "You cannot quit till timer ends", "lock", cfg.optBoolean("strict")) {
                            if (cfg.optString("mode") == "stopwatch" && !cfg.optBoolean("strict")) {
                                toast(ctx, "Strict mode is not available for stopwatch")
                            } else onCfg("strict", !cfg.optBoolean("strict"))
                        }
                        FocusToggle("YouTube Study Mode", "Closes Shorts and Reels and checks each video against your goal. To open YouTube while you focus, turn on Study mode and choose it there.", "play", cfg.optBoolean("yt"), tag = "Students’ favorite feature") {
                            onCfg("yt", !cfg.optBoolean("yt"))
                        }
                        FocusToggle("Only my YouTube channels", "Videos from channels that are not on your list are closed. Search stays open. An empty list means this rule does nothing.", "play", cfg.optBoolean("ytlist")) {
                            onCfg("ytlist", !cfg.optBoolean("ytlist"))
                        }
                        FocusRow("Study channels", StudyAllow.channels(ctx).length().let { if (it > 0) "$it chosen" else "None" }, onClick = {
                            toast(ctx, "Study channel lists are kept by the phone")
                        })
                        FocusToggle("Only my websites", "Browsers open only the websites on your list. An empty list means this rule does nothing.", "lock", cfg.optBoolean("weblist")) {
                            onCfg("weblist", !cfg.optBoolean("weblist"))
                        }
                        FocusRow("Study websites", StudyAllow.sites(ctx).length().let { if (it > 0) "$it chosen" else "None" }, onClick = {
                            toast(ctx, "Study website lists are kept by the phone")
                        })
                        FocusRow("App time limits", AppLimits.summary(ctx).size.let { if (it > 0) "$it apps" else "None" }, onClick = {
                            toast(ctx, "Open Extra features to see app time limits")
                        })
                        FocusRow("Blocked YouTube channels", StudyAllow.blockedChannels(ctx).length().let { if (it > 0) "$it chosen" else "None" }, onClick = {
                            toast(ctx, "Blocked channel lists are kept by the phone")
                        })
                        FocusToggle("Close feeds", "Shorts, Reels, Explore, the Facebook video feed and Snapchat Spotlight stay closed. TikTok, X and Reddit stay closed, and these sites are closed in browsers too", "set", cfg.optBoolean("social")) {
                            onCfg("social", !cfg.optBoolean("social"))
                        }
                        FocusToggle("Close when unsure", "If AI or the internet cannot check a video, it is closed instead of played", "spark", cfg.optBoolean("fc", true)) {
                            onCfg("fc", !cfg.optBoolean("fc", true))
                        }
                        FocusToggle("YouTube Home closed", "The YouTube Home feed is covered. Search and the bottom tabs stay open, so you can search for what you study.", "play", cfg.optBoolean("yhome")) {
                            onCfg("yhome", !cfg.optBoolean("yhome"))
                        }
                        FocusToggle("Block split screen and popups", "Two apps on screen, floating windows and picture-in-picture are closed.", "set", cfg.optBoolean("multi")) {
                            onCfg("multi", !cfg.optBoolean("multi"))
                        }
                        FocusToggle("Block adult websites", "Adult sites are closed in your browser.", "lock", cfg.optBoolean("adult")) {
                            onCfg("adult", !cfg.optBoolean("adult"))
                        }
                        FocusToggle("Focus sound", "Soft brown noise plays while you focus. It pauses in breaks.", "bell", cfg.optBoolean("noise")) {
                            onCfg("noise", !cfg.optBoolean("noise"))
                        }
                        FocusToggle("Block Notifications", "Silence notifications from apps", "bell", cfg.optBoolean("notif")) {
                            onCfg("notif", !cfg.optBoolean("notif"))
                        }
                        FocusToggle("Block home screen", "Home button brings you back to focus", "home", cfg.optBoolean("home")) {
                            onCfg("home", !cfg.optBoolean("home"))
                        }
                        FocusToggle("Block Quick Settings", "Pull-down panel stays shut", "set", cfg.optBoolean("qs")) {
                            onCfg("qs", !cfg.optBoolean("qs"))
                        }
                        FocusToggle("Keep screen on", "Screen stays awake while you focus", "spark", cfg.optBoolean("awake", true)) {
                            onCfg("awake", !cfg.optBoolean("awake", true))
                        }
                        FocusToggle("Vibrate at the end", "Buzz when a session or break ends", "bell", cfg.optBoolean("vib", true)) {
                            onCfg("vib", !cfg.optBoolean("vib", true))
                        }
                    }
                    LvPill("Start Focus Now", onStart, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
                }

                "break" -> {
                    FocusTitle("Break")
                    val sw = cfg.optString("mode") == "stopwatch"
                    val n = if (sw) cfg.optInt("sbk", 1) else cfg.optInt("brk", 1)
                    val maxN = if (sw) 12 else minOf(12, maxOf(0, cfg.optInt("focus", 25) / 5 - 1))
                    FocusRows {
                        FocusRow("No. of breaks", "", trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                FocusStep("−") {
                                    val key = if (sw) "sbk" else "brk"
                                    onCfg(key, (n - 1).coerceAtLeast(0))
                                }
                                BasicText("$n", Modifier.width(24.dp), style = LvType.label.copy(fontSize = 15.sp, color = c.ink, textAlign = TextAlign.Center))
                                FocusStep("+") {
                                    val key = if (sw) "sbk" else "brk"
                                    onCfg(key, (n + 1).coerceAtMost(maxN))
                                }
                            }
                        })
                        FocusRow("Break duration", "${cfg.optInt("bd", 5)} mins", onClick = {
                            picker = FocusPick("Set break duration (1-20 minutes).", (1..20).map { it to "$it mins" }, cfg.optInt("bd", 5)) {
                                onCfg("bd", it)
                            }
                        })
                    }
                    LvPill("Done", { pane = "main" }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
                }

                "schedule" -> {
                    FocusTitle("Daily focus schedule")
                    FocusRows {
                        FocusToggle("Start focus by itself", "The phone starts a session at this time, even when the app is closed", null, sched.optBoolean("on")) {
                            sched = JSONObject(sched.toString()).put("on", !sched.optBoolean("on"))
                        }
                        FocusRow("Start time", sched.optString("time", "18:00"), onClick = {
                            val cur = sched.optString("time", "18:00").split(":")
                            val mins = (cur.getOrNull(0)?.toIntOrNull() ?: 18) * 60 + (cur.getOrNull(1)?.toIntOrNull() ?: 0)
                            picker = FocusPick("Set start time", (0 until 48).map {
                                val h = it / 2
                                val m = if (it % 2 == 0) 0 else 30
                                (h * 60 + m) to String.format(Locale.US, "%02d:%02d", h, m)
                            }, mins) { v ->
                                sched = JSONObject(sched.toString()).put("time", String.format(Locale.US, "%02d:%02d", v / 60, v % 60))
                            }
                        })
                        FocusRow("Length", focusFm(sched.optInt("mins", 60)), onClick = {
                            picker = FocusPick("How long should it run?", listOf(5, 10, 15, 30, 45, 60, 90, 120, 180, 240, 360, 480, 600, 720).map { it to focusFm(it) }, sched.optInt("mins", 60)) {
                                sched = JSONObject(sched.toString()).put("mins", it)
                            }
                        })
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                        val days = sched.optJSONArray("days") ?: JSONArray()
                        names.forEachIndexed { i, label ->
                            val on = (0 until days.length()).any { days.optInt(it) == i + 1 }
                            LvChip(label, on = on, onClick = {
                                val a = JSONArray()
                                (1..7).filter { d ->
                                    val has = (0 until days.length()).any { days.optInt(it) == d }
                                    if (d == i + 1) !has else has
                                }.forEach { a.put(it) }
                                sched = JSONObject(sched.toString()).put("days", a)
                            })
                        }
                    }
                    BasicText(
                        "No day chosen means every day. It uses the rules you set in Ultra Focus Settings.",
                        style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    LvPill("Save schedule", {
                        val out = JSONObject(cfg.toString())
                            .put("on", sched.optBoolean("on"))
                            .put("time", sched.optString("time", "18:00"))
                            .put("days", sched.optJSONArray("days") ?: JSONArray())
                            .put("mins", sched.optInt("mins", 60))
                        val err = try { FocusSched.set(ctx, out.toString()) } catch (e: Throwable) { "Schedules work in the Android app" }
                        if (err != null) toast(ctx, err) else {
                            toast(ctx, if (sched.optBoolean("on")) "Focus schedule saved" else "Schedule is off")
                            pane = "main"
                        }
                    }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
                    LvPill("Back", { pane = "main" }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
                }

                "study" -> {
                    FocusTitle("Study apps")
                    BasicText(
                        "Pick the apps you use for study, for example YouTube for lectures. While Study mode runs, only these open. In YouTube, Shorts are closed, and in other video apps Reels are closed. Phone, clock and Settings always work.",
                        style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 18.sp),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    val chosen = cfg.optJSONArray("allow") ?: JSONArray()
                    val chosenSet = (0 until chosen.length()).map { chosen.optString(it) }.toSet()
                    BasicText(
                        if (chosen.length() > 0) "${chosen.length()} chosen" else "None chosen yet",
                        style = LvType.label.copy(fontSize = 12.5.sp, color = c.ink),
                        modifier = Modifier.padding(top = 12.dp, bottom = 6.dp)
                    )
                    val apps = remember { AppLock.installed(ctx) }
                    FocusRows {
                        for (i in 0 until apps.length()) {
                            val a = apps.optJSONObject(i) ?: continue
                            val pkg = a.optString("p")
                            val name = a.optString("n", pkg)
                            val selected = pkg in chosenSet
                            FocusRow(name, if (selected) "✓" else "", onClick = {
                                if (!selected && chosenSet.size >= 40) {
                                    toast(ctx, "You can choose up to 40 study apps")
                                } else {
                                    val a2 = JSONArray()
                                    if (selected) chosenSet.filter { it != pkg }.forEach { a2.put(it) }
                                    else chosenSet.plus(pkg).forEach { a2.put(it) }
                                    onCfg("allow", a2)
                                }
                            })
                        }
                    }
                    LvPill("Done", {
                        val a = cfg.optJSONArray("allow") ?: JSONArray()
                        if (a.length() == 0) {
                            onCfg("study", false)
                            onCfg("allow", JSONArray())
                            toast(ctx, "No study apps chosen, so Study mode is off")
                        }
                        pane = "main"
                    }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
                }

                else -> {
                    val mode = cfg.optString("mode", "timer")
                    BasicText(
                        FocusStore.line(ctx),
                        style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    )
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.bar).padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("timer", "stopwatch", "pomodoro").forEach { m ->
                            Box(
                                Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(10.dp))
                                    .background(if (mode == m) c.orange else Color.Transparent)
                                    .lvClick {
                                        onCfg("mode", m)
                                        if (m == "stopwatch" && cfg.optBoolean("strict")) onCfg("strict", false)
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                BasicText(
                                    m.replaceFirstChar { it.uppercase() },
                                    style = LvType.label.copy(fontSize = 14.sp, color = if (mode == m) Color.White else c.ink)
                                )
                            }
                        }
                    }
                    val focus = cfg.optInt("focus", 25)
                    val brk = cfg.optInt("brk", 1)
                    FocusRows {
                        if (mode == "timer") {
                            FocusRow("Focus time", focusFm(focus), onClick = {
                                picker = FocusPick("Set duration for your focus session.", (5..180 step 5).map { it to focusFm(it) }, focus) { onCfg("focus", it) }
                            })
                            FocusRow("Break", focusBreaks(brk), onClick = { pane = "break" })
                        } else if (mode == "stopwatch") {
                            FocusRow("Total duration", "0 → ∞", onClick = { toast(ctx, "Stopwatch has no end. It counts up until you stop.") })
                            FocusRow("Break", focusBreaks(cfg.optInt("sbk", 1)), onClick = { pane = "break" })
                            val ms = cfg.optInt("ms", 25)
                            FocusRow("Rest suggestion", if (ms > 0) "Every $ms min" else "Off", onClick = {
                                val next = when (ms) { 25 -> 50; 50 -> 90; 90 -> 0; else -> 25 }
                                onCfg("ms", next)
                            })
                        } else {
                            FocusRow("Focus session", "${cfg.optInt("pf", 25)} mins", onClick = {
                                picker = FocusPick("Set your focus session (5-60 minutes).", (5..60 step 5).map { it to "$it mins" }, cfg.optInt("pf", 25)) { onCfg("pf", it) }
                            })
                            FocusRow("Break", "${cfg.optInt("pb", 5)} mins", onClick = {
                                picker = FocusPick("Set your break (1-20 minutes).", (1..20).map { it to "$it mins" }, cfg.optInt("pb", 5)) { onCfg("pb", it) }
                            })
                            FocusRow("Rounds", "${cfg.optInt("pr", 4)}", onClick = {
                                picker = FocusPick("How many rounds? (1-12)", (1..12).map { it to "$it rounds" }, cfg.optInt("pr", 4)) { onCfg("pr", it) }
                            })
                        }
                    }
                    BasicText(
                        buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = c.ink)) { append(when (mode) { "timer" -> "Timer"; "stopwatch" -> "Stopwatch"; else -> "Pomodoro" }) }
                            append(
                                when (mode) {
                                    "timer" -> ": you choose how long to focus. Short breaks come by themselves."
                                    "stopwatch" -> ": no end time. It counts up until you stop. Good when you do not know how long you will study. Paused and break time are not counted. A small suggestion to rest comes every 25, 50 or 90 minutes."
                                    else -> ": rounds of focus, then a short break. For example 25 minutes + 5 minutes, four times."
                                }
                            )
                        },
                        style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 18.75.sp),
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 10.dp)
                    )
                    FocusLabelInput(cfg.optString("label"), { onCfg("label", it.take(60)) })
                    FocusRows {
                        FocusRow("Daily schedule", focusSchedText(sched), onClick = { pane = "schedule" })
                    }
                    BasicText(
                        "WHILE YOU FOCUS",
                        style = LvType.label.copy(fontSize = 12.sp, color = c.grey, letterSpacing = 0.6.sp, fontWeight = FontWeight.SemiBold),
                        modifier = Modifier.padding(start = 2.dp, top = 16.dp, bottom = 6.dp)
                    )
                    val allow = cfg.optJSONArray("allow") ?: JSONArray()
                    val studyOn = cfg.optBoolean("study") && allow.length() > 0
                    FocusRows {
                        FocusToggle(
                            "Study mode",
                            if (studyOn) "Only your ${allow.length()} study app${if (allow.length() == 1) "" else "s"} open. Everything else is closed. Shorts and Reels are closed too."
                            else "Use YouTube, Instagram or any app only for study. Everything else is closed.",
                            "play", cfg.optBoolean("study")
                        ) {
                            onCfg("study", !cfg.optBoolean("study"))
                            if (!cfg.optBoolean("study") && allow.length() == 0) pane = "study"
                        }
                        if (cfg.optBoolean("study")) {
                            FocusRow("Study apps", if (allow.length() > 0) "${allow.length()} chosen" else "Choose", onClick = { pane = "study" })
                        }
                        FocusRow("Blocked apps", "Apps kept closed", onClick = { onPage("applock") })
                        FocusRow("Ultra focus", "Strict and more", onClick = { pane = "ultra" })
                    }
                    BasicText(
                        if (studyOn) "Study mode is on, so only the study apps open. Blocked apps are used when Study mode is off."
                        else "Tip: want to watch lectures on YouTube? Turn on Study mode and pick YouTube.",
                        style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 18.75.sp),
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 10.dp)
                    )
                    LvPill("Start focus", onStart, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        picker?.let { p ->
            FocusPicker(p) { picker = null }
        }
    }
    }
}

@Composable
private fun FocusTitle(text: String) {
    val c = LvTheme.colors
    BasicText(
        text,
        style = LvType.strong.copy(fontSize = 17.sp, color = c.ink, fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 6.dp)
    )
}

@Composable
private fun FocusRows(content: @Composable () -> Unit) {
    val c = LvTheme.colors
    val dividers = remember { mutableListOf<Float>() }
    Layout(
        content = content,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.card)
            .border(1.dp, c.line, RoundedCornerShape(16.dp))
            .drawBehind {
                dividers.forEach { y -> drawLine(c.line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx()) }
            }
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)) }
        dividers.clear()
        var y = 0
        placeables.forEachIndexed { i, p ->
            if (i > 0) dividers.add(y.toFloat())
            y += p.height
        }
        layout(constraints.maxWidth, y) {
            y = 0
            placeables.forEach { p -> p.placeRelative(0, y); y += p.height }
        }
    }
}

@Composable
private fun FocusRow(
    title: String,
    value: String = "",
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val c = LvTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.lvClick(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BasicText(title, Modifier.weight(1f), style = LvType.label.copy(fontSize = 14.5.sp, color = c.ink), maxLines = 2)
        if (value.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            BasicText(value, style = LvType.body.copy(fontSize = 13.5.sp, color = c.grey), maxLines = 1)
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            LvIcon("chev", size = 18.dp, tint = c.grey)
        }
    }
}

@Composable
private fun FocusToggle(
    title: String,
    sub: String,
    icon: String?,
    on: Boolean,
    tag: String? = null,
    onChange: () -> Unit
) {
    val c = LvTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().lvClick(onClick = onChange).padding(horizontal = 14.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.bar),
                contentAlignment = Alignment.Center
            ) { LvIcon(icon, size = 17.dp, tint = c.ink) }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            BasicText(title, style = LvType.label.copy(fontSize = 14.5.sp, color = c.ink))
            BasicText(sub, style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 17.5.sp), modifier = Modifier.padding(top = 2.dp))
            if (tag != null) {
                Box(
                    Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x24E5487A))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    BasicText(tag, style = LvType.label.copy(fontSize = 11.5.sp, color = Color(0xFFE5487A)))
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        LvSwitch(on = on, onChange = { onChange() })
    }
}

@Composable
private fun FocusStep(text: String, onClick: () -> Unit) {
    val c = LvTheme.colors
    Box(
        Modifier.size(32.dp).clip(RoundedCornerShape(999.dp)).background(c.bar).lvClick(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        BasicText(text, style = LvType.strong.copy(fontSize = 18.sp, color = c.ink, textAlign = TextAlign.Center))
    }
}

@Composable
private fun FocusLabelInput(value: String, onChange: (String) -> Unit) {
    val c = LvTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = LvType.body.copy(fontSize = 14.5.sp, color = c.ink),
        cursorBrush = SolidColor(c.orange),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().height(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.card)
                    .border(1.dp, c.line, RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (value.isEmpty()) {
                    BasicText("What will you focus on? (optional)", style = LvType.body.copy(fontSize = 14.5.sp, color = c.grey))
                }
                inner()
            }
        }
    )
}

@Composable
private fun FocusPicker(pick: FocusPick, onDismiss: () -> Unit) {
    val c = LvTheme.colors
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().background(Color(0x73000000)).lvClick(onClick = onDismiss))
        Column(
            Modifier.align(Alignment.Center).widthIn(max = 360.dp).fillMaxWidth().padding(24.dp)
                .clip(RoundedCornerShape(26.dp)).background(c.base).padding(16.dp)
        ) {
            BasicText(
                pick.title,
                style = LvType.strong.copy(fontSize = 18.sp, color = c.ink, fontWeight = FontWeight.SemiBold)
            )
            Column(Modifier.fillMaxWidth().heightIn(max = 360.dp).verticalScroll(rememberScrollState()).padding(top = 10.dp)) {
                pick.options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (value == pick.selected) c.bar else Color.Transparent)
                            .lvClick { pick.onPick(value); onDismiss() }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(label, Modifier.weight(1f), style = LvType.label.copy(fontSize = 15.sp, color = c.ink))
                        if (value == pick.selected) BasicText("✓", style = LvType.label.copy(fontSize = 15.sp, color = c.orange))
                    }
                }
            }
            LvPill("Cancel", onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }
}

@Composable
fun AlarmsScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(Alarms.describe(ctx)) }
    var time by remember { mutableStateOf("06:00") }
    var label by remember { mutableStateOf("Wake up") }
    var adding by remember { mutableStateOf(false) }

    LvScreen {
        LvTopBar(title = "Alarms", onBack = onBack,
            actions = { LvCircleButton("plus", { adding = !adding }, description = "Add alarm") })
        BasicText("A ringing alarm can ask revision questions before it stops. Set that in Revision.",
            style = LvType.body.copy(color = c.grey))
        if (adding) {
            LvSectionTitle("New alarm")
            LvInput(time, { time = it }, placeholder = "06:00")
            Spacer(Modifier.height(8.dp))
            LvInput(label, { label = it }, placeholder = "Label")
            Spacer(Modifier.height(10.dp))
            LvPill("Save alarm", {
                val r = Alarms.set(ctx, JSONObject().put("time", time.trim()).put("label", label.trim()))
                if (r.optBoolean("ok")) { adding = false; list = Alarms.describe(ctx); toast(ctx, "Alarm saved") }
                else toast(ctx, r.optString("error", "Could not save"))
            }, modifier = Modifier.fillMaxWidth())
        }
        LvSectionTitle("Your alarms")
        if (list.length() == 0) BasicText("No alarms yet.", style = LvType.small.copy(color = c.grey))
        for (i in 0 until list.length()) {
            val a = list.optJSONObject(i) ?: continue
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(a.optString("time", "--:--"), style = LvType.title.copy(fontSize = 30.sp, color = c.ink))
                        BasicText(
                            a.optString("label").ifBlank { if (a.optString("kind") == "repeating") "Repeating" else "One time" } +
                                " · next " + a.optString("next"),
                            style = LvType.small.copy(color = c.grey)
                        )
                    }
                    LvCircleButton("trash", {
                        Alarms.cancel(ctx, a.optString("id")); list = Alarms.describe(ctx)
                    }, size = 38.dp, description = "Delete")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LvCard(onClick = { onPage("alarmperm") }, padding = 14.dp) {
            BasicText("Alarm permissions", style = LvType.label.copy(color = c.ink))
            BasicText(if (Alarms.canExact(ctx)) "Exact alarms are allowed" else "Allow exact alarms so they ring on time",
                style = LvType.small.copy(color = c.grey))
        }
    }
}

@Composable
fun AlarmPermScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    LvScreen {
        LvTopBar(title = "Alarm permissions", onBack = onBack)
        BasicText("Android may delay alarms to save battery. These two switches keep LearnVault alarms on time.",
            style = LvType.body.copy(color = c.grey))
        LvSectionTitle("Exact alarms")
        BasicText(if (Alarms.canExact(ctx)) "Allowed on this phone." else "Not allowed yet.",
            style = LvType.body.copy(color = c.ink))
        Spacer(Modifier.height(10.dp))
        LvPill("Open alarm settings", {
            try {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { toast(ctx, "Open Settings > Apps > LearnVault > Alarms") }
        }, modifier = Modifier.fillMaxWidth())
        LvSectionTitle("Notifications")
        BasicText("Allow LearnVault notifications so reminders can appear.", style = LvType.body.copy(color = c.ink))
        Spacer(Modifier.height(10.dp))
        LvPill("Open notification settings", {
            try {
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { toast(ctx, "Open Settings > Apps > LearnVault > Notifications") }
        }, secondary = true, modifier = Modifier.fillMaxWidth())
    }
}

private fun pickTime(ctx: android.content.Context, cur: String, set: (String) -> Unit) {
    val hh = cur.substringBefore(":").toIntOrNull() ?: 0; val mm = cur.substringAfter(":", "0").toIntOrNull() ?: 0
    android.app.TimePickerDialog(ctx, { _, h, m -> set(String.format(Locale.US, "%02d:%02d", h, m)) }, hh, mm, false).show()
}

/** Bedtime page, copy of the HTML PGS.bedtime (index.html 3715). */
@Composable
fun BedtimeScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var status by remember { mutableStateOf(Bedtime.status(ctx)) }
    var on by remember { mutableStateOf(status.optBoolean("on")) }
    var bed by remember { mutableStateOf(status.optString("bed", "23:00")) }
    var wake by remember { mutableStateOf(status.optString("wake", "06:30")) }
    var lock by remember { mutableStateOf(status.optBoolean("lock", true)) }
    var alarm by remember { mutableStateOf(status.optBoolean("alarm", false)) }
    var remind by remember { mutableStateOf(status.optInt("remind", 30)) }
    var days by remember {
        mutableStateOf(run {
            val a = status.optJSONArray("days"); val l = (0 until (a?.length() ?: 0)).map { a!!.optInt(it) }.filter { it in 1..7 }
            if (l.isEmpty()) (1..7).toSet() else l.toSet()
        })
    }
    val hint = LvType.small.copy(fontSize = 12.5.sp, lineHeight = 18.sp, color = c.grey)
    fun clock(ms: Long): String = java.text.SimpleDateFormat("h:mm a", Locale.ENGLISH).format(java.util.Date(ms))
    fun dayName(ms: Long): String = java.text.SimpleDateFormat("EEE", Locale.ENGLISH).format(java.util.Date(ms))
    val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    LvScreen {
        LvTopBar(title = "Bedtime", onBack = onBack, serif = true)
        LvCard(modifier = Modifier.padding(bottom = 16.dp), padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Bedtime", style = androidx.compose.ui.text.TextStyle(fontFamily = LvFonts.serif, fontSize = 19.sp, color = c.ink))
                LvChip(if (on) "On" else "Off", onClick = { on = !on }, on = on)
            }
            BasicText("Set your sleep time and wake time. Everything stays on this phone.", modifier = Modifier.padding(top = 6.dp), style = hint)
        }
        if (status.optBoolean("running")) {
            Box(Modifier.padding(bottom = 12.dp).fillMaxWidth().background(Color(0x2EE5484D), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                BasicText("Bedtime is running now" + (if (status.optLong("wake_at") > 0L) " until " + clock(status.optLong("wake_at")) else "") + ".",
                    style = LvType.strong.copy(fontSize = 13.sp, lineHeight = 19.sp, color = c.ink))
            }
            LvChip("Skip tonight", onClick = {
                val err = Bedtime.skipTonight(ctx)
                if (err != null) toast(ctx, err.take(160)) else { status = Bedtime.status(ctx); toast(ctx, "Tonight is skipped") }
            }, on = true, modifier = Modifier.padding(bottom = 12.dp))
        } else if (status.optBoolean("skipped")) {
            BasicText("Tonight is skipped. Tomorrow night runs as usual.", modifier = Modifier.padding(bottom = 8.dp), style = LvType.small.copy(fontSize = 13.sp, color = c.grey))
            LvChip("Undo skip", onClick = {
                val err = Bedtime.unskip(ctx)
                if (err != null) toast(ctx, err.take(160)) else { status = Bedtime.status(ctx); toast(ctx, "Skip is undone") }
            }, modifier = Modifier.padding(bottom = 12.dp))
        } else if (status.optBoolean("on") && status.optLong("next_bed") > 0L) {
            val nb = status.optLong("next_bed")
            BasicText("Next bedtime: " + dayName(nb) + " " + clock(nb), modifier = Modifier.padding(bottom = 8.dp), style = LvType.small.copy(fontSize = 13.sp, color = c.grey))
            LvChip("Skip tonight", onClick = {
                val err = Bedtime.skipTonight(ctx)
                if (err != null) toast(ctx, err.take(160)) else { status = Bedtime.status(ctx); toast(ctx, "Tonight is skipped") }
            }, modifier = Modifier.padding(bottom = 12.dp))
        }
        LvLabel("Bed time and wake time", top = 4.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText("Bed time", style = LvType.small.copy(color = c.grey))
            LvChip(bed, onClick = { pickTime(ctx, bed) { bed = it } })
            BasicText("Wake time", style = LvType.small.copy(color = c.grey))
            LvChip(wake, onClick = { pickTime(ctx, wake) { wake = it } })
        }
        LvLabel("Nights")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..4).forEach { d -> LvChip(names[d - 1], onClick = { days = if (d in days) days - d else days + d }, on = d in days) }
        }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (5..7).forEach { d -> LvChip(names[d - 1], onClick = { days = if (d in days) days - d else days + d }, on = d in days) }
        }
        BasicText("The day you go to bed.", modifier = Modifier.padding(top = 6.dp), style = hint)
        LvLabel("Remind me before bed")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to "None", 15 to "15 min", 30 to "30 min", 60 to "60 min").forEach { (m, t) -> LvChip(t, onClick = { remind = m }, on = remind == m) }
        }
        BasicText("The reminder also says how many quiz questions are ready to revise.", modifier = Modifier.padding(top = 6.dp), style = hint)
        LvLabel("Close my apps at night")
        LvChip(if (lock) "On" else "Off", onClick = { lock = !lock }, on = lock)
        BasicText("The same apps as \"Lock these apps\". They stay closed from bed time to wake time and open again by themselves in the morning.", modifier = Modifier.padding(top = 6.dp), style = hint)
        if (lock && status.optInt("apps") == 0) {
            BasicText("No apps chosen yet.", modifier = Modifier.padding(top = 6.dp), style = hint)
            LvChip("Choose apps", onClick = { onPage("applock") }, modifier = Modifier.padding(top = 6.dp))
        }
        if (lock && !status.optBoolean("accessibility")) {
            BasicText("Accessibility is off, so apps cannot be closed yet. Turn it on in Android Settings.", modifier = Modifier.padding(top = 6.dp), style = hint)
        }
        LvLabel("Wake-up alarm")
        LvChip(if (alarm) "On" else "Off", onClick = { alarm = !alarm }, on = alarm)
        BasicText("Adds one alarm at your wake time on the same days. Saving again replaces it, it is never added twice.", modifier = Modifier.padding(top = 6.dp), style = hint)
        if (alarm && !status.optBoolean("exact", true)) LvChip("Allow exact alarms", onClick = { onPage("alarmperm") }, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(16.dp))
        LvPill("Save Bedtime", {
            if (bed == wake) toast(ctx, "Bed time and wake time cannot be the same")
            else if (days.isEmpty()) toast(ctx, "Choose at least one night")
            else {
                val da = JSONArray(); days.sorted().forEach { da.put(it) }
                val err = Bedtime.save(ctx, JSONObject().put("on", on).put("bed", bed).put("wake", wake).put("days", da)
                    .put("remind", remind).put("lock", lock).put("alarm", alarm).toString())
                if (err != null) toast(ctx, err.take(160))
                else { toast(ctx, if (on) "Bedtime is on" else "Bedtime is off"); onBack() }
            }
        }, modifier = Modifier.fillMaxWidth())
    }
}

/** App lock page, copy of the HTML PGS.applock (index.html 3682): Mindful Launch card, rule text, how long, app grid with icons, Save. */
@Composable
fun AppLockScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var st by remember { mutableStateOf(AppLock.status(ctx)) }
    var mf by remember { mutableStateOf(try { Mindful.status(ctx) } catch (e: Throwable) { JSONObject() }) }
    val apps = remember { AppLock.installed(ctx) }
    var sel by remember { mutableStateOf((0 until (st.optJSONArray("pkgs")?.length() ?: 0)).map { st.optJSONArray("pkgs")!!.optString(it) }.toSet()) }
    var mode by remember { mutableStateOf(60) }          // minutes, -1 = daily time, 0 = until I stop it
    var from by remember { mutableStateOf("") }
    var to by remember { mutableStateOf("") }
    val icons = androidx.compose.runtime.produceState<Map<String, androidx.compose.ui.graphics.ImageBitmap>>(emptyMap()) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val out = HashMap<String, androidx.compose.ui.graphics.ImageBitmap>()
            try {
                val o = AppLock.icons(ctx)
                val it = o.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    try {
                        val raw = android.util.Base64.decode(o.optString(k).substringAfter("base64,"), android.util.Base64.DEFAULT)
                        val bmp = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.size)
                        if (bmp != null) out[k] = bmp.asImageBitmap()
                    } catch (e: Throwable) { }
                }
            } catch (e: Throwable) { }
            out
        }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) { kotlinx.coroutines.delay(1000); st = AppLock.status(ctx) }
    }
    val active = st.optBoolean("active")
    val hint = LvType.small.copy(fontSize = 12.5.sp, lineHeight = 18.sp, color = c.grey)
    val names = HashMap<String, String>()
    for (i in 0 until apps.length()) { val a = apps.optJSONObject(i) ?: continue; names[a.optString("p")] = a.optString("n") }
    val mfApps = (0 until (st.optJSONArray("pkgs")?.length() ?: 0)).map { st.optJSONArray("pkgs")!!.optString(it) }

    fun left(u: Long): String { val m = Math.max(0L, Math.round((u - System.currentTimeMillis()) / 60000.0)); return if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min" }
    fun mfSave(on: Boolean, delay: Int, pass: Int) {
        val err = Mindful.save(ctx, JSONObject().put("on", on).put("delay", delay).put("pass", pass).toString())
        if (err == null) { mf = Mindful.status(ctx); toast(ctx, if (on) "Mindful Launch is on" else "Mindful Launch is off") } else toast(ctx, err.take(160))
    }
    fun save(off: Boolean) {
        val pk = if (off) emptySet() else sel
        var f = ""; var t = ""; var mins = 0
        if (!off) { if (mode == -1) { f = from; t = to; if (f.isEmpty() || t.isEmpty()) { toast(ctx, "Choose both times"); return } } else mins = mode }
        val a = JSONArray(); pk.sorted().forEach { a.put(it) }
        val err = AppLock.save(ctx, JSONObject().put("on", pk.isNotEmpty()).put("pkgs", a).put("from", f).put("to", t).put("mins", mins).toString())
        if (err != null) toast(ctx, err.take(160)) else { toast(ctx, if (pk.isNotEmpty()) "App lock is on" else "App lock is off"); onBack() }
    }

    LvScreen {
        LvTopBar(title = "App lock", onBack = onBack, serif = true)
        // Mindful Launch
        LvCard(modifier = Modifier.padding(bottom = 16.dp), padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                BasicText("Mindful Launch", style = androidx.compose.ui.text.TextStyle(fontFamily = LvFonts.serif, fontSize = 19.sp, color = c.ink))
                LvChip(if (mf.optBoolean("on")) "On" else "Off", onClick = { mfSave(!mf.optBoolean("on"), mf.optInt("delay", 10), mf.optInt("pass", 5)) }, on = mf.optBoolean("on"))
            }
            BasicText("A full-screen pause with a breathing circle, a countdown and your goal comes before a chosen app opens. It uses the same apps as \"Lock these apps\" below, so there is no second list.",
                modifier = Modifier.padding(top = 6.dp), style = hint)
            LvLabel("Wait before opening")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15).forEach { n -> LvChip("$n sec", onClick = { mfSave(mf.optBoolean("on"), n, mf.optInt("pass", 5)) }, on = mf.optInt("delay", 10) == n) }
            }
            LvLabel("Free pass after \"Open anyway\"")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 5, 10).forEach { n -> LvChip("$n min", onClick = { mfSave(mf.optBoolean("on"), mf.optInt("delay", 10), n) }, on = mf.optInt("pass", 5) == n) }
            }
            if (mfApps.isEmpty()) {
                BasicText("No apps chosen yet. Pick them below in \"Apps\".", modifier = Modifier.padding(top = 8.dp), style = hint)
            } else {
                BasicText("Apps: " + mfApps.joinToString(", ") { names[it] ?: it }, modifier = Modifier.padding(top = 8.dp), style = hint)
                val counts = mf.optJSONObject("counts") ?: JSONObject()
                BasicText("Today: " + mfApps.joinToString(" \u00B7 ") { (names[it] ?: it) + " " + counts.optInt(it, 0) + "\u00D7" },
                    modifier = Modifier.padding(top = 6.dp), style = hint.copy(fontSize = 12.sp))
            }
        }
        BasicText("Pick the apps you cannot resist. While the rule is on, opening one sends you straight back to the home screen. Phone, contacts, clock, Settings and LearnVault are never locked. LearnVault must be turned on in Accessibility.",
            modifier = Modifier.padding(bottom = 12.dp), style = LvType.body.copy(fontSize = 13.5.sp, lineHeight = 21.sp, color = c.grey))
        if (active) {
            val until = st.optLong("until")
            Box(Modifier.padding(bottom = 12.dp).fillMaxWidth().background(Color(0x2EE5484D), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                BasicText("App lock is running now" + (if (until > 0L) " and ends in " + left(until) + "." else if (st.optString("from").isNotEmpty()) " until " + st.optString("to") + "." else ". It stays on until you stop it.") + " It cannot be edited until it ends.",
                    style = LvType.strong.copy(fontSize = 13.sp, lineHeight = 19.sp, color = c.ink))
            }
            val wait = st.optLong("stop_wait", -1L)
            if (wait > 0L) {
                LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) {
                    BasicText("You asked to stop it", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                    BasicText((wait / 60).toString() + ":" + (wait % 60).toString().padStart(2, '0'), modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                        style = LvType.strong.copy(fontSize = 40.sp, color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                    BasicText("Wait for the counter to reach zero, then confirm. This short wait is on purpose: it is hard to quit on an impulse, and you are not stuck.",
                        modifier = Modifier.fillMaxWidth(), style = LvType.small.copy(fontSize = 13.sp, lineHeight = 19.sp, color = c.grey, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LvChip("Check again", onClick = { st = AppLock.status(ctx) }, on = true)
                        LvChip("Keep the lock on", onClick = { AppLock.cancelStop(ctx); st = AppLock.status(ctx); toast(ctx, "Lock stays on") })
                    }
                }
            } else if (wait == 0L) {
                LvCard(modifier = Modifier.padding(bottom = 12.dp), padding = 14.dp) {
                    BasicText("Still want to stop?", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink))
                    BasicText("The wait is over. If you stop now, the apps open again.", modifier = Modifier.padding(top = 6.dp), style = LvType.small.copy(fontSize = 13.sp, lineHeight = 19.sp, color = c.grey))
                    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LvChip("Yes, stop the lock", onClick = {
                            val err = AppLock.confirmStop(ctx)
                            if (err != null) toast(ctx, err.take(160)) else { toast(ctx, "App lock is off"); onBack() }
                        }, on = true)
                        LvChip("No, keep it on", onClick = { AppLock.cancelStop(ctx); st = AppLock.status(ctx); toast(ctx, "Lock stays on") })
                    }
                }
            } else {
                LvChip("I want to stop this lock", onClick = {
                    val err = AppLock.requestStop(ctx)
                    if (err != null) toast(ctx, err.take(160)) else { toast(ctx, "Wait 2 minutes, then confirm"); st = AppLock.status(ctx) }
                }, on = true, modifier = Modifier.padding(bottom = 12.dp))
            }
        } else {
            LvLabel("How long?", top = 4.dp)
            val du = listOf(30 to "30 min", 60 to "1 hour", 120 to "2 hours", 240 to "4 hours", -1 to "Daily time", 0 to "Until I stop it")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { du.take(4).forEach { (m, t) -> LvChip(t, onClick = { mode = m }, on = mode == m) } }
            Row(Modifier.padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { du.drop(4).forEach { (m, t) -> LvChip(t, onClick = { mode = m }, on = mode == m) } }
            if (mode == -1) {
                Row(Modifier.padding(top = 8.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("From", style = LvType.small.copy(color = c.grey))
                    LvChip(from.ifEmpty { "--:--" }, onClick = { pickTime(ctx, from.ifEmpty { "09:00" }) { from = it } })
                    BasicText("To", style = LvType.small.copy(color = c.grey))
                    LvChip(to.ifEmpty { "--:--" }, onClick = { pickTime(ctx, to.ifEmpty { "18:00" }) { to = it } })
                }
                BasicText("The lock runs every day in this time. You can stop it only after a short wait.", style = hint)
            } else {
                BasicText(if (mode == 0) "It stays on until you stop it. Stopping needs a short wait." else "It starts when you tap Save and ends by itself.", style = hint)
            }
        }
        LvLabel("Apps (" + apps.length() + ")")
        if (apps.length() == 0) {
            BasicText("No apps found.", style = LvType.small.copy(fontSize = 13.sp, color = c.grey))
        } else {
            LvCard(padding = 8.dp) {
                val list = (0 until apps.length()).mapNotNull { apps.optJSONObject(it) }
                list.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        row.forEach { a ->
                            val pkg = a.optString("p"); val nm = a.optString("n", pkg); val on = pkg in sel
                            Column(
                                Modifier.weight(1f).padding(horizontal = 2.dp).lvClick(enabled = !active) { sel = if (on) sel - pkg else sel + pkg },
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
                                    val shape14 = RoundedCornerShape(14.dp)
                                    val bm = icons.value[pkg]
                                    Box(
                                        Modifier.size(54.dp).clip(shape14).background(c.chip)
                                            .then(if (on) Modifier.border(3.dp, c.orange, shape14) else Modifier)
                                            .graphicsLayer { alpha = if (active) 0.55f else 1f },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (bm != null) androidx.compose.foundation.Image(bitmap = bm, contentDescription = null, modifier = Modifier.size(54.dp))
                                        else BasicText(nm.take(1).uppercase(), style = LvType.strong.copy(fontSize = 20.sp, color = c.ink))
                                    }
                                    if (on) Box(Modifier.align(Alignment.TopEnd).size(21.dp).background(c.orange, RoundedCornerShape(percent = 50)), contentAlignment = Alignment.Center) {
                                        BasicText("\u2713", style = LvType.strong.copy(fontSize = 13.sp, color = Color.White))
                                    }
                                }
                                BasicText(nm, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    style = LvType.small.copy(fontSize = 11.5.sp, lineHeight = 14.sp, color = c.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center))
                            }
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        LvPill("Save", { save(false) }, enabled = !active, modifier = Modifier.fillMaxWidth().padding(top = 16.dp))
        if (st.optBoolean("on") && !active) {
            LvChip("Turn app lock off", onClick = { save(true) }, on = true, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
fun ReelCounterScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var videos by remember { mutableStateOf(store.trkVideos) }
    var reels by remember { mutableStateOf(store.trkReels) }
    var limit by remember { mutableStateOf(store.reelLimit) }
    var lang by remember { mutableStateOf(store.speechLang) }

    LvScreen {
        LvTopBar(title = "Reel counter", onBack = onBack)
        BasicText("Counts what you watch so the day's number is honest. Nothing is recorded when this is off.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Count videos", style = LvType.label.copy(color = c.ink))
                    BasicText("YouTube and long videos", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = videos, onChange = { videos = it; store.trkVideos = it })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Count reels and shorts", style = LvType.label.copy(color = c.ink))
                    BasicText("The quick ones", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = reels, onChange = { reels = it; store.trkReels = it })
            }
        }
        LvSectionTitle("Daily nudge")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(20, 40, 60, 0).forEach { n ->
                LvChip(if (n == 0) "Off" else "$n reels", on = limit == n, onClick = { limit = n; store.reelLimit = n })
            }
        }
        LvSectionTitle("Speech language")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip("Hindi / Hinglish", on = lang == "hi", onClick = { lang = "hi"; store.speechLang = "hi" })
            LvChip("Indian English", on = lang == "en", onClick = { lang = "en"; store.speechLang = "en" })
        }
        Spacer(Modifier.height(16.dp))
        BasicText("The number appears on Home and in the daily summary.", style = LvType.small.copy(color = c.grey))
    }
}
