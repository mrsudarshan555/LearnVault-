package app.learnvault.ui.screens

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import app.learnvault.CaptureService
import app.learnvault.LvWidget
import app.learnvault.Models
import app.learnvault.Store
import app.learnvault.Tracker
import app.learnvault.DailySummary
import app.learnvault.data.DayStats
import app.learnvault.data.FocusStore
import app.learnvault.data.ItemsRepo
import app.learnvault.data.LinkFlow
import app.learnvault.data.NotesRepo
import app.learnvault.data.QuizRepo
import app.learnvault.data.Repo
import app.learnvault.ui.LvStrings
import app.learnvault.ui.Routes
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.cos
import kotlin.math.sin

private const val GCX = 180f
private const val GCY = 438f
private const val GR = 371f
private const val GA = 29f

@Composable
fun HomeScreen(onTab: (String) -> Unit, onPage: (String) -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val items by ItemsRepo.items.collectAsState()
    val state by Repo.state.collectAsState()
    val store = remember { Store(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    val now = System.currentTimeMillis()

    val stats = remember(items, now / 60000) {
        DayStats.compute(
            items.map {
                DayStats.Item(
                    it.optDouble("t", 0.0), it.optInt("cls", 1),
                    it.optInt("kind", 0), it.optString("topic").ifBlank { null },
                    it.optString("summary").isNotBlank()
                )
            },
            now.toDouble(), TimeZone.getDefault()
        )
    }
    val docs = remember(items, state.notes) { NotesRepo.docs(items, state.notes) }
    val noteCount = items.size + state.notes.length()
    val summ = items.count { it.optString("summary").isNotBlank() }
    val tags = remember(docs) { NotesRepo.tagCounts(docs).take(3) }
    val due = remember(state.q, items, state.notes) {
        val ids = HashSet<String>()
        items.forEach { ids.add(it.optString("id")) }
        for (i in 0 until state.notes.length()) state.notes.optJSONObject(i)?.let { ids.add(it.optString("id")) }
        QuizRepo.dueCount(state, ids, now.toDouble())
    }

    var trackOn by remember { mutableStateOf(Tracker.on) }
    var tmsg by remember { mutableStateOf(Tracker.msg) }
    LaunchedEffect(Unit) {
        while (true) {
            trackOn = Tracker.on
            tmsg = Tracker.msg
            delay(800)
        }
    }

    var showTrack by remember { mutableStateOf(false) }
    var showModel by remember { mutableStateOf(false) }
    var showOverlay by remember { mutableStateOf(false) }
    var modelBusy by remember { mutableStateOf(false) }
    var modelPct by remember { mutableIntStateOf(0) }
    var modelErr by remember { mutableStateOf("") }
    var trkV by remember { mutableStateOf(store.trkVideos) }
    var trkR by remember { mutableStateOf(store.trkReels) }
    var showWidgetHow by remember { mutableStateOf(false) }
    var widgetStep by remember { mutableIntStateOf(0) }
    var widgetHidden by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(app.learnvault.ui.ScreenState.launch) {
        if (app.learnvault.ui.ScreenState.launch == "link") { app.learnvault.ui.ScreenState.launch = ""; showAdd = true }
    }
    var peek by remember { mutableStateOf<LinkFlow.Peek?>(null) }
    androidx.compose.runtime.LaunchedEffect(app.learnvault.ui.ScreenState.launch) {
        if (app.learnvault.ui.ScreenState.launch == "share") {
            app.learnvault.ui.ScreenState.launch = ""
            val p = LinkFlow.describe(ctx, app.learnvault.ui.ScreenState.shareText)
            app.learnvault.ui.ScreenState.shareText = ""
            if (p.ok) { peek = p; showAdd = true } else toast(ctx, "No video link found in what you shared")
        }
    }

    var widgetAdded by remember { mutableStateOf(LvWidget.isAdded(ctx)) }
    val canPin = Build.VERSION.SDK_INT >= 26 && try {
        AppWidgetManager.getInstance(ctx).isRequestPinAppWidgetSupported()
    } catch (e: Throwable) { false }
    LaunchedEffect(widgetAdded) { if (widgetAdded && !store.widgetAdded) store.widgetAdded = true }

    val projection = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == Activity.RESULT_OK && d != null) {
            Tracker.set(true, "Starting…")
            try {
                ContextCompat.startForegroundService(
                    ctx.applicationContext,
                    Intent(ctx.applicationContext, CaptureService::class.java)
                        .putExtra("code", r.resultCode).putExtra("data", d)
                )
            } catch (e: Throwable) {
                Tracker.set(false, "Could not start tracking")
            }
        } else toast(ctx, "Tracking was not allowed")
    }

    val askProjection: () -> Unit = {
        try {
            val mpm = ctx.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
            projection.launch(mpm.createScreenCaptureIntent())
        } catch (e: Exception) {
            toast(ctx, "Could not start tracking on this phone")
        }
    }

    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askProjection() else toast(ctx, "Microphone permission is needed to listen to the phone audio")
    }

    fun requestNotif() {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    // the foreground service still runs without it; the old page asked here as well
                }
            } catch (e: Exception) { }
        }
    }

    fun beginConsent() {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) askProjection()
        else micPerm.launch(Manifest.permission.RECORD_AUDIO)
        requestNotif()
    }

    fun canOverlay(): Boolean = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(ctx)

    fun startTracking() {
        if (Build.VERSION.SDK_INT < 29) {
            toast(ctx, "Audio tracking needs Android 10 or newer. Use Add a link or Share instead.")
            return
        }
        if (!Models.ready(ctx, store.speechLang)) {
            showModel = true
            if (Models.bundled(ctx, store.speechLang)) {
                modelBusy = true
                modelErr = ""
                Thread {
                    try { Models.ensure(ctx.applicationContext, store.speechLang) { p, _, _ -> runOnMain { modelPct = p } } }
                    catch (e: Throwable) { runOnMain { modelErr = "The model could not be used. Try again." } }
                    runOnMain {
                        modelBusy = false
                        if (modelErr.isEmpty()) showModel = false
                    }
                }.start()
            }
            return
        }
        if (!canOverlay() && !store.ovSkip) { showOverlay = true; return }
        beginConsent()
    }

    fun trackToggle() {
        if (Tracker.on) {
            try { ctx.startService(Intent(ctx.applicationContext, CaptureService::class.java).setAction("STOP")) }
            catch (e: Exception) { toast(ctx, "Tracking works in the Android app") }
            return
        }
        if (!LinkFlow.trackSeen(ctx)) { showTrack = true; return }
        startTracking()
    }

    // get started on first use, like trackGate()
    fun trackGate() {
        if (Tracker.on || LinkFlow.trackSeen(ctx)) trackToggle() else showTrack = true
    }

    val un = state.prof.optString("name").trim().ifBlank { "Learner" }

    LvScreen {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                BasicText("Welcome back!", style = LvType.body.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium, color = LvTheme.colors.grey))
                BasicText(
                    un,
                    style = LvType.body.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = 38.sp, color = LvTheme.colors.ink),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            LvCircleButton("set", onSettings, description = "Settings")
        }

        HomeGauge(
            total = stats.total,
            g = stats.g,
            msg = if (trackOn) tmsg + " · counted today (approx.)" else "Videos, reels & shorts you watched today (approx.)",
            tracking = trackOn,
            seen = LinkFlow.trackSeen(ctx),
            onTrack = { trackGate() },
            onStop = {
                try { ctx.startService(Intent(ctx.applicationContext, CaptureService::class.java).setAction("STOP")) }
                catch (e: Exception) { toast(ctx, "Tracking works in the Android app") }
            }
        )

        if (noteCount == 0 && !LinkFlow.sampleSeen(ctx) && state.goal.isNotBlank()) {
            LvCard(modifier = Modifier.padding(top = 14.dp)) {
                BasicText("Make your first note", style = serif(20))
                BasicText(
                    "See how LearnVault turns a lesson into a study note. It takes about a minute.",
                    style = LvType.small.copy(color = LvTheme.colors.grey, lineHeight = 19.sp),
                    modifier = Modifier.padding(top = 4.dp)
                )
                LvPill("Try it now", {
                    when (LinkFlow.addSample(ctx)) {
                        "ok", "dup" -> {
                            LinkFlow.markSampleSeen(ctx)
                            toast(ctx, "Your note is being written. Open Library in a minute")
                            tick++
                        }
                        "nokey" -> toast(ctx, "Add your Gemini key in Settings first")
                        "wifi" -> toast(ctx, "Connect to the internet first")
                        else -> toast(ctx, "Works in the Android app")
                    }
                }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                BasicText(
                    "Not now",
                    modifier = Modifier.padding(top = 8.dp).lvClick {
                        LinkFlow.markSampleSeen(ctx); tick++
                    },
                    style = LvType.small.copy(color = LvTheme.colors.grey)
                )
            }
        }

        if (!widgetAdded && !widgetHidden && store.widgetDismissed < 2 && store.widgetBack < 2) {
            WidgetCard(
                onClose = { widgetHidden = true; store.widgetDismissed = store.widgetDismissed + 1 },
                onAdd = {
                    if (canPin && Build.VERSION.SDK_INT >= 26) {
                        try {
                            AppWidgetManager.getInstance(ctx).requestPinAppWidget(
                                ComponentName(ctx, LvWidget::class.java), null, null
                            )
                        } catch (e: Throwable) { }
                    }
                    showWidgetHow = true
                },
                onHow = { widgetStep = 0; showWidgetHow = true }
            )
        }

        val c = LvTheme.colors
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeAction("clip", "Add a link", "Paste a link, get your note and PDF", Modifier.weight(1f).fillMaxHeight()) {
                val p = LinkFlow.peekClipboard(ctx)
                if (!p.ok) { toast(ctx, if (p.err == "empty") "Copy a video link first" else "No video link found"); return@HomeAction }
                peek = p
                showAdd = true
            }
            HomeAction("spark", "Focus mode", "Timer, stopwatch, Pomodoro", Modifier.weight(1f).fillMaxHeight()) { onPage("focus") }
        }
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HomeAction("cards", "Revise" + (if (due > 0) " · $due due" else ""), "Quiz me, flashcards, spaced revision", Modifier.weight(1f).fillMaxHeight()) {
                onTab(Routes.REVISE)
            }
            HomeAction("layers", "Extra features", "Reel limit, routine, phone lock, tools", Modifier.weight(1f).fillMaxHeight()) { onPage("extra") }
        }

        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 18.dp, onClick = { onPage("prog") }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                IconBubble("chart")
                Column(modifier = Modifier.weight(1f)) {
                    BasicText("Progress and reports", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = c.ink))
                    BasicText("Charts, weekly and monthly PDF, by subject", style = LvType.small.copy(fontSize = 12.sp, color = c.grey, lineHeight = 18.sp), modifier = Modifier.padding(top = 4.dp))
                }
                LvIcon("chev", size = 18.dp, tint = c.grey)
            }
        }

        if (tags.isNotEmpty()) {
            val focusToday = FocusStore.today(ctx)
            val focusTarget = DailySummary.status(ctx).optInt("target", 60).coerceIn(10, 600)
            val focusPct = (100.0 * focusToday / focusTarget).toInt().coerceIn(0, 100)
            LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp, onClick = { onPage("focus") }) {
                BasicText("Today", style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText("Today’s focus", style = LvType.small.copy(color = c.ink, fontSize = 12.sp))
                    BasicText("$focusToday / $focusTarget min", style = LvType.strong.copy(fontSize = 12.sp, color = c.ink))
                }
                Box(Modifier.fillMaxWidth().padding(top = 5.dp).height(7.dp).clip(RoundedCornerShape(99.dp)).background(c.bar)) {
                    Box(Modifier.fillMaxWidth(focusPct / 100f).height(7.dp).clip(RoundedCornerShape(99.dp)).background(c.orange))
                }
                BasicText(
                    FocusStore.line(ctx),
                    style = LvType.small.copy(fontSize = 12.sp, color = c.grey, lineHeight = 17.sp),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            val mx = tags.maxOf { it.second }.coerceAtLeast(1)
            LvCard(modifier = Modifier.padding(top = 10.dp), padding = 14.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText("Goals in progress", style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                    BasicText("by tag", style = LvType.small.copy(color = c.grey))
                }
                tags.forEach { (tag, n) ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        BasicText("#$tag", style = LvType.small.copy(color = c.ink, fontSize = 12.sp))
                        BasicText(n.toString(), style = LvType.strong.copy(fontSize = 12.sp, color = c.ink))
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(6.dp).clip(RoundedCornerShape(99.dp)).background(c.bar)) {
                        Box(Modifier.fillMaxWidth(n.toFloat() / mx).height(6.dp).clip(RoundedCornerShape(99.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFFFFB06A), Color(0xFFFF7A1A)))))
                    }
                }
                BasicText(
                    "Small, separate bars keep one goal from hiding the others.",
                    style = LvType.small.copy(color = c.grey, fontSize = 12.sp, lineHeight = 17.sp),
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            LvCard(modifier = Modifier.padding(top = 10.dp), padding = 14.dp, onClick = {
                ScreenState.askDraft = "Give me one 5-minute challenge from what I saved today. One small task, then tell me how to check it."
                onPage("ask")
            }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconBubble("spark")
                    Column(Modifier.weight(1f)) {
                        BasicText("5-minute challenge", style = LvType.strong.copy(fontSize = 14.sp, lineHeight = 20.sp, color = c.ink))
                        BasicText("One small task from today’s notes", style = LvType.small.copy(color = c.grey, fontSize = 12.sp, lineHeight = 17.sp), modifier = Modifier.padding(top = 1.dp))
                    }
                    LvIcon("chev", size = 16.dp, tint = c.grey)
                }
            }
        }

        // old: .grid2.bx  margin 12px -1.5px 0, gap 10.5; .hc radius 38, no border, shadow 0 8 22 rgba(120,90,80,.10) + 0 1 4 .04, aspect 931/865
        Row(
            modifier = Modifier.padding(top = 12.dp)
                .layout { m, cons ->
                    val extra = 3.dp.roundToPx()
                    val pl = m.measure(cons.copy(minWidth = cons.maxWidth + extra, maxWidth = cons.maxWidth + extra))
                    layout(cons.maxWidth, pl.height) { pl.place(-extra / 2, 0) }
                }
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.5.dp)
        ) {
            val isDark = c.base.luminance() < 0.45f
            val hcShape = RoundedCornerShape(38.dp)
            val hcShadow = Color(0x1A785A50)
            Box(
                Modifier.weight(1f).aspectRatio(931f / 865f)
                    .shadow(12.dp, hcShape, ambientColor = hcShadow, spotColor = hcShadow)
                    .clip(hcShape)
                    .background(c.card)
                    .lvClick { onPage("allnotes") }
            ) {
                if (!isDark) Box(
                    Modifier.fillMaxSize().drawBehind {
                        // HTML: radial-gradient(120% 80% at 100% 62%, #e8f2d6 0, #f6faee 38%, #fff 68%)
                        val rx = size.width * 1.2f
                        val ry = size.height * 0.8f
                        val ctr = androidx.compose.ui.geometry.Offset(size.width, size.height * 0.62f)
                        withTransform({ scale(1f, ry / rx, pivot = ctr) }) {
                            drawRect(
                                brush = Brush.radialGradient(
                                    0f to Color(0xFFE8F2D6), 0.38f to Color(0xFFF6FAEE), 0.68f to Color.White,
                                    center = ctr, radius = rx
                                ),
                                topLeft = androidx.compose.ui.geometry.Offset(ctr.x - rx * 2f, ctr.y - rx * 2f),
                                size = androidx.compose.ui.geometry.Size(rx * 4f, rx * 4f)
                            )
                        }
                    }
                )
                if (!isDark) Box(
                    // .hc.nn::before: linear-gradient(100deg,#cde3ee,#cbe1d9 55%,#bcd7c3), mask transparent 46% -> black 80%, opacity .25
                    Modifier.fillMaxSize()
                        .graphicsLayer { alpha = 0.25f; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
                        .drawWithContent {
                            val w = size.width; val h = size.height
                            val a = Math.toRadians(100.0)
                            val dx = Math.sin(a).toFloat(); val dy = (-Math.cos(a)).toFloat()
                            val half = (Math.abs(w * dx) + Math.abs(h * dy)) / 2f
                            val ctr = androidx.compose.ui.geometry.Offset(w / 2f, h / 2f)
                            drawRect(
                                Brush.linearGradient(
                                    0f to Color(0xFFCDE3EE), 0.55f to Color(0xFFCBE1D9), 1f to Color(0xFFBCD7C3),
                                    start = androidx.compose.ui.geometry.Offset(ctr.x - dx * half, ctr.y - dy * half),
                                    end = androidx.compose.ui.geometry.Offset(ctr.x + dx * half, ctr.y + dy * half)
                                )
                            )
                            drawRect(
                                Brush.verticalGradient(0f to Color.Transparent, 0.46f to Color.Transparent, 0.80f to Color.Black, 1f to Color.Black),
                                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                            )
                        }
                )
                // .hct padding 15px 17px 0; .k 12.5px / 15px; .big 25px / 27.5px, margin-top 4
                Column(Modifier.fillMaxWidth().padding(start = 17.dp, end = 17.dp, top = 15.dp)) {
                    BasicText("Total Note", style = LvType.small.copy(fontSize = 12.5.sp, lineHeight = 15.sp, color = c.grey))
                    BasicText("$noteCount Notes", style = serif(25).copy(color = c.ink, lineHeight = 27.5.sp), modifier = Modifier.padding(top = 4.dp))
                }
                // .mini: left 3%, right 3%, bottom 2.7%, height 51.5%, radius 18%/36%, padding 11 6 0 13, shadow 0 2 8 rgba(110,150,130,.16)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.94f).fillMaxHeight(0.542f)) {
                    val miniBg = if (isDark) Color(0xFF1D2723) else Color.White
                    val miniBorder = if (isDark) Color(0xFF35503F) else Color.Transparent
                    val miniInk = if (isDark) Color(0xFFEEEEEE) else Color(0xFF111111)
                    val miniSub = if (isDark) Color(0xFF99AAAA) else Color(0xFF555555)
                    val miniShape = RoundedCornerShape(31.5.dp)
                    Column(
                        Modifier.align(Alignment.TopStart).fillMaxWidth().fillMaxHeight(0.950f)
                            .shadow(4.dp, miniShape, ambientColor = Color(0x296E9682), spotColor = Color(0x296E9682))
                            .clip(miniShape)
                            .background(miniBg)
                            .border(1.dp, miniBorder, miniShape)
                            .lvClick { onTab(Routes.COMMUNITY) }
                            .padding(start = 13.dp, top = 11.dp, end = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(44.5.dp).height(17.5.dp)) {
                                Avatar('A', Brush.linearGradient(listOf(Color(0xFFFFB27A), Color(0xFFFF7A1A))), miniBg, Modifier.offset(x = 0.dp))
                                Avatar('B', Brush.linearGradient(listOf(Color(0xFF9CCBFF), Color(0xFF4F9DE8))), miniBg, Modifier.offset(x = 13.5.dp))
                                Avatar('C', Brush.linearGradient(listOf(Color(0xFFB8E3C8), Color(0xFF2E9E5B))), miniBg, Modifier.offset(x = 27.dp))
                            }
                            Spacer(Modifier.width(4.dp))
                            BasicText("$summ notes", style = serif(15).copy(color = miniInk), maxLines = 1)
                        }
                        BasicText(
                            "Collaborate with friends and study together anytime",
                            style = LvType.small.copy(fontSize = 10.sp, color = miniSub, lineHeight = 11.8.sp, letterSpacing = (-0.1).sp),
                            modifier = Modifier.padding(top = 6.dp),
                            maxLines = 3
                        )
                    }
                }
            }
            // .hc.tp: padding 19.7 19 20 19.2
            Column(
                Modifier.weight(1f).aspectRatio(931f / 865f)
                    .shadow(12.dp, hcShape, ambientColor = hcShadow, spotColor = hcShadow)
                    .clip(hcShape)
                    .background(c.card)
                    .lvClick { onPage("topics") }
                    .padding(start = 19.2.dp, top = 19.7.dp, end = 19.dp, bottom = 20.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    TopicsBlue()
                    Box(Modifier.offset(x = 4.dp, y = (-3).dp)) { LvCircleButton("dots", {}, size = 26.dp, border = false, bg = Color.Transparent) }
                }
                Spacer(Modifier.weight(1f))
                BasicText("${stats.topics} Topics", style = serif(25).copy(color = c.ink, lineHeight = 27.5.sp))
                Row(modifier = Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    MiniCount("doc", noteCount)
                    MiniCount("play", stats.total)
                    MiniCount("spark", summ)
                }
            }
        }

        Banner {
            peek = null
            val p = LinkFlow.peekClipboard(ctx)
            if (p.ok) { peek = p; showAdd = true } else showAdd = false
            if (!p.ok) toast(ctx, if (p.err == "empty") "Copy a video link first" else "No video link found")
        }

        Spacer(Modifier.height(8.dp))
    }

    if (showTrack) {
        TrackSheet(
            videos = trkV, reels = trkR,
            onVideos = { trkV = it }, onReels = { trkR = it },
            onStart = {
                if (!trkV && !trkR) { toast(ctx, LvStrings.t("Pick at least one")); return@TrackSheet }
                store.trkVideos = trkV
                store.trkReels = trkR
                LinkFlow.markTrackSeen(ctx)
                showTrack = false
                startTracking()
            },
            onDismiss = { showTrack = false }
        )
    }

    if (showModel) {
        LvSheet({ if (!modelBusy) showModel = false }) {
            BasicText(if (Models.ready(ctx, store.speechLang)) "Offline speech is ready" else "One-time download", style = serif(24))
            BasicText(
                if (Models.ready(ctx, store.speechLang))
                    "This language is on your phone and works without internet. Audio is never saved or sent anywhere."
                else "To turn the phone’s audio into text on your phone, LearnVault needs the speech model (about "
                    + safeMb(ctx, store.speechLang) + " MB). It works offline after this. Audio is never saved or sent anywhere.",
                style = LvType.small.copy(color = LvTheme.colors.grey, lineHeight = 19.sp),
                modifier = Modifier.padding(top = 8.dp, bottom = 12.dp)
            )
            if (modelBusy) {
                BasicText("Downloading… $modelPct%", style = LvType.label.copy(color = LvTheme.colors.ink, fontSize = 13.sp))
                BasicText(
                    "You can keep using the app.",
                    style = LvType.small.copy(color = LvTheme.colors.grey),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (modelErr.isNotEmpty()) {
                BasicText(modelErr, style = LvType.small.copy(color = Color(0xFFE5484D)), modifier = Modifier.padding(top = 8.dp))
            }
            LvPill(
                if (Models.ready(ctx, store.speechLang)) "Continue" else if (modelBusy) "Downloading…" else "Download",
                {
                    if (Models.ready(ctx, store.speechLang)) {
                        showModel = false
                        startTracking()
                    } else if (!modelBusy) {
                        modelBusy = true
                        modelErr = ""
                        Thread {
                            try { Models.ensure(ctx.applicationContext, store.speechLang) { p, _, _ -> runOnMain { modelPct = p } } }
                            catch (e: Throwable) { runOnMain { modelErr = "The model could not be used. Try again." } }
                            runOnMain { modelBusy = false }
                        }.start()
                    }
                },
                modifier = Modifier.fillMaxWidth(), enabled = !modelBusy
            )
            LvPill("Not now", { if (!modelBusy) showModel = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }

    if (showOverlay) {
        LvSheet({ showOverlay = false }) {
            BasicText("Display over other apps", style = serif(24))
            BasicText(
                "While LearnVault tracks, a small panel can sit on the edge of your screen. It shows how your note is going and lets you stop tracking without opening the app.",
                style = LvType.small.copy(color = LvTheme.colors.grey, lineHeight = 19.sp),
                modifier = Modifier.padding(top = 8.dp, bottom = 14.dp)
            )
            LvPill("Allow", {
                showOverlay = false
                try {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + ctx.packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    toast(ctx, "After allowing it, tap Start tracking again")
                } catch (e: Exception) {
                    toast(ctx, "Open Settings, then Apps, then LearnVault, then Display over other apps")
                }
            }, modifier = Modifier.fillMaxWidth())
            LvPill("Track without the panel", {
                store.ovSkip = true
                showOverlay = false
                beginConsent()
            }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
            LvPill("Not now", { showOverlay = false }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
        }
    }

    if (showWidgetHow) {
        val wt = LvStrings.widget()
        LvSheet({ showWidgetHow = false; store.widgetBack = store.widgetBack + 1 }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(wt.head, style = LvType.strong.copy(fontSize = 18.sp, color = LvTheme.colors.ink), modifier = Modifier.weight(1f))
                LvCircleButton("x", { showWidgetHow = false; store.widgetBack = store.widgetBack + 1 }, size = 34.dp)
            }
            WidgetPhone(widgetStep, Modifier.fillMaxWidth().padding(vertical = 18.dp))
            BasicText(
                (widgetStep + 1).toString() + ". " + wt.steps[widgetStep].replace(Regex("<[^>]+>"), ""),
                style = LvType.body.copy(color = LvTheme.colors.ink, lineHeight = 21.sp)
            )
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.Center) {
                repeat(4) { i ->
                    Box(
                        Modifier.padding(horizontal = 4.dp).size(if (i == widgetStep) 9.dp else 7.dp)
                            .clip(RoundedCornerShape(percent = 50))
                            .background(if (i == widgetStep) LvTheme.colors.orange else LvTheme.colors.line)
                            .lvClick { widgetStep = i }
                    )
                }
            }
            if (canPin) {
                LvPill(wt.add, {
                    try {
                        AppWidgetManager.getInstance(ctx).requestPinAppWidget(ComponentName(ctx, LvWidget::class.java), null, null)
                    } catch (e: Throwable) { }
                }, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
            }
        }
    }

    if (showAdd) {
        AddLinkSheet(
            mode = "add",
            initial = peek,
            onDismiss = { showAdd = false; peek = null },
            onSettings = { showAdd = false; peek = null; onSettings() },
            onAdded = { id ->
                showAdd = false
                peek = null
                tick++
                ScreenState.curId = id
                onPage("item")
            },
            onOpen = { showAdd = false; peek = null; onPage("item") }
        )
    }
}

private fun serif(n: Int) = LvType.body.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = n.sp)

private fun runOnMain(f: () -> Unit) {
    android.os.Handler(android.os.Looper.getMainLooper()).post(f)
}

private fun safeMb(ctx: Context, lang: String): Int =
    try { Models.expectedMB(lang) } catch (e: Throwable) { 40 }

private const val GMIN = 0.05f

/** easeOutCubic like the old animateGauge(): e = 1 - (1 - p)^3 */
private val EaseOutCubic = androidx.compose.animation.core.Easing { p -> 1f - (1f - p) * (1f - p) * (1f - p) }

/**
 * The Home meter. Numbers are the FINAL css of index.html (the later .gauge block overrides the first one):
 * box aspect 360/250, margin -9px -16px 0, svg mask black to 80% / .5 at 90% / clear at 100%,
 * number top 45.2% 46px serif, caption top 64% (left/right 20%) 12.5px / line-height 1.2, button top 80%
 * (pill 46 high, padding 22, 15px, gap 8, icons 18). Animation as animateGauge(): 1.3 s easeOutCubic arc + marker + counting number,
 * ticks fade in one after the other, rocket bobs (2.6 s), marker pulses (2.2 s).
 */
@Composable
private fun HomeGauge(total: Int, g: Double, msg: String, tracking: Boolean, seen: Boolean, onTrack: () -> Unit, onStop: () -> Unit) {
    val c = LvTheme.colors
    val isDark = c.base.luminance() < 0.45f
    val gv = maxOf(g.toFloat(), GMIN)
    val prog = remember { androidx.compose.animation.core.Animatable(0f) }
    val tickT = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(total, g) {
        prog.snapTo(0f); tickT.snapTo(0f)
        kotlinx.coroutines.coroutineScope {
            launch { tickT.animateTo(1.5f, androidx.compose.animation.core.tween(1500, easing = androidx.compose.animation.core.LinearEasing)) }
            prog.animateTo(1f, androidx.compose.animation.core.tween(1300, easing = EaseOutCubic))
        }
    }
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "gauge")
    val bob by inf.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2600, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "bob"
    )
    val pulse by inf.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(2200, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "pulse"
    )
    val e = prog.value
    val shownTotal = Math.round(total * e)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val padPx = 16.dp.roundToPx()          // margin: -9px -16px 0
                val upPx = 9.dp.roundToPx()
                val fullW = constraints.maxWidth + padPx * 2
                val p = measurable.measure(constraints.copy(minWidth = fullW, maxWidth = fullW))
                layout(constraints.maxWidth, p.height - upPx) { p.placeRelative(-padPx, -upPx) }
            }
    ) {
        val bw = maxWidth
        val h = bw * 250f / 360f
        val bobF: Float = bob
        val pulseF: Float = pulse
        Box(Modifier.fillMaxWidth().height(h)) {
            Canvas(
                Modifier.fillMaxSize().clipToBounds()
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
            ) {
                val sc = maxOf(size.width / 360f, size.height / 250f)
                val dx = (size.width - 360f * sc) / 2f
                translate(left = dx, top = 0f) {
                    scale(sc, sc, pivot = Offset.Zero) {
                        if (!isDark) {
                            val dome = Path().apply { addOval(androidx.compose.ui.geometry.Rect(GCX - 348f, 426f - 348f, GCX + 348f, 426f + 348f)) }
                            drawPath(
                                dome,
                                Brush.linearGradient(
                                    listOf(Color(0xFFFCE8D2), Color(0xFFFBDCCB), Color(0xFFF9D3CC)),
                                    start = Offset(0f, 70f), end = Offset(360f, 250f)
                                )
                            )
                            drawCircle(Color(0xFFFFF3E4).copy(alpha = .70f), 346f, Offset(GCX, 426f), style = Stroke(3f))
                        }
                        for (i in 0..62) {
                            val f = i / 62f
                            if (f <= gv + .006f) continue
                            val delay = .15f + i * .011f
                            val alpha = ((tickT.value - delay) / .4f).coerceIn(0f, 1f)
                            if (alpha <= 0f) continue
                            drawLine(Color(0xFFD8D5D1).copy(alpha = alpha), gp(f, GR - 3.5f), gp(f, GR + 3.5f), strokeWidth = 2.3f, cap = StrokeCap.Round)
                        }
                        val sweepF = gv * e
                        if (sweepF > 0f) {
                            val p0 = gp(0f, GR)
                            val path = Path().apply {
                                moveTo(p0.x, p0.y)
                                arcTo(androidx.compose.ui.geometry.Rect(GCX - GR, GCY - GR, GCX + GR, GCY + GR), -90f - GA, 2f * GA * sweepF, false)
                            }
                            drawPath(path, Color(0xFFF28A34), style = Stroke(6.5f, cap = StrokeCap.Butt))
                        }
                        drawMarker(GMIN + (gv - GMIN) * e, -2.5f * pulseF)
                        drawRocket(.89f, -3f * bobF, 4f * bobF)
                    }
                }
                // the old mask-image on the svg: black to 80%, .5 at 90%, clear at 100%
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black, 0.8f to Color.Black, 0.9f to Color.Black.copy(alpha = .5f), 1f to Color.Transparent
                    ),
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn
                )
            }
            BasicText(
                shownTotal.toString(),
                style = serifStyle(46).copy(lineHeight = 46.sp, textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().padding(top = h * .452f)
            )
            BasicText(
                msg,
                style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 15.sp, textAlign = TextAlign.Center),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = h * .64f).padding(horizontal = bw * .20f),
                maxLines = 2
            )
            Row(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = h * .80f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .height(46.dp)
                        .shadow(8.dp, RoundedCornerShape(percent = 50), ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000))
                        .clip(RoundedCornerShape(percent = 50))
                        .background(c.pill)
                        .lvClick(onClick = if (tracking) onStop else onTrack)
                        .padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LvIcon(if (tracking) "stop" else "play", size = 18.dp, tint = c.pillText)
                    BasicText(
                        if (tracking) "Stop tracking" else if (seen) "Start tracking" else "Get started",
                        style = LvType.body.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = c.pillText)
                    )
                    LvIcon("chev", size = 18.dp, tint = c.pillText)
                }
            }
        }
    }
}

/** marker = translate(point) rotate(angle); the pulse moves it up by up to 2.5 in its own (rotated) space. Triangle is filled AND stroked 2 (round join). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMarker(f: Float, dy: Float) {
    val p = gp(f, GR)
    val angle = -GA + 2 * GA * f
    withTransform({ translate(p.x, p.y); rotate(angle, pivot = Offset.Zero); translate(0f, dy) }) {
        val tri = Path().apply { moveTo(-7.5f, -17.5f); lineTo(7.5f, -17.5f); lineTo(0f, -8f); close() }
        drawPath(tri, Color(0xFFF28A34))
        drawPath(tri, Color(0xFFF28A34), style = Stroke(2f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(Color(0xFFE8913F).copy(alpha = .9f), Offset(0f, -8f), Offset(0f, 8f), 2f, cap = StrokeCap.Round)
    }
}

/** rocket = translate(point) rotate(angle) translate(0 -1); bob = up to 3 and rotate 4 degrees */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRocket(f: Float, dy: Float, rot: Float) {
    val p = gp(f, GR)
    val angle = -GA + 2 * GA * f
    withTransform({ translate(p.x, p.y); rotate(angle, pivot = Offset.Zero); translate(0f, -1f); translate(0f, dy); rotate(rot, pivot = Offset.Zero) }) {
        val body = Path().apply {
            moveTo(0f, -8f)
            cubicTo(3f, -5f, 3.5f, 1f, 2.2f, 5f)
            lineTo(-2.2f, 5f)
            cubicTo(-3.5f, 1f, -3f, -5f, 0f, -8f)
            close()
        }
        drawPath(body, Color(0xFFF28A34))
        val wings = Path().apply {
            moveTo(-2.2f, 2f); lineTo(-5f, 6f); lineTo(-2f, 5.2f); close()
            moveTo(2.2f, 2f); lineTo(5f, 6f); lineTo(2f, 5.2f); close()
        }
        drawPath(wings, Color(0xFFF28A34))
        drawCircle(Color(0xFFFCE8D2), 1.2f, Offset(0f, -2f))
    }
}

private fun gp(f: Float, r: Float): Offset {
    val a = (-GA + 2 * GA * f) * Math.PI.toFloat() / 180f
    return Offset(GCX + r * sin(a), GCY - r * cos(a))
}

@Composable
private fun serifStyle(size: Int) = LvType.body.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = size.sp, color = LvTheme.colors.ink)

@Composable
private fun HomeAction(icon: String, title: String, sub: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LvTheme.colors
    LvCard(modifier = modifier, padding = 14.dp, onClick = onClick) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(c.bar),
            contentAlignment = Alignment.Center
        ) { LvIcon(icon, size = 15.dp, tint = c.orange) }
        BasicText(title, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 17.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp))
        BasicText(sub, style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey, lineHeight = 16.sp), modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun IconBubble(icon: String) {
    val c = LvTheme.colors
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(c.bar),
        contentAlignment = Alignment.Center
    ) { LvIcon(icon, size = 16.dp, tint = c.orange) }
}

@Composable
private fun Avatar(ch: Char, brush: Brush, borderColor: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(17.5.dp).clip(CircleShape).background(brush).border(1.5.dp, borderColor, CircleShape),
        contentAlignment = Alignment.Center
    ) { BasicText(ch.toString(), style = LvType.strong.copy(fontSize = 8.sp, color = Color.White)) }
}

/** .hc.tp .blue: 37px, radial-gradient(circle at 30% 30%, #8cc4ea, #4f9de8), shadow 0 8 16 .28; floats 3px (3.6 s) and a ring spreads 0 -> 9px and fades (3.6 s). */
@Composable
private fun TopicsBlue() {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "blue")
    val fl = t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.FastOutSlowInEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "fl")
    val ph = t.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(3600, easing = androidx.compose.animation.core.LinearEasing)), label = "ring")
    Box(
        Modifier.size(37.dp).graphicsLayer { translationY = -3.dp.toPx() * fl.value }
            .drawBehind {
                val p = ph.value
                if (p < 0.7f) {
                    val k = p / 0.7f
                    val e = 1f - (1f - k) * (1f - k)
                    drawCircle(Color(0x4D4F9DE8).copy(alpha = 0.30f * (1f - e)), radius = size.width / 2f + 9.dp.toPx() * e)
                }
            }
            .shadow(8.dp, CircleShape, ambientColor = Color(0x474F9DE8), spotColor = Color(0x474F9DE8))
            .clip(CircleShape)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0xFF8CC4EA), Color(0xFF4F9DE8)),
                        center = androidx.compose.ui.geometry.Offset(size.width * 0.3f, size.height * 0.3f),
                        radius = size.width * 0.7f * 1.4142f
                    )
                )
            },
        contentAlignment = Alignment.Center
    ) { LvIcon("folder", size = 19.dp, tint = Color.White) }
}

@Composable
private fun MiniCount(icon: String, n: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        LvIcon(icon, size = 14.dp, tint = LvTheme.colors.grey)
        BasicText(n.toString(), style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey))
    }
}

@Composable
private fun Banner(onClick: () -> Unit) {
    val c = LvTheme.colors
    val isDark = c.base.luminance() < 0.45f
    val fg = if (isDark) Color(0xFFF4F1EB) else Color(0xFF111111)
    val bg = if (isDark) listOf(Color(0xFF2A2420), Color(0xFF3A2A1C)) else listOf(Color(0xFFFFFBEA), Color(0xFFFFE3C8))
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            .shadow(10.dp, shape, ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
            .clip(shape)
            .background(Brush.linearGradient(bg))
            .lvClick(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LvIcon("share", size = 14.dp, tint = fg)
            BasicText(
                "Transform educational",
                style = LvType.small.copy(fontSize = 12.sp, color = fg),
                modifier = Modifier.padding(start = 6.dp).weight(1f)
            )
            LvIcon("chev", size = 18.dp, tint = fg)
        }
        BasicText(
            buildAnnotatedString {
                append("Transform educational ")
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append("videos into smart study notes")
                }
                append(" with AI instantly.")
            },
            style = LvType.body.copy(fontSize = 15.sp, color = fg, lineHeight = 21.sp),
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun WidgetCard(onClose: () -> Unit, onAdd: () -> Unit, onHow: () -> Unit) {
    val c = LvTheme.colors
    val wt = LvStrings.widget()
    LvCard(modifier = Modifier.padding(top = 14.dp), padding = 16.dp) {
        Box(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(13.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFFFFD9BD), Color(0xFFFF9A52)))),
                    contentAlignment = Alignment.Center
                ) { LvIcon("layers", size = 22.dp, tint = Color.White) }
                Column(Modifier.weight(1f).padding(end = 26.dp)) {
                    BasicText(wt.title, style = LvType.strong.copy(fontSize = 16.5.sp, color = c.ink, lineHeight = 21.sp))
                    BasicText(wt.sub, style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey, lineHeight = 18.sp), modifier = Modifier.padding(top = 4.dp))
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) {
                LvCircleButton("x", onClose, size = 30.dp, border = false, bg = Color.Transparent, tint = c.grey)
            }
        }
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                Modifier.height(40.dp).lvClick(onClick = onAdd)
                    .background(c.pill, RoundedCornerShape(percent = 50)).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { BasicText(wt.add, style = LvType.strong.copy(fontSize = 14.sp, color = c.pillText)) }
            BasicText(wt.how, modifier = Modifier.lvClick(onClick = onHow), style = LvType.small.copy(fontSize = 13.sp, color = c.grey))
        }
    }
}

@Composable
private fun WidgetPhone(step: Int, modifier: Modifier = Modifier) {
    val c = LvTheme.colors
    Box(modifier.height(160.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.width(94.dp).height(150.dp).clip(RoundedCornerShape(16.dp))
                .background(c.card).padding(7.dp)
        ) {
            Column {
                repeat(3) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                        repeat(3) {
                            Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(c.chip))
                        }
                    }
                }
                Box(
                    Modifier.fillMaxWidth().padding(top = 2.dp).height(38.dp).clip(RoundedCornerShape(9.dp))
                        .background(Color(0xFFFFB27A)),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(if (step == 3) "LearnVault" else "Widgets", style = LvType.strong.copy(fontSize = 10.sp, color = Color.White))
                }
            }
        }
    }
}

@Composable
private fun TrackSheet(videos: Boolean, reels: Boolean, onVideos: (Boolean) -> Unit, onReels: (Boolean) -> Unit, onStart: () -> Unit, onDismiss: () -> Unit) {
    val c = LvTheme.colors
    LvSheet(onDismiss) {
        BasicText(LvStrings.t("What should we track?"), style = serif(24))
        BasicText(
            LvStrings.t("Choose what LearnVault counts while it listens. You can change this later."),
            style = LvType.small.copy(color = c.grey, lineHeight = 19.sp),
            modifier = Modifier.padding(top = 8.dp)
        )
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip(if (videos && reels) "All videos & all reels/shorts" else if (videos) "Only videos" else if (reels) "Only reels & shorts" else "Pick at least one",
                onClick = { }, on = false)
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LvChip("Videos", onClick = { onVideos(!videos) }, on = videos)
            LvChip("Reels & Shorts", onClick = { onReels(!reels) }, on = reels)
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(LvStrings.t("Reel counter"), style = LvType.label.copy(fontSize = 14.sp, color = c.ink))
                BasicText(
                    "Counts reels and shorts while LearnVault listens.",
                    style = LvType.small.copy(color = c.grey, fontSize = 12.sp)
                )
            }
            LvSwitch(on = true, onChange = { })
        }
        LvPill(LvStrings.t("Start"), onStart, modifier = Modifier.fillMaxWidth().padding(top = 16.dp), enabled = videos || reels)
        LvPill("Not now", onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), secondary = true)
    }
}
