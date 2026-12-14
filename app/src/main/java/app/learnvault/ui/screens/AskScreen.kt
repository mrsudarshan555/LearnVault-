package app.learnvault.ui.screens

import androidx.compose.foundation.interaction.MutableInteractionSource

import app.learnvault.ui.components.LvBlurWhile

import androidx.compose.foundation.layout.offset

import androidx.compose.ui.graphics.BlendMode

import androidx.compose.ui.draw.drawWithContent

import androidx.compose.ui.graphics.CompositingStrategy

import androidx.compose.ui.window.DialogProperties

import androidx.compose.ui.window.Dialog

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Ai
import app.learnvault.Store
import app.learnvault.data.Chats
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import app.learnvault.R
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.core.content.ContextCompat
import app.learnvault.data.LiveTalk
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import org.json.JSONObject

@Composable
fun AskScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }
    var chatId by remember { mutableStateOf("") }
    var msgs by remember { mutableStateOf<List<Chats.Msg>>(emptyList()) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var attachments by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var attachmentNames by remember { mutableStateOf<List<String>>(emptyList()) }
    val listState = rememberLazyListState()

    fun open(id: String) { chatId = id; msgs = Chats.msgs(ctx, id) }

    LaunchedEffect(Unit) {
        val first = Chats.all(ctx).firstOrNull()?.optString("id").orEmpty()
        if (ScreenState.askProject.isNotBlank()) {
            val pid = ScreenState.askProject
            ScreenState.askProject = ""
            val nid = Chats.create(ctx)
            Chats.setProj(ctx, nid, pid)
            open(nid)
            app.learnvault.ui.components.toast(ctx, "New chat in the project")
        } else open(if (first.isBlank()) Chats.create(ctx) else first)
        if (ScreenState.askDraft.isNotBlank()) {
            text = ScreenState.askDraft
            ScreenState.askDraft = ""
        }
    }
    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bmp ->
        if (bmp == null) return@rememberLauncherForActivityResult
        try {
            val bos = java.io.ByteArrayOutputStream()
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, bos)
            attachments = attachments + ("image/jpeg" to Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP))
            attachmentNames = attachmentNames + "photo.jpg"
        } catch (e: Exception) { }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val files = ArrayList<Pair<String, String>>()
        val names = ArrayList<String>()
        for (u in uris.take(3)) {
            try {
                val mime = ctx.contentResolver.getType(u) ?: "application/octet-stream"
                val bytes = ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: continue
                if (bytes.size > 7_000_000) continue
                files.add(mime to Base64.encodeToString(bytes, Base64.NO_WRAP))
                names.add(u.lastPathSegment?.substringAfterLast('/') ?: "file")
            } catch (e: Exception) { }
        }
        attachments = files; attachmentNames = names
    }

    fun send() {
        val q = text.trim()
        if (q.isEmpty() && attachments.isEmpty()) return
        if (busy) return
        if (store.key.isBlank()) {
            msgs = msgs + Chats.Msg("m", "Add your Gemini key in Settings > AI to start chatting.")
            return
        }
        val id = chatId.ifBlank { Chats.create(ctx).also { chatId = it } }
        val attached = if (attachments.isEmpty()) "" else "\n\n[Attached ${attachments.size} file(s)]"
        val shown = q.ifEmpty { "See the attached file" } + attached
        Chats.add(ctx, id, "u", shown)
        msgs = Chats.msgs(ctx, id)
        val files = attachments
        text = ""; attachments = emptyList(); attachmentNames = emptyList(); busy = true
        val historyText = Chats.msgs(ctx, id).dropLast(1).takeLast(12)
            .joinToString("\n") { (if (it.role == "u") "Learner: " else "Saathi: ") + it.text }
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                Ai.ask(store.key, store.goal, store.mode, q, "", historyText, store.memCard, if (files.isEmpty()) null else files)
            }
            val answer = r.data?.optString("answer")?.ifBlank { null }
            val err = r.error
            val out = answer ?: when (err) {
                "key" -> "That Gemini key was refused. Add it again in Settings > AI."
                "rate" -> "The free daily limit is over. Try again later or add another key."
                "network", "wifi" -> "No internet right now. Check the connection and ask again."
                else -> "The answer could not be made right now. Try once more."
            }
            Chats.add(ctx, id, "m", out)
            msgs = Chats.msgs(ctx, id)
            busy = false
        }
    }

    // ---- live voice talk (the old "Ask Saathi" button) ----
    val lstate by LiveTalk.state.collectAsState()
    val llines by LiveTalk.lines.collectAsState()
    val llevel by LiveTalk.level.collectAsState()
    val lspeaking by LiveTalk.speaking.collectAsState()
    val lmuted by LiveTalk.muted.collectAsState()
    val liveOn = lstate == "connecting" || lstate == "live"
    var wasLive by remember { mutableStateOf(false) }
    val chatIdNow by rememberUpdatedState(chatId)
    fun flushLive() {
        val ls = LiveTalk.lines.value
        if (ls.isEmpty()) return
        for ((r, t) in ls) if (t.isNotBlank()) Chats.add(ctx, chatIdNow, r, t.trim())
        LiveTalk.lines.value = emptyList()
        msgs = Chats.msgs(ctx, chatIdNow)
    }
    fun beginLive() {
        val st = Store(ctx)
        if (st.key.isBlank()) { toast(ctx, "Add your Gemini key in Settings first"); return }
        val r = LiveTalk.start(ctx)
        if (r != "ok") toast(ctx, "Could not start the talk")
    }
    var pendingShare by remember { mutableStateOf("") }   // "cam" / "scr": start this once the live talk is connected
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) beginLive() else { pendingShare = ""; toast(ctx, "Allow the microphone to talk with Saathi") }
    }
    fun startTalk() {
        if (liveOn) return
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginLive()
        else micPerm.launch(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(lstate) {
        if (liveOn) wasLive = true
        else if (wasLive) { wasLive = false; flushLive() }
    }
    DisposableEffect(Unit) { onDispose { if (LiveTalk.state.value != "off") { flushLive(); LiveTalk.stop() } } }

    // ---- live camera and screen share (HTML plus menu: "Live camera", "Share screen"). They only work while a live talk runs. ----
    val camOn by LiveTalk.cam.collectAsState()
    val scrOn by LiveTalk.screen.collectAsState()
    fun beginCam() {
        LiveTalk.cam.value = true
        LiveTalk.sendText("The learner turned on the live camera. You now see what it shows, as pictures. Do not describe it unless asked; say one short sentence that you can see.")
    }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) beginCam() else toast(ctx, "Allow the camera to show Saathi what you see")
    }
    val scrLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == android.app.Activity.RESULT_OK && d != null) app.learnvault.LiveShareService.start(ctx, r.resultCode, d)
        else toast(ctx, "Screen sharing was not allowed")
    }
    fun runShare(kind: String) {
        if (kind == "cam") {
            if (camOn) return
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) beginCam()
            else camPerm.launch(Manifest.permission.CAMERA)
        } else {
            if (scrOn) return
            try {
                val mpm = ctx.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
                scrLauncher.launch(mpm.createScreenCaptureIntent())
            } catch (e: Exception) { toast(ctx, "Could not share the screen on this phone") }
        }
    }
    fun askShare(kind: String) {
        if (lstate == "live") runShare(kind) else { pendingShare = kind; startTalk() }
    }
    LaunchedEffect(lstate) {
        if (lstate == "live" && pendingShare.isNotEmpty()) { val k = pendingShare; pendingShare = ""; runShare(k) }
        else if (lstate == "error") pendingShare = ""
    }

    var drawer by remember { mutableStateOf(false) }
    var plusMenu by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var dq by remember { mutableStateOf("") }
    val cfgW = LocalConfiguration.current
    val maxBub = (minOf(cfgW.screenWidthDp, 430) - 32) * 0.84f
    val chatMode = msgs.isNotEmpty() || busy || liveOn || llines.isNotEmpty()
    val chatTitle = if (chatMode) (Chats.get(ctx, chatId)?.optString("title").orEmpty().ifBlank { "New chat" }) else ""
    fun newChat() { chatId = Chats.create(ctx); msgs = emptyList(); text = ""; attachments = emptyList(); attachmentNames = emptyList() }

    LvBlurWhile(true)
    val sheetShape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
    val frac by animateFloatAsState(if (expanded || chatMode) 0.94f else 0.66f, label = "askSheet")
    val noRipple = remember { MutableInteractionSource() }
    val sheetBrush: Brush = if (c.dark) Brush.verticalGradient(listOf(Color(0xFF0A0A0A), Color(0xFF000000)))
    else Brush.radialGradient(
        0f to Color(0xFFFFD9C6), 0.55f to Color(0xFFFFF1E8), 1f to Color(0xFFFFFFFF),
        center = androidx.compose.ui.geometry.Offset(cfgW.screenWidthDp * 1.6f, 0f), radius = cfgW.screenHeightDp * 1.9f
    )
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    Box(
        modifier = Modifier.fillMaxSize().clickable(interactionSource = noRipple, indication = null) { onBack() }.imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
    Box(modifier = Modifier.fillMaxWidth().widthIn(max = 430.dp).fillMaxHeight(frac).clip(sheetShape).background(sheetBrush)
        .clickable(interactionSource = noRipple, indication = null) { }) {
        Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(width = 38.dp, height = 5.dp).background(c.line.copy(alpha = 0.22f), RoundedCornerShape(percent = 50)))
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp).padding(top = 6.dp)) {
            // header: menu (44) on the left, chat title, new chat + more (36) on the right  (.shist .hdpill #chtitle)
            Box(modifier = Modifier.fillMaxWidth().height(56.dp)) {
                Box(
                    Modifier.align(Alignment.CenterStart).size(44.dp).lvClick(onClick = { drawer = true }).clip(CircleShape).background(c.card).border(1.dp, c.line, CircleShape),
                    contentAlignment = Alignment.Center
                ) { LvIcon("a_menu3", size = 20.dp, tint = c.ink, contentDescription = "Chats") }
                if (chatMode) BasicText(
                    chatTitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = LvType.strong.copy(fontSize = 15.5.sp, color = c.ink),
                    modifier = Modifier.align(Alignment.CenterStart).padding(start = 52.dp, end = 88.dp)
                )
                Row(
                    Modifier.align(Alignment.CenterEnd).clip(RoundedCornerShape(percent = 50)).background(c.card).border(1.dp, c.line, RoundedCornerShape(percent = 50)).padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(Modifier.size(40.dp).lvClick(onClick = { expanded = !expanded }), contentAlignment = Alignment.Center) {
                        LvIcon("expand", size = 20.dp, tint = c.ink, contentDescription = "Expand")
                    }
                    Box(Modifier.size(40.dp).lvClick(onClick = { newChat() }), contentAlignment = Alignment.Center) {
                        LvIcon("a20_new", size = 22.dp, tint = c.ink, contentDescription = "New chat")
                    }
                    Box(Modifier.size(40.dp).lvClick(onClick = { moreMenu = true }), contentAlignment = Alignment.Center) {
                        LvIcon("dots", size = 20.dp, tint = c.ink, contentDescription = "More")
                    }
                }
            }

            if (!chatMode) {
                // empty state: orb, "Instant Notes / From What You Watch", two chips
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height((cfgW.screenHeightDp * 0.10f).dp))
                    Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.size(132.dp).clip(CircleShape).background(Brush.radialGradient(listOf(Color(0x33FF9646), Color.Transparent))))
                        Image(painter = painterResource(id = R.drawable.ai_assistant_icon), contentDescription = null, modifier = Modifier.size(92.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    BasicText("Instant Notes", style = LvType.title.copy(fontSize = 30.sp, lineHeight = 34.5.sp, color = Color(0xFF9A9A9A), textAlign = TextAlign.Center))
                    BasicText("From What You Watch", style = LvType.title.copy(fontSize = 30.sp, lineHeight = 34.5.sp, color = c.ink, textAlign = TextAlign.Center))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("Recap my day", "Revise by talking").forEach { label ->
                            val shape = RoundedCornerShape(percent = 50)
                            Box(
                                Modifier.lvClick(onClick = { if (label == "Recap my day") { text = label; send() } else startTalk() })
                                    .shadow(6.dp, shape, ambientColor = Color(0x24E7772D), spotColor = Color(0x24E7772D))
                                    .background(c.chip, shape).border(1.5.dp, Color(0x59E7772D), shape)
                                    .padding(horizontal = 18.dp, vertical = 11.dp)
                            ) { BasicText(label, style = LvType.strong.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.ink)) }
                        }
                    }
                }
            } else {
                val shownMsgs = msgs + llines.map { Chats.Msg(it.first, it.second) }
                LaunchedEffect(shownMsgs.size, llines.lastOrNull()?.second?.length ?: 0) { if (shownMsgs.isNotEmpty()) listState.animateScrollToItem(shownMsgs.size) }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            val fade = 30.dp.toPx()
                            drawRect(
                                brush = Brush.verticalGradient(0f to Color.Transparent, (fade / size.height).coerceIn(0.02f, 0.5f) to Color.Black),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shownMsgs.size, key = { it }) { i ->
                        val m = shownMsgs[i]
                        if (m.role == "u") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Box(
                                    modifier = Modifier.widthIn(max = maxBub.dp)
                                        .background(c.ubub, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp))
                                        .border(1.dp, c.line, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp))
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    SelectionContainer { BasicText(m.text, style = LvType.body.copy(fontSize = 15.sp, lineHeight = 22.sp, color = c.ink)) }
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 2.dp)) {
                                SelectionContainer { AskMarkdown(m.text) }
                            }
                        }
                    }
                    if (liveOn && llines.isEmpty() && msgs.isEmpty()) item("lvstat") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            BasicText(
                                if (lstate == "connecting") "Connecting…" else if (lmuted) "Mic is off" else "Listening — just talk",
                                style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(vertical = 2.dp, horizontal = 8.dp)
                            )
                        }
                    }
                    if (busy) item("thinking") {
                        BasicText("…", style = LvType.body.copy(fontSize = 22.sp, color = c.grey), modifier = Modifier.padding(start = 2.dp))
                    }
                    item("space") { Spacer(Modifier.height(8.dp)) }
                }
            }

            if (camOn || scrOn) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    if (camOn) AskCamPreview(onStop = { LiveTalk.cam.value = false })
                    if (scrOn) {
                        Row(
                            Modifier.background(c.bar, RoundedCornerShape(percent = 50)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(8.dp).background(Color(0xFFE5484D), CircleShape))
                            BasicText("Sharing your screen", style = LvType.small.copy(fontSize = 12.sp, color = c.ink))
                            Box(
                                Modifier.background(Color(0xFF0A0A0A), RoundedCornerShape(percent = 50)).lvClick(onClick = { app.learnvault.LiveShareService.stop(ctx) }).padding(horizontal = 12.dp, vertical = 6.dp)
                            ) { BasicText("Stop", style = LvType.label.copy(fontSize = 12.sp, color = Color.White)) }
                        }
                    }
                }
            }

            if (attachmentNames.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                    attachmentNames.take(2).forEach { n ->
                        Box(Modifier.background(c.bar, RoundedCornerShape(percent = 50)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                            BasicText(n, style = LvType.small.copy(fontSize = 11.sp, color = c.grey), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (attachmentNames.size > 2) BasicText("+${attachmentNames.size - 2}", style = LvType.small.copy(color = c.orange))
                }
            }

            // composer  (.tool: radius 30, bg --tool, 1px line, shadow 0 8 22 .07, padding 6)
            val toolShape = RoundedCornerShape(30.dp)
            val hasText = text.isNotBlank() || attachments.isNotEmpty()
            val pulse by animateFloatAsState(targetValue = if (liveOn) 1f + llevel.coerceIn(0f, 1f) * 0.45f else 1f, label = "orb")
            Row(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(top = 8.dp, bottom = 12.dp)
                    .shadow(8.dp, toolShape, ambientColor = Color(0x12000000), spotColor = Color(0x12000000))
                    .background(c.tool, toolShape).border(1.dp, c.line, toolShape).padding(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!hasText || liveOn) {
                    val pill = RoundedCornerShape(percent = 50)
                    Row(
                        Modifier.height(48.dp).lvClick(onClick = { if (liveOn) LiveTalk.stop() else startTalk() })
                            .then(if (liveOn) Modifier.background(Brush.linearGradient(listOf(Color(0xFFFFC08A), Color(0xFFFF7A1A))), pill) else Modifier.background(c.chip, pill))
                            .padding(start = 10.dp, end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (liveOn && lstate == "live") {
                            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(Color.White)) }
                        } else {
                            Image(painter = painterResource(id = R.drawable.ai_assistant_icon), contentDescription = null, modifier = Modifier.size(24.dp).graphicsLayer { scaleX = pulse; scaleY = pulse })
                        }
                        BasicText(
                            if (!liveOn) "Ask Saathi" else if (lstate == "live") "Stop" else "Connecting…",
                            style = LvType.label.copy(fontSize = 13.sp, color = if (liveOn) Color.White else c.ink), maxLines = 1
                        )
                    }
                }
                BasicTextField(
                    value = text, onValueChange = { text = it },
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp, max = 132.dp).padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    textStyle = LvType.body.copy(fontSize = 15.sp, lineHeight = 22.sp, color = c.ink),
                    cursorBrush = SolidColor(c.orange),
                    maxLines = 5
                )
                if (hasText) {
                    Box(
                        Modifier.padding(2.dp).size(44.dp).lvClick(onClick = { send() })
                            .shadow(6.dp, CircleShape, ambientColor = Color(0x47F4533B), spotColor = Color(0x47F4533B))
                            .background(Brush.linearGradient(listOf(Color(0xFFFF9A6B), Color(0xFFF4533B))), CircleShape),
                        contentAlignment = Alignment.Center
                    ) { LvIcon("a_send", size = 24.dp, tint = Color.White, contentDescription = "Send") }
                }
                if (!hasText || liveOn) {   // html .tool: the mic hides while you type, the send button takes its place
                    Box(Modifier.size(48.dp).lvClick(onClick = { if (liveOn) LiveTalk.setMuted(!lmuted) else startTalk() }), contentAlignment = Alignment.Center) {
                        LvIcon(if (liveOn && lmuted) "a20_micslash" else "a20_mic", size = 24.dp, tint = if (liveOn && !lmuted) c.ink else c.grey, contentDescription = if (liveOn) (if (lmuted) "Unmute" else "Mute") else "Microphone")
                    }
                }
                Box(Modifier.size(48.dp).lvClick(onClick = { plusMenu = true }), contentAlignment = Alignment.Center) {
                    LvIcon("a20_plus", size = 24.dp, tint = c.grey, contentDescription = "Add photo, files, live camera, screen share")
                }
            }
        }

        if (drawer) {
            Box(Modifier.fillMaxSize().background(Color(0x61000000)).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { drawer = false })
            Column(
                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.82f).widthIn(max = 330.dp)
                    .background(c.base).statusBarsPadding().navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 14.dp)
            ) {
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(painter = painterResource(id = R.drawable.ai_assistant_icon), contentDescription = null, modifier = Modifier.size(30.dp).clip(CircleShape))
                        BasicText("Saathi", style = LvType.title.copy(fontSize = 26.sp, color = c.ink))
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 8.dp).background(c.chip, RoundedCornerShape(14.dp)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LvIcon("a20_search", size = 18.dp, tint = c.grey)
                    Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.CenterStart) {
                        if (dq.isEmpty()) BasicText("Search chats and notes", style = LvType.body.copy(fontSize = 14.5.sp, color = c.grey))
                        BasicTextField(value = dq, onValueChange = { dq = it }, singleLine = true, textStyle = LvType.body.copy(fontSize = 14.5.sp, color = c.ink), cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth())
                    }
                }
                val all = Chats.all(ctx).filter { dq.isBlank() || it.optString("title").contains(dq.trim(), ignoreCase = true) }
                BasicText("Chats", style = LvType.small.copy(fontSize = 14.sp, color = c.grey), modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 4.dp))
                LazyColumn(Modifier.weight(1f)) {
                    items(all.size, key = { all[it].optString("id") }) { i ->
                        val o = all[i]
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).lvClick(onClick = { drawer = false; open(o.optString("id")) }).padding(horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LvIcon("a_chat", size = 20.dp, tint = c.grey)
                            BasicText(o.optString("title").ifBlank { "Chat" }, style = LvType.body.copy(fontSize = 16.sp, color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.End) {
                    val dark = c.dark
                    Box(
                        Modifier.height(52.dp).lvClick(onClick = { drawer = false; newChat() })
                            .background(if (dark) Color(0xFFF3EFE9) else Color(0xFF111111), RoundedCornerShape(percent = 50)).padding(horizontal = 24.dp),
                        contentAlignment = Alignment.Center
                    ) { BasicText("+ New chat", style = LvType.label.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (dark) Color(0xFF111111) else Color.White)) }
                }
            }
        }
    }

        if (plusMenu) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = noRipple, indication = null) { plusMenu = false })
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 84.dp).widthIn(min = 230.dp)
                    .shadow(20.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x38000000), spotColor = Color(0x38000000))
                    .background(c.card, RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(6.dp)
            ) {
                data class PItem(val icon: Int, val title: String, val sub: String, val act: () -> Unit)
                listOf(
                    PItem(R.drawable.cds_icon_camera, "Take a photo", "Open the camera and ask about it") { plusMenu = false; camera.launch(null) },
                    PItem(R.drawable.cds_icon_image, "Photos and files", "Gallery, PDF, Word, Excel, audio, video, text") { plusMenu = false; picker.launch("*/*") },
                    PItem(R.drawable.lv_ic_livecam, "Live camera", "Show Saathi what you see, live") { plusMenu = false; askShare("cam") },
                    PItem(R.drawable.lv_ic_livescreen, "Share screen", "Saathi sees your screen and guides you") { plusMenu = false; askShare("scr") },
                    PItem(R.drawable.cds_icon_shapes, "Connectors", "YouTube, Claude and more") { plusMenu = false; onPage("p5conn") },
                    PItem(R.drawable.cds_icon_tasks, "Tools", "Alarms, notes, quizzes and more") { plusMenu = false; onPage("p5tools") }
                ).forEach { it ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).lvClick(onClick = it.act).padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(painter = painterResource(id = it.icon), contentDescription = null, modifier = Modifier.size(22.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(c.ink))
                        Column {
                            BasicText(it.title, style = LvType.body.copy(fontSize = 14.sp, color = c.ink))
                            BasicText(it.sub, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                        }
                    }
                }
            }
        }
        if (moreMenu) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = noRipple, indication = null) { moreMenu = false })
            Column(
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp, top = 60.dp).widthIn(min = 200.dp)
                    .shadow(20.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x38000000), spotColor = Color(0x38000000))
                    .background(c.card, RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(6.dp)
            ) {
                BasicText("New chat", style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).lvClick(onClick = { moreMenu = false; newChat() }).padding(horizontal = 12.dp, vertical = 13.dp))
                BasicText("Delete this chat", style = LvType.body.copy(fontSize = 14.sp, color = c.useless), modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).lvClick(onClick = {
                    moreMenu = false
                    if (chatId.isNotBlank()) Chats.delete(ctx, chatId)
                    chatId = Chats.create(ctx); msgs = emptyList()
                }).padding(horizontal = 12.dp, vertical = 13.dp))
            }
        }
    }
    }
}

/** Live camera: a small rounded preview in the sheet. One JPEG about every second goes to the live talk (CameraFeed, LiveMedia.kt). */
@Composable
private fun AskCamPreview(onStop: () -> Unit) {
    val holder = remember { arrayOfNulls<app.learnvault.CameraFeed>(1) }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    DisposableEffect(Unit) { onDispose { try { holder[0]?.stop() } catch (_: Throwable) { }; holder[0] = null } }
    Box(Modifier.size(width = 112.dp, height = 150.dp).clip(RoundedCornerShape(18.dp)).background(Color.Black)) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c ->
                val tv = android.view.TextureView(c)
                val f = app.learnvault.CameraFeed(c, tv, { j -> LiveTalk.sendImage(j) }, { m -> main.post { toast(c, m); onStop() } })
                holder[0] = f
                f.start()
                tv
            },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color(0x99000000), RoundedCornerShape(percent = 50)).lvClick(onClick = { try { holder[0]?.flip() } catch (_: Throwable) { } }).padding(horizontal = 9.dp, vertical = 5.dp)
        ) { BasicText("Flip", style = LvType.label.copy(fontSize = 11.sp, color = Color.White)) }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).background(Color(0xFF0A0A0A), RoundedCornerShape(percent = 50)).lvClick(onClick = onStop).padding(horizontal = 14.dp, vertical = 6.dp)
        ) { BasicText("Stop", style = LvType.label.copy(fontSize = 12.sp, color = Color.White)) }
    }
}

/** Small markdown for AI answers: headings, bullets, **bold**, `code`, ``` blocks (the old page renders full markdown; tables are not drawn yet). */
@Composable
private fun AskMarkdown(src: String) {
    val c = LvTheme.colors
    val base = LvType.body.copy(fontSize = 15.sp, lineHeight = 24.sp, color = c.ink)
    fun inline(t: String): AnnotatedString = buildAnnotatedString {
        var i = 0
        while (i < t.length) {
            if (t.startsWith("**", i)) {
                val e = t.indexOf("**", i + 2)
                if (e > 0) { withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(t.substring(i + 2, e)) }; i = e + 2; continue }
            }
            if (t[i] == '`') {
                val e = t.indexOf('`', i + 1)
                if (e > 0) { withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = c.bar, fontSize = 13.5.sp)) { append(t.substring(i + 1, e)) }; i = e + 1; continue }
            }
            append(t[i]); i++
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var inCode = false
        val code = StringBuilder()
        for (raw in src.split("\n")) {
            val line = raw.trimEnd()
            if (line.trimStart().startsWith("```")) {
                if (inCode) {
                    Box(Modifier.fillMaxWidth().background(c.bar, RoundedCornerShape(12.dp)).padding(10.dp)) {
                        val snippet = code.toString().trimEnd()
                        val cx = LocalContext.current
                        Column {
                            BasicText("Copy", style = base.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.align(Alignment.End).lvClick {
                                (cx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                    .setPrimaryClip(android.content.ClipData.newPlainText("code", snippet))
                            })
                            BasicText(snippet, style = base.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp))
                        }
                    }
                    code.clear(); inCode = false
                } else inCode = true
                continue
            }
            if (inCode) { code.append(raw).append('\n'); continue }
            val h = Regex("^(#{1,3})\\s+(.*)").find(line)
            val b = Regex("^\\s*[-*•]\\s+(.*)").find(line)
            when {
                line.isBlank() -> Spacer(Modifier.height(4.dp))
                h != null -> BasicText(inline(h.groupValues[2]), style = base.copy(fontWeight = FontWeight.SemiBold, fontSize = if (h.groupValues[1].length == 1) 19.sp else 17.sp, lineHeight = 26.sp), modifier = Modifier.padding(top = 6.dp))
                b != null -> Row { BasicText("•  ", style = base); BasicText(inline(b.groupValues[1]), style = base, modifier = Modifier.weight(1f)) }
                else -> BasicText(inline(line), style = base)
            }
        }
        if (inCode && code.isNotEmpty()) BasicText(code.toString(), style = base.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp))
    }
}
