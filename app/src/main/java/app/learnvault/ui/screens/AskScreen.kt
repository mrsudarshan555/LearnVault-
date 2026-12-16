package app.learnvault.ui.screens

import androidx.compose.foundation.interaction.MutableInteractionSource


import androidx.compose.foundation.layout.offset

import androidx.compose.ui.graphics.BlendMode

import androidx.compose.ui.draw.drawWithContent

import androidx.compose.ui.graphics.CompositingStrategy

import androidx.compose.ui.window.DialogProperties

import androidx.compose.ui.window.Dialog

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.key
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import app.learnvault.AskAgent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.IntrinsicSize
import app.learnvault.data.ItemsRepo
import app.learnvault.data.MemItems
import app.learnvault.data.QuizRepo
import app.learnvault.data.Repo
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import app.learnvault.Speaker
import app.learnvault.ScreenExplain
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
import kotlinx.coroutines.async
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.core.content.ContextCompat
import app.learnvault.data.LiveTalk
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import org.json.JSONObject

@Composable
fun AskScreen(onBack: () -> Unit, onPage: (String) -> Unit, onTab: (String) -> Unit = {}) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }
    // v4.145: the first chat is opened in the very first frame (no empty chat shown first and swapped a moment later)
    val firstChatId = remember { if (ScreenState.askProject.isNotBlank()) "" else Chats.all(ctx).firstOrNull()?.optString("id").orEmpty() }
    var chatId by remember { mutableStateOf(firstChatId) }
    var msgs by remember { mutableStateOf<List<Chats.Msg>>(if (firstChatId.isBlank()) emptyList() else Chats.msgs(ctx, firstChatId)) }
    var text by remember { mutableStateOf("") }
    val composerFocus = remember { FocusRequester() }
    var selectedUserMessage by remember { mutableStateOf<Int?>(null) }
    var speakingMessage by remember { mutableStateOf<String?>(null) }
    fun stopSpeech() {
        Speaker.stop()
        speakingMessage = null
    }
    DisposableEffect(Unit) {
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        Speaker.onEnd = { main.post { speakingMessage = null } }
        Speaker.onFail = { reason ->
            main.post {
                speakingMessage = null
                toast(ctx, when (reason) {
                    "key" -> "Add your Gemini key in Settings > AI to play voice"
                    "rate" -> "Voice is busy right now. Try again shortly"
                    else -> "Could not make the spoken reply. Check your connection and try again"
                })
            }
        }
        onDispose {
            Speaker.stop()
            Speaker.onEnd = null
            Speaker.onFail = null
        }
    }
    var busy by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var attachments by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var attachmentNames by remember { mutableStateOf<List<String>>(emptyList()) }
    val listState = rememberLazyListState()

    // ---- pictures sent during a live talk (ChatGPT style: they pile up in the middle as tilted cards, the orb parks at the bottom) ----
    var shots by remember { mutableStateOf<List<AskShot>>(emptyList()) }
    var shotSeq by remember { mutableStateOf(0) }
    var shotCam by remember { mutableStateOf(false) }   // the camera card with the round shutter
    // ---- chat tools (ChatGPT / Claude style): think, search the web, make a picture (Pro) ----
    var webOn by remember { mutableStateOf(true) }
    var thinkOn by remember { mutableStateOf(false) }
    var imgMode by remember { mutableStateOf(false) }
    var busyKind by remember { mutableStateOf("think") }   // what the dots say while the answer is made
    // v4.142: the answer while it is being made (thought, searches, words). Read only inside AskStreamBlock, so the list itself does not recompose per piece.
    val streamS = remember { mutableStateOf<AskAgent.Progress?>(null) }
    var lastFiles by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }   // for "Try again" after an unfinished answer
    fun pushShots(items: List<AskShotData>) {
        if (items.isEmpty()) return
        for (d in items) LiveTalk.sendImage(d.jpeg)
        val what = if (items.size == 1) "a picture" else "${items.size} pictures"
        LiveTalk.sendText("The learner just sent $what. Look at it now. If they have not asked anything yet, say in one short sentence what you see and ask what they want to know.")
        LiveTalk.lines.value = LiveTalk.lines.value + ("u" to "[Sent $what]")
        val add = items.map { shotSeq += 1; AskShot(shotSeq, it.bmp.asImageBitmap()) }
        shots = (shots + add).takeLast(5)
    }
    fun liveImages(uris: List<android.net.Uri>) {
        scope.launch {
            val out = withContext(Dispatchers.IO) {
                uris.take(4).mapNotNull { u ->
                    try {
                        val mime = ctx.contentResolver.getType(u) ?: ""
                        if (!mime.startsWith("image/")) return@mapNotNull null
                        val b = ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: return@mapNotNull null
                        if (b.size > 15_000_000) null else askShotFrom(b)
                    } catch (_: Throwable) { null }
                }
            }
            if (out.isEmpty()) toast(ctx, "Only pictures can be sent while talking") else pushShots(out)
        }
    }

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
        } else if (chatId.isBlank()) open(if (first.isBlank()) Chats.create(ctx) else first)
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
        if (LiveTalk.state.value == "live" || LiveTalk.state.value == "connecting") { liveImages(uris); return@rememberLauncherForActivityResult }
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
        attachments = (attachments + files).take(6); attachmentNames = (attachmentNames + names).take(6)
    }

    /** Asks the AI about [q] for chat [id] (the question is already saved in the chat). Streams the answer when the chat agent is used. */
    fun runAnswer(id: String, q: String, files: List<Pair<String, String>>, wantImg: Boolean) {
        busy = true
        val historyText = Chats.msgs(ctx, id).dropLast(1).takeLast(12)
            .joinToString("\n") { (if (it.role == "u") "Learner: " else "Saathi: ") + AskAgent.forModel(it.text) }
        if (webOn || thinkOn || wantImg) {
            busyKind = if (wantImg) "img" else if (thinkOn) "deep" else "web"
            val pro = Repo.state.value.plan == "pro"
            streamS.value = null
            scope.launch {
                val out = withContext(Dispatchers.IO) {
                    kotlinx.coroutines.coroutineScope {
                        val imageJob = if (webOn && !wantImg && files.isNullOrEmpty() && q.isNotBlank()) {
                            async { AskAgent.findTopicImage(q) }
                        } else null
                        val answerJob = async {
                            AskAgent.respondStream(ctx, store.key, store.goal, store.mode, q, historyText, store.memCard, if (files.isEmpty()) null else files, webOn, thinkOn, wantImg, pro) { p -> streamS.value = p }
                        }
                        val result = answerJob.await()
                        val image = imageJob?.await()
                        if (image == null || !AskAgent.isCommonsImageUrl(image.url)) result
                        else {
                            val photo = "\n\n:::photo\n${image.url}|${image.caption}|${image.credit}|${image.source}\n:::"
                            AskAgent.Result(result.text + photo, result.complete)
                        }
                    }
                }
                Chats.add(ctx, id, "m", out.text)   // saved only now, when the answer is complete (or kept with its "Try again" line)
                msgs = Chats.msgs(ctx, id)
                streamS.value = null
                busy = false
            }
            return
        }
        busyKind = "think"
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                Ai.ask(store.key, store.goal, store.mode, q, "", historyText, store.memCard, if (files.isEmpty()) null else files)
            }
            val answer = r.data?.optString("answer")?.ifBlank { null }
            val err = r.error
            val out = answer ?: AskAgent.errorText(err)
            Chats.add(ctx, id, "m", out)
            msgs = Chats.msgs(ctx, id)
            busy = false
        }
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
        val imgLines = StringBuilder()
        var otherFiles = 0
        for ((mime, b64) in attachments) {
            if (mime.startsWith("image/")) {
                try {
                    val dir = java.io.File(ctx.filesDir, "lv_chat_img"); dir.mkdirs()
                    val f = java.io.File(dir, "up_" + System.currentTimeMillis() + "_" + imgLines.length + (if (mime.contains("png")) ".png" else ".jpg"))
                    f.writeBytes(Base64.decode(b64, Base64.NO_WRAP))
                    imgLines.append("![photo](lv:").append(f.name).append(")\n")
                } catch (e: Exception) { otherFiles += 1 }
            } else otherFiles += 1
        }
        val attached = if (otherFiles == 0) "" else "\n\n[Attached $otherFiles file(s)]"
        val shown = imgLines.toString() + q.ifEmpty { if (imgLines.isNotEmpty()) "What is this?" else "See the attached file" } + attached
        Chats.add(ctx, id, "u", shown)
        msgs = Chats.msgs(ctx, id)
        val files = attachments
        text = ""; attachments = emptyList(); attachmentNames = emptyList()
        val wantImg = imgMode || AskAgent.wantsPicture(q)
        imgMode = false
        lastFiles = files
        runAnswer(id, q, files, wantImg)
    }

    /** Reloads saved chat images from disk so Retry/Regenerate works even after reopening the screen. */
    fun savedFilesFrom(msgText: String): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        val dir = java.io.File(ctx.filesDir, "lv_chat_img")
        for (m in Regex("!\\[[^\\]]*]\\(lv:([^)]+)\\)").findAll(msgText)) {
            val name = m.groupValues[1].trim()
            if (name.isEmpty() || name.contains("/") || name.contains("..")) continue
            try {
                val f = java.io.File(dir, name)
                if (!f.exists()) continue
                val mime = if (name.endsWith(".png", true)) "image/png" else "image/jpeg"
                val b64 = Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)
                out.add(mime to b64)
            } catch (_: Exception) { }
        }
        return out
    }

    /** "Not finished. Try again": drops the unfinished answer and asks the same question again. */
    fun retryLast() {
        if (busy) return
        val id = chatId
        if (id.isBlank()) return
        val cur = Chats.msgs(ctx, id)
        if (cur.isEmpty() || !cur.last().text.contains(":::retry")) return
        Chats.removeLast(ctx, id)
        val left = Chats.msgs(ctx, id)
        val lastU = left.lastOrNull { it.role == "u" } ?: return
        val files = if (lastFiles.isNotEmpty()) lastFiles else savedFilesFrom(lastU.text)
        lastFiles = files
        val q = lastU.text.replace(Regex("(?m)^!\\[[^\\]]*]\\([^)]*\\)\\s*$"), "").replace(Regex("\n\n\\[Attached \\d+ file\\(s\\)]$"), "").trim()
        msgs = left
        runAnswer(id, q, files, AskAgent.wantsPicture(q))
    }

    /** "Regenerate": the last answer is dropped and the same question is asked again. */
    fun regenLast() {
        if (busy) return
        val id = chatId
        if (id.isBlank()) return
        val cur = Chats.msgs(ctx, id)
        if (cur.isEmpty() || cur.last().role == "u") return
        Chats.removeLast(ctx, id)
        val left = Chats.msgs(ctx, id)
        val lastU = left.lastOrNull { it.role == "u" } ?: return
        val files = if (lastFiles.isNotEmpty()) lastFiles else savedFilesFrom(lastU.text)
        lastFiles = files
        val q = lastU.text.replace(Regex("(?m)^!\\[[^\\]]*]\\([^)]*\\)\\s*$"), "").replace(Regex("\n\n\\[Attached \\d+ file\\(s\\)]$"), "").trim()
        msgs = left
        runAnswer(id, q, files, AskAgent.wantsPicture(q))
    }

    // ---- voice typing: the mic button types what you say into the box (html micdict + recbar). The live call is the "Ask Saathi" button. ----
    var dictOn by remember { mutableStateOf(false) }
    var dictSendNow by remember { mutableStateOf(false) }
    val dict = remember {
        AskDictation(ctx, { store.lang },
            onResult = { t, snd -> dictOn = false; text = (text.trimEnd() + " " + t).trim(); if (snd) dictSendNow = true },
            onEnd = { why ->
                dictOn = false
                if (why == "none") toast(ctx, "I did not hear anything. Tap the mic and try again")
                else if (why == "na") toast(ctx, "Voice typing is not available on this phone")
                else if (why == "perm") toast(ctx, "Allow the microphone to type by voice")
                else if (why.isNotEmpty()) toast(ctx, "Voice typing stopped. Try again")
            })
    }
    DisposableEffect(Unit) { onDispose { dict.destroy() } }
    LaunchedEffect(dictSendNow) { if (dictSendNow) { dictSendNow = false; send() } }
    val dictPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { dictOn = true; dict.start() } else toast(ctx, "Allow the microphone to type by voice")
    }
    fun startDict() {
        stopSpeech()
        if (busy) return
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) { dictOn = true; dict.start() }
        else dictPerm.launch(Manifest.permission.RECORD_AUDIO)
    }
    var viewer by remember { mutableStateOf<String?>(null) }   // a picture opened full size

    // ---- live voice talk (the old "Ask Saathi" button) ----
    val lstate by LiveTalk.state.collectAsState()
    val llinesAll by LiveTalk.lines.collectAsState()
    val llines = if (app.learnvault.ScreenExplain.visualsActive.value) llinesAll.take(0) else llinesAll   // v4.148: no transcript while the AI draws
    val llevel by LiveTalk.level.collectAsState()
    val lspeaking by LiveTalk.speaking.collectAsState()
    val lmuted by LiveTalk.muted.collectAsState()
    val liveOn = lstate == "connecting" || lstate == "live"
    val liveErr = lstate == "error"          // the call broke: the orb stays, goes grey with a red ring, and a tap on it connects again
    val liveUi = liveOn || liveErr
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
        stopSpeech()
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
    val shotPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) shotCam = true else toast(ctx, "Allow the camera to take a photo for Saathi")
    }
    fun openShotCam() {
        if (lstate != "live") { toast(ctx, "Wait until Saathi is connected"); return }
        val go: () -> Unit = {
            if (camOn) { LiveTalk.cam.value = false; scope.launch { delay(400); shotCam = true } } else { shotCam = true }
        }
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) go() else shotPerm.launch(Manifest.permission.CAMERA)
    }
    fun sendLive() {
        val q = text.trim()
        if (q.isEmpty()) return
        LiveTalk.sendText(q)
        LiveTalk.lines.value = LiveTalk.lines.value + ("u" to q)
        text = ""
    }
    LaunchedEffect(liveUi) { if (!liveUi) { shots = emptyList(); shotCam = false } }
    // a broken call is tried once more by itself, quietly; only if that fails too does the orb ask for a tap
    var autoTry by remember { mutableStateOf(0) }
    LaunchedEffect(lstate) {
        if (lstate == "live") autoTry = 0
        else if (lstate == "error" && autoTry < 1) { autoTry += 1; delay(700); if (LiveTalk.state.value == "error") startTalk() }
    }
    LaunchedEffect(lstate) {
        if (lstate == "live" && pendingShare.isNotEmpty()) { val k = pendingShare; pendingShare = ""; runShare(k) }
        else if (lstate == "error") pendingShare = ""
    }

    var drawer by remember { mutableStateOf(false) }
    var plusMenu by remember { mutableStateOf(false) }
    val plusP = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(plusMenu) {
        if (plusMenu) { plusP.snapTo(0f); plusP.animateTo(1f, androidx.compose.animation.core.tween(160)) }
    }
    var expanded by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var dq by remember { mutableStateOf("") }
    val cfgW = LocalConfiguration.current
    val maxBub = (minOf(cfgW.screenWidthDp, 430) - 32) * 0.84f
    val chatMode = msgs.isNotEmpty() || busy || liveUi || llines.isNotEmpty()
    val showChat = msgs.isNotEmpty() || busy || llines.isNotEmpty()   // body only: a live call alone does not turn the orb into a chat list
    val chatTitle = if (chatMode) (Chats.get(ctx, chatId)?.optString("title").orEmpty().ifBlank { "New chat" }) else ""
    fun newChat() { chatId = Chats.create(ctx); msgs = emptyList(); text = ""; attachments = emptyList(); attachmentNames = emptyList() }

    var showAdd by remember { mutableStateOf(false) }
    val state0 by Repo.state.collectAsState()
    val items0 by ItemsRepo.items.collectAsState()
    val full = expanded
    val sheetShape = RoundedCornerShape(if (full) 0.dp else 34.dp)
    val noRipple = remember { MutableInteractionSource() }
    // full-screen look (old "#sheet.full .sheetcard": white with a peach glow on top and a blue one bottom right)
    val sheetBrush: Brush = if (c.dark) Brush.verticalGradient(listOf(Color(0xFF0A0A0A), Color(0xFF000000)))
    else Brush.radialGradient(
        0f to Color(0xFFFFD9C6), 0.55f to Color(0xFFFFF1E8), 1f to Color(0xFFFFFFFF),
        center = androidx.compose.ui.geometry.Offset(cfgW.screenWidthDp * 1.6f, 0f), radius = cfgW.screenHeightDp * 1.9f
    )
    // html: #sheet slides up in .35s cubic-bezier(.2,.8,.2,1), #scrim fades to rgba(0,0,0,.35) in .25s; its children "rise" one after the other
    var shown by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    fun close() { if (closing) return; closing = true; shown = false; scope.launch { delay(300); onBack() } }
    val slideP = animateFloatAsState(if (shown) 1f else 0f, tween(350, easing = AskEase), label = "askSlide")
    val scrimP = animateFloatAsState(if (shown) 1f else 0f, tween(250), label = "askScrim")
    val shadowC = if (c.dark) Color(0x8C000000) else Color(0x38E7772D)
    Dialog(onDismissRequest = { close() }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
    val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
    SideEffect {
        dialogWindow?.let { w ->
            w.setDimAmount(0f)   // the only dim is the html scrim below
            // v4.146: the dialog window itself runs under the status bar and the navigation bar (a light band showed at the top and the bottom)
            w.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
            // no grey band over the status bar / navigation bar: the sheet's scrim runs edge to edge
            w.statusBarColor = android.graphics.Color.TRANSPARENT
            w.navigationBarColor = android.graphics.Color.TRANSPARENT
            if (android.os.Build.VERSION.SDK_INT >= 29) { w.isStatusBarContrastEnforced = false; w.isNavigationBarContrastEnforced = false }
        }
    }
    Box(
        modifier = Modifier.fillMaxSize()
            .drawBehind { drawRect(Color.Black.copy(alpha = 0.35f * scrimP.value)) }
            .clickable(interactionSource = noRipple, indication = null) { close() },
        contentAlignment = Alignment.BottomCenter
    ) {
    Column(
        modifier = (if (full) Modifier.fillMaxSize()
            else Modifier.widthIn(max = 430.dp).fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp))
            .graphicsLayer { translationY = size.height * 1.1f * (1f - slideP.value) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
    Box(modifier = (if (full) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height((cfgW.screenHeightDp * 0.72f).dp))
        .then(if (full) Modifier else Modifier.shadow(28.dp, sheetShape, clip = false, ambientColor = shadowC, spotColor = shadowC))
        .clip(sheetShape)
        .then(if (full && c.dark) Modifier.background(sheetBrush) else Modifier.askCardGlow(c.dark, full))
        .then(if (full) Modifier else Modifier.border(1.dp, if (c.dark) Color(0x14FFFFFF) else Color(0xA6FFFFFF), sheetShape))
        .clickable(interactionSource = noRipple, indication = null) { }) {
        if (!full) Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).size(width = 44.dp, height = 5.dp).background(Color(0x52786E64), RoundedCornerShape(3.dp)))
        Column(modifier = Modifier.fillMaxSize().then(if (full) Modifier.statusBarsPadding().imePadding() else Modifier).padding(horizontal = 16.dp).padding(top = 6.dp)) {
            // header: menu (44) on the left, chat title, new chat + more on the right  (.shist .hdpill #chtitle)
            // in the small card the orb starts at 38px (padding-top of #sheet .sheetcard), so the header only takes 32px of height there
            val shrinkHdr = !full && !chatMode
            Box(modifier = Modifier.fillMaxWidth().zIndex(1f)
                .then(if (shrinkHdr) Modifier.layout { m, cons -> val pl = m.measure(cons); layout(pl.width, 32.dp.roundToPx()) { pl.place(0, 0) } } else Modifier)
                .height(56.dp)) {
                Box(
                    Modifier.align(Alignment.CenterStart).lvRise(shown, 0).size(44.dp).lvClick(onClick = { drawer = true }).shadow(2.dp, CircleShape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000)).background(if (c.dark) Color(0xFF2A2723) else Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) { LvIcon("a_menu3", size = 20.dp, tint = c.ink, contentDescription = "Chats") }
                if (chatMode) BasicText(
                    chatTitle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = LvType.strong.copy(fontSize = 15.5.sp, color = c.ink),
                    modifier = Modifier.align(Alignment.CenterStart).lvRise(shown, 80).padding(start = 52.dp, end = 150.dp)
                )
                // html .hdpill: three separate buttons 46 x 44, 2px apart, the outer ones round on the outside (22) and 8 inside
                val btnBg = if (c.dark) Color(0xFF2A2723) else Color.White
                val segShadow = Color(0x1A000000)
                Row(Modifier.align(Alignment.CenterEnd).lvRise(shown, 160), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    val sL = RoundedCornerShape(topStart = 22.dp, bottomStart = 22.dp, topEnd = 8.dp, bottomEnd = 8.dp)
                    val sM = RoundedCornerShape(8.dp)
                    val sR = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 22.dp, bottomEnd = 22.dp)
                    Box(Modifier.size(width = 46.dp, height = 44.dp).lvClick(onClick = { expanded = !expanded })
                        .shadow(2.dp, sL, ambientColor = segShadow, spotColor = segShadow).background(btnBg, sL), contentAlignment = Alignment.Center) {
                        LvIcon(if (full) "collapse" else "expand", size = 20.dp, tint = c.ink, contentDescription = if (full) "Close full screen" else "Full screen")
                    }
                    Box(Modifier.size(width = 46.dp, height = 44.dp).lvClick(onClick = { newChat() })
                        .shadow(2.dp, sM, ambientColor = segShadow, spotColor = segShadow).background(btnBg, sM), contentAlignment = Alignment.Center) {
                        LvIcon("a20_new", size = 22.dp, tint = c.ink, contentDescription = "New chat")
                    }
                    Box(Modifier.size(width = 46.dp, height = 44.dp).lvClick(onClick = { moreMenu = true })
                        .shadow(2.dp, sR, ambientColor = segShadow, spotColor = segShadow).background(btnBg, sR), contentAlignment = Alignment.Center) {
                        LvIcon("dots", size = 20.dp, tint = c.ink, contentDescription = "More")
                    }
                }
            }

            // the four cards of the old p3Empty(): today's revision, add a video, up to two things from memory (else fallbacks)
            val dueN = remember(state0.q, items0, state0.notes) {
                val ids = HashSet<String>()
                items0.forEach { ids.add(it.optString("id")) }
                for (i in 0 until state0.notes.length()) state0.notes.optJSONObject(i)?.let { ids.add(it.optString("id")) }
                try { QuizRepo.dueCount(state0, ids, System.currentTimeMillis().toDouble()) } catch (e: Throwable) { 0 }
            }
            val firstName = state0.displayName.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
            val memPool = remember {
                if (!MemItems.isOn(ctx)) emptyList() else {
                    val seed = System.currentTimeMillis() / 3600000L
                    MemItems.load(ctx).filter { it.by == "user" && it.kind in listOf("interest", "goal", "project", "like") }
                        .sortedBy { (it.t * 7 + seed) % 97 }.take(2)
                }
            }
            fun ask(q: String) { text = q; send() }
            val emptyCards: List<AskCard> = run {
                val l = ArrayList<AskCard>()
                l.add(AskCard("Today\u2019s revision", if (dueN > 0) "$dueN ready" else "Quiz yourself") { if (dueN > 0) { onTab("revise") } else ask("Quiz me on something I learned recently.") })
                l.add(AskCard("Add a video", "Paste a link") { showAdd = true })
                memPool.forEach { x ->
                    val t = x.text.replace(Regex("^(learner |user )?(wants to |likes to )?", RegexOption.IGNORE_CASE), "").take(34)
                    l.add(AskCard(t, "Learn something small") { ask("Teach me one small, useful thing today about: " + x.text) })
                }
                val fb = ArrayList<AskCard>()
                fb.add(AskCard("Explain a topic", "In simple words") { ask("Explain a topic from my notes in simple words.") })
                fb.add(AskCard("Coding practice", "One small task") { ask("Give me one small coding task to practise.") })
                fb.add(AskCard("Learn hacking safely", "CTF and your own lab") { ask("Teach me one beginner ethical-hacking idea I can try in my own lab or a CTF.") })
                while (l.size < 4 && fb.isNotEmpty()) l.add(fb.removeAt(0))
                l.take(4)
            }
            // empty state: orb, "Instant Notes / From What You Watch", hello and cards
            val emptyBody: @Composable () -> Unit = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (full) Spacer(Modifier.height((cfgW.screenHeightDp * 0.10f).dp))
                    AskOrb(
                        Modifier.lvRise(shown, 240),
                        onClick = { composerFocus.requestFocus() }
                    )
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().lvRise(shown, 300), horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicText("Instant Notes", style = LvType.title.copy(fontSize = 30.sp, lineHeight = 34.5.sp, color = Color(0xFF9A9A9A), textAlign = TextAlign.Center))
                        AskShimmerLine("From What You Watch", c.ink, LvType.title.copy(fontSize = 30.sp, lineHeight = 34.5.sp, color = c.ink, textAlign = TextAlign.Center))
                    }
                    // old #sex (p3Empty fills it): "Hi name" and four cards. margin 12px 4px 0; the hello is 22px serif, 38.5px line, 10px below; cards 2 x 2, gap 8, min-height 64
                    if (full) Column(Modifier.fillMaxWidth().lvRise(shown, 360).padding(start = 4.dp, end = 4.dp, top = 12.dp)) {
                        BasicText(
                            "Hi" + if (firstName.isNotEmpty()) " $firstName" else "",
                            style = LvType.body.copy(fontFamily = LvFonts.serif, fontWeight = FontWeight.Normal, fontSize = 22.sp, lineHeight = 38.5.sp, color = Color(0xFF7D7D7D))
                        )
                        Spacer(Modifier.height(10.dp))
                        emptyCards.chunked(2).forEachIndexed { r, row ->
                            if (r > 0) Spacer(Modifier.height(8.dp))
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { cd ->
                                    Column(
                                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 64.dp)
                                            .lvClick(onClick = cd.act).background(c.chip, RoundedCornerShape(16.dp)).padding(12.dp)
                                    ) {
                                        BasicText(cd.t, style = LvType.body.copy(fontSize = 13.5.sp, lineHeight = 18.2.sp, color = c.ink))
                                        BasicText(cd.s, style = LvType.small.copy(fontSize = 11.5.sp, lineHeight = 15.5.sp, color = c.grey), modifier = Modifier.padding(top = 3.dp))
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
            // chat list (the same code as before, it only gets its size from the caller now)
            val chatList: @Composable (Modifier) -> Unit = { mod ->
                val shownMsgs = msgs + llines.map { Chats.Msg(it.first, it.second) }
                LaunchedEffect(shownMsgs.size, llines.lastOrNull()?.second?.length ?: 0) { if (shownMsgs.isNotEmpty()) listState.animateScrollToItem(shownMsgs.size) }
                // v4.142: while the answer grows, stay at its end (about every 120 characters or when a new step comes, not on every piece)
                LaunchedEffect(busy) {
                    if (busy) snapshotFlow { (streamS.value?.answer?.length ?: 0) / 120 + (streamS.value?.steps?.size ?: 0) * 1000 }
                        .collect { listState.scrollToItem((listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)) }
                }
                LazyColumn(
                    state = listState,
                    modifier = mod.fillMaxWidth()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // the mask only cuts the text; what shows through is the sheet itself (peach glow on top), not a white band
                            val top = (12.dp.toPx() / size.height).coerceIn(0.01f, 0.2f)
                            val bot = (22.dp.toPx() / size.height).coerceIn(0.02f, 0.4f)
                            drawRect(
                                brush = Brush.verticalGradient(0f to Color.Transparent, top to Color.Black, (1f - bot) to Color.Black, 1f to Color.Transparent),
                                blendMode = BlendMode.DstIn
                            )
                        },
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shownMsgs.size, key = { it }) { i ->
                        val m = shownMsgs[i]
                        if (m.role == "u") {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Box(
                                        modifier = Modifier.widthIn(max = maxBub.dp)
                                            .background(c.ubub, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp))
                                            .border(1.dp, c.line, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp))
                                            .clickable(interactionSource = noRipple, indication = null) { selectedUserMessage = i }
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    ) {
                                        val imgRe = remember { Regex("(?m)^!\\[[^\\]]*]\\((.+?)\\)\\s*$") }
                                        val pics = remember(m.text) { imgRe.findAll(m.text).map { it.groupValues[1] }.toList() }
                                        val words = remember(m.text) { m.text.replace(imgRe, "").trim() }
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            pics.forEach { ref -> AskInlineImage(ref, square = true, onOpen = { viewer = it }) }
                                            if (words.isNotEmpty()) SelectionContainer { BasicText(words, style = LvType.body.copy(fontSize = 15.sp, lineHeight = 22.sp, color = c.ink)) }
                                        }
                                    }
                                    if (selectedUserMessage == i) {
                                        Row(
                                            Modifier.padding(top = 2.dp).clip(CircleShape).background(c.chip)
                                                .lvClick(onClick = {
                                                    val imgRe = Regex("(?m)^!\\[[^\\]]*]\\((.+?)\\)\\s*$")
                                                    val words = m.text.replace(imgRe, "").trim()
                                                    try {
                                                        val clipboard = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Message", words))
                                                        selectedUserMessage = null
                                                        toast(ctx, "Copied")
                                                    } catch (_: Exception) {
                                                        toast(ctx, "Could not copy message")
                                                    }
                                                })
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            androidx.compose.foundation.Canvas(Modifier.size(15.dp)) {
                                                val stroke = 1.5.dp.toPx()
                                                drawRoundRect(c.grey, topLeft = Offset(4.dp.toPx(), 4.dp.toPx()), size = androidx.compose.ui.geometry.Size(9.dp.toPx(), 9.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                                                drawRoundRect(c.grey, topLeft = Offset(1.dp.toPx(), 1.dp.toPx()), size = androidx.compose.ui.geometry.Size(9.dp.toPx(), 9.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                                            }
                                            BasicText("Copy", style = LvType.small.copy(fontSize = 12.sp, color = c.ink))
                                        }
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 2.dp)) {
                                Column {
                                    SelectionContainer {
                                        AskMarkdown(
                                            m.text,
                                            onRetry = if (i == shownMsgs.lastIndex && !busy && llines.isEmpty()) ({ retryLast() }) else null,
                                            onOpenImage = { viewer = it },
                                            onShowPhoto = { photo ->
                                                val result = ScreenExplain.drawBoard(ctx, JSONObject()
                                                    .put("title", photo.caption)
                                                    .put("kind", "photo")
                                                    .put("src", photo.url)
                                                    .put("caption", photo.caption)
                                                    .put("credit", photo.credit)
                                                    .put("keep", true))
                                                if (!result.optBoolean("ok")) toast(ctx, result.optString("error", "Could not open the image board."))
                                            },
                                            onAnnotatePhoto = { photo ->
                                                val result = ScreenExplain.lookAtImage(ctx, JSONObject()
                                                    .put("title", "Mark and ask about this image")
                                                    .put("image", photo.url)
                                                    .put("question", "Explain the part I mark in this image."))
                                                if (!result.optBoolean("ok")) toast(ctx, result.optString("error", "Could not open image marking."))
                                            }
                                        )
                                    }
                                    if (!m.text.contains(":::retry")) {
                                        val canReact = i < msgs.size
                                        AskActions(
                                            text = m.text,
                                            canRegen = i == shownMsgs.lastIndex && !busy && llines.isEmpty(),
                                            reaction = m.reaction,
                                            speaking = speakingMessage == m.text,
                                            canReact = canReact,
                                            onSpeak = { spokenText ->
                                                if (speakingMessage == m.text) stopSpeech()
                                                else {
                                                    stopSpeech()
                                                    speakingMessage = m.text
                                                    Speaker.speak(ctx, spokenText)
                                                }
                                            },
                                            onReact = { value ->
                                                if (canReact && chatId.isNotBlank()) {
                                                    Chats.setReaction(ctx, chatId, i, value)
                                                    msgs = Chats.msgs(ctx, chatId)
                                                }
                                            },
                                            onRegen = { regenLast() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (busy) item("thinking") { AskStreamBlock(streamS, busyKind) }
                    if (shownMsgs.isNotEmpty() && !busy && llines.isEmpty()) item("mistakes") {
                        BasicText("${Ai.NAME} is AI and can make mistakes.", style = LvType.small.copy(fontSize = 12.sp, color = c.grey.copy(alpha = 0.75f), textAlign = androidx.compose.ui.text.style.TextAlign.Center), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    }
                    item("space") { Spacer(Modifier.height(24.dp)) }
                }

            }
            // live call: the orb (with its turning ring) flies from the bottom to the middle and gets big, the chat hides behind it;
            // when the call ends it flies back down and the chat is there again (ChatGPT / Gemini style)
            val liveP = animateFloatAsState(if (liveUi) 1f else 0f, tween(600, easing = AskEase), label = "askLive")
            val orbShown by remember { derivedStateOf { liveP.value > 0.001f } }
            val liveStatus = if (liveErr) "Connection lost. Tap to reconnect" else if (lstate == "connecting") "" else if (lmuted) "Mic is off" else "Listening"
            val shotsP = animateFloatAsState(if (liveOn && shots.isNotEmpty()) 1f else 0f, tween(500, easing = AskEase), label = "askShots")
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - liveP.value }) {
                    if (full) {
                        if (!showChat) emptyBody() else chatList(Modifier.fillMaxSize())
                    } else {
                        Box(Modifier.fillMaxSize()) {
                            // old: while the chat runs the orb shrinks to .35, fades and its height goes to 0 (.35 - .5 s)
                            androidx.compose.animation.AnimatedVisibility(
                                visible = !showChat,
                                enter = fadeIn(tween(350)) + scaleIn(tween(500, easing = AskEase), initialScale = 0.35f) + expandVertically(tween(500, easing = AskEase)),
                                exit = fadeOut(tween(350)) + scaleOut(tween(500, easing = AskEase), targetScale = 0.35f) + shrinkVertically(tween(500, easing = AskEase))
                            ) { emptyBody() }
                            if (showChat) chatList(Modifier.fillMaxSize())
                        }
                    }
                }
                if (orbShown) AskLiveOrb(liveP, shotsP, { llevel }, liveStatus, liveErr, { startTalk() })
                if (orbShown && shots.isNotEmpty()) AskShotStack(shots, liveP)
            }

            if (camOn || scrOn) {
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                    if (camOn) AskCamPreview(onStop = { LiveTalk.cam.value = false })
                    if (scrOn) {
                        Row(
                            Modifier.background(c.bar, RoundedCornerShape(percent = 50)).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(8.dp).background(c.useless, CircleShape))
                            BasicText("Sharing your screen", style = LvType.small.copy(fontSize = 12.sp, color = c.ink))
                            Box(
                                Modifier.background(c.pill, RoundedCornerShape(percent = 50)).lvClick(onClick = { app.learnvault.LiveShareService.stop(ctx) }).padding(horizontal = 12.dp, vertical = 6.dp)
                            ) { BasicText("Stop", style = LvType.label.copy(fontSize = 12.sp, color = c.pillText)) }
                        }
                    }
                }
            }

            if (attachments.isNotEmpty()) AskAttachRow(
                attachments, attachmentNames,
                onRemove = { i -> attachments = attachments.filterIndexed { ix, _ -> ix != i }; attachmentNames = attachmentNames.filterIndexed { ix, _ -> ix != i } },
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            )

            // composer  (.tool: radius 30, bg --tool, 1px line, shadow 0 8 22 .07, padding 6)
            val toolShape = RoundedCornerShape(30.dp)
            val hasText = text.isNotBlank() || attachments.isNotEmpty()
            val pulse by animateFloatAsState(targetValue = if (liveOn) 1f + llevel.coerceIn(0f, 1f) * 0.45f else 1f, label = "orb")
            if (liveUi) AskLiveBar(
                text = text, onText = { text = it }, muted = lmuted,
                onMute = { stopSpeech(); LiveTalk.setMuted(!lmuted) }, onEnd = { LiveTalk.stop() }, onPlus = { plusMenu = true }, onSend = { sendLive() },
                modifier = Modifier.fillMaxWidth().lvRise(shown, 0).then(if (full) Modifier.navigationBarsPadding().imePadding().padding(top = 8.dp, bottom = 12.dp) else Modifier.imePadding().padding(top = 28.dp, bottom = 16.dp))
            ) else Row(
                modifier = Modifier.fillMaxWidth().lvRise(shown, 0).then(if (full) Modifier.navigationBarsPadding().imePadding().padding(top = 8.dp, bottom = 12.dp) else Modifier.imePadding().padding(top = 28.dp, bottom = 16.dp))
                    .shadow(8.dp, toolShape, ambientColor = Color(0x12000000), spotColor = Color(0x12000000))
                    .background(c.tool, toolShape).border(1.dp, c.line, toolShape).padding(7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
              if (dictOn) {
                AskRecBar(dict, onCancel = { dict.cancel(); dictOn = false }, onStop = { dict.stop(false) }, onSend = { dict.stop(true) })
              } else {
                if (!hasText || liveOn) {
                    val pill = RoundedCornerShape(percent = 50)
                    Row(
                        Modifier.height(48.dp).lvClick(onClick = { if (liveOn) LiveTalk.stop() else startTalk() })
                            .then(if (liveOn) Modifier.background(Brush.linearGradient(listOf(c.peachd, c.orange)), pill) else Modifier.background(c.chip, pill))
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
                    modifier = Modifier.weight(1f).focusRequester(composerFocus).heightIn(min = 44.dp, max = 190.dp).padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    textStyle = LvType.body.copy(fontSize = 15.sp, lineHeight = 22.sp, color = c.ink),
                    cursorBrush = SolidColor(c.orange),
                    maxLines = 8
                )
                AnimatedVisibility(
                    visible = hasText,
                    enter = scaleIn(tween(180), initialScale = 0.5f) + fadeIn(tween(180), initialAlpha = 0.3f),
                    exit = fadeOut(tween(100))
                ) {
                    Box(
                        Modifier.padding(2.dp).size(44.dp).lvClick(onClick = { send() })
                            .shadow(6.dp, CircleShape, ambientColor = Color(0x47F4533B), spotColor = Color(0x47F4533B))
                            .background(Brush.linearGradient(listOf(c.peachd, c.orange)), CircleShape),
                        contentAlignment = Alignment.Center
                    ) { LvIcon("a_send", size = 24.dp, tint = Color.White, contentDescription = "Send") }
                }
                if (!hasText || liveOn) {   // html .tool: the mic hides while you type, the send button takes its place
                    Box(Modifier.size(48.dp).lvClick(onClick = { stopSpeech(); if (liveOn) LiveTalk.setMuted(!lmuted) else startDict() }), contentAlignment = Alignment.Center) {
                        LvIcon(if (liveOn && lmuted) "a20_micslash" else "a20_mic", size = 24.dp, tint = if (liveOn && !lmuted) c.ink else c.grey, contentDescription = if (liveOn) (if (lmuted) "Unmute" else "Mute") else "Microphone")
                    }
                }
                Box(Modifier.size(48.dp).lvClick(onClick = { plusMenu = true }), contentAlignment = Alignment.Center) {
                    LvIcon("a20_plus", size = 24.dp, tint = c.grey, contentDescription = "Add photo, files, live camera, screen share")
                }
              }
            }
        }

        if (drawer) Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxSize().background(Color(0x61000000)).clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { drawer = false })
            Column(
                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.82f).widthIn(max = 330.dp)
                    .background(c.base).then(if (full) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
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

        if (plusMenu) Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = noRipple, indication = null) { plusMenu = false })
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).then(if (full) Modifier.navigationBarsPadding() else Modifier).padding(end = 12.dp, bottom = 84.dp).widthIn(min = 200.dp)
                    .graphicsLayer {
                        val v = plusP.value
                        alpha = v; translationY = -6.dp.toPx() * (1f - v); scaleY = 0.9f + 0.1f * v
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                    }
                    .shadow(20.dp, RoundedCornerShape(20.dp), ambientColor = Color(0x38000000), spotColor = Color(0x38000000))
                    .background(if (c.dark) Color(0xFF191714) else Color(0xFFFAF9F6), RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(6.dp)
                    .heightIn(max = (cfgW.screenHeightDp * 0.62f).dp).verticalScroll(rememberScrollState())
            ) {
                data class PItem(val icon: Int, val title: String, val sub: String, val act: () -> Unit)
                listOf(
                    PItem(R.drawable.cds_icon_camera, "Take a photo", "Open the camera and ask about it") { plusMenu = false; if (liveOn) openShotCam() else camera.launch(null) },
                    PItem(R.drawable.cds_icon_image, "Photos and files", "Gallery, PDF, Word, Excel, audio, video, text") { plusMenu = false; picker.launch(if (liveOn) "image/*" else "*/*") },
                    PItem(R.drawable.lv_ic_livecam, "Live camera", "Show Saathi what you see, live") { plusMenu = false; askShare("cam") },
                    PItem(R.drawable.lv_ic_livescreen, "Share screen", "Saathi sees your screen and guides you") { plusMenu = false; askShare("scr") },
                    PItem(R.drawable.cds_icon_shapes, "Connectors", "YouTube, Claude and more") { plusMenu = false; onPage("p5conn") },
                    PItem(R.drawable.cds_icon_tasks, "Tools", "Alarms, notes, quizzes and more") { plusMenu = false; onPage("p5tools") },
                    PItem(R.drawable.cds_icon_globe, "Web search", if (webOn) "On: Saathi can search and read pages" else "Off") { webOn = !webOn; plusMenu = false },
                    PItem(R.drawable.cds_icon_spinner, "Think longer", if (thinkOn) "On: slower, deeper answers" else "Off") { thinkOn = !thinkOn; plusMenu = false },
                    PItem(R.drawable.cds_icon_create, "Create image", if (Repo.state.value.plan == "pro") (if (imgMode) "On: your next message makes a picture" else "Describe it, Saathi draws it") else "Pro plan") { plusMenu = false; if (Repo.state.value.plan == "pro") imgMode = !imgMode else toast(ctx, "Making pictures is in the Pro plan") }
                ).forEach { it ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).lvClick(onClick = it.act).padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(painter = painterResource(id = it.icon), contentDescription = null, modifier = Modifier.size(20.dp), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(c.ink))
                        Column {
                            BasicText(it.title, style = LvType.body.copy(fontSize = 14.sp, color = c.ink))
                            BasicText(it.sub, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                        }
                    }
                }
            }
        }
        if (moreMenu) Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxSize().clickable(interactionSource = noRipple, indication = null) { moreMenu = false })
            Column(
                modifier = Modifier.align(Alignment.TopEnd).then(if (full) Modifier.statusBarsPadding() else Modifier).padding(end = 14.dp, top = 60.dp).widthIn(min = 200.dp)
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
        val vw = viewer
        if (vw != null) Dialog(onDismissRequest = { viewer = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            val model: Any = if (vw.startsWith("lv:")) java.io.File(java.io.File(ctx.filesDir, "lv_chat_img"), vw.removePrefix("lv:")) else vw
            Box(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource = noRipple, indication = null) { viewer = null }, contentAlignment = Alignment.Center) {
                coil.compose.AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp).size(44.dp).background(Color(0x66000000), CircleShape).lvClick(onClick = { viewer = null }), contentAlignment = Alignment.Center) {
                    LvIcon("x", size = 22.dp, tint = Color.White, contentDescription = "Close")
                }
            }
        }
        if (shotCam) Box(Modifier.matchParentSize().clickable(interactionSource = noRipple, indication = null) { }) {
            AskShotCamera(
                Modifier.align(Alignment.BottomCenter).then(if (full) Modifier.navigationBarsPadding() else Modifier).padding(12.dp).fillMaxWidth().fillMaxHeight(if (full) 0.62f else 0.80f),
                onShot = { j ->
                    shotCam = false
                    scope.launch {
                        val d = withContext(Dispatchers.Default) { askShotFrom(j) }
                        if (d != null) pushShots(listOf(d))
                    }
                },
                onBack = { shotCam = false }
            )
        }
    }
    if (!full) {
        val closeShape = RoundedCornerShape(percent = 50)
        Row(
            Modifier.lvRise(shown, 450).lvClick(onClick = { close() })
                .shadow(8.dp, closeShape, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000))
                .height(56.dp).background(c.pill, closeShape).padding(horizontal = 28.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LvIcon("x", size = 20.dp, tint = c.pillText)
            BasicText("Close", style = LvType.label.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = c.pillText))
        }
    }
    }
    }
    }
    if (showAdd) {
        AddLinkSheet(
            mode = "add", initial = null,
            onDismiss = { showAdd = false },
            onSettings = { showAdd = false; onTab("settings") },
            onAdded = { id -> showAdd = false; ScreenState.curId = id; onPage("item") },
            onOpen = { showAdd = false; onPage("item") }
        )
    }
}

/** One card of the empty chat (old .p3card). */
private class AskCard(val t: String, val s: String, val act: () -> Unit)

/** Live camera: a small rounded preview in the sheet. One JPEG about every second goes to the live talk (CameraFeed, LiveMedia.kt). */
@Composable
private fun AskCamPreview(onStop: () -> Unit) {
    val c = LvTheme.colors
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
            Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).background(c.pill, RoundedCornerShape(percent = 50)).lvClick(onClick = onStop).padding(horizontal = 14.dp, vertical = 6.dp)
        ) { BasicText("Stop", style = LvType.label.copy(fontSize = 12.sp, color = c.pillText)) }
    }
}

/** Small markdown for AI answers: headings, bullets, **bold**, `code`, ``` blocks (the old page renders full markdown; tables are not drawn yet). */
@Composable
private fun AskMarkdown(
    src: String,
    onRetry: (() -> Unit)? = null,
    onOpenImage: ((String) -> Unit)? = null,
    onShowPhoto: ((AskAgent.TopicImage) -> Unit)? = null,
    onAnnotatePhoto: ((AskAgent.TopicImage) -> Unit)? = null
) {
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
        var blk: String? = null
        val blkBuf = ArrayList<String>()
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
            val bk = blk
            if (bk != null) {
                if (line.trim() == ":::") {
                    when (bk) {
                        "steps" -> AskStepsCard(blkBuf.toList())
                        "src" -> AskSources(blkBuf.toList())
                        "photo" -> {
                            val data = blkBuf.firstOrNull().orEmpty().split('|', limit = 4)
                            if (data.size == 4 && AskAgent.isCommonsImageUrl(data[0])) {
                                AskPhotoCard(AskAgent.TopicImage(data[0], data[1], data[2], data[3]), onOpenImage, onShowPhoto, onAnnotatePhoto)
                            }
                        }
                    }
                    blk = null; blkBuf.clear()
                } else if (line.isNotBlank()) blkBuf.add(line.trim())
                continue
            }
            if (line.trim() == ":::retry") {   // v4.142: the answer broke off; the last message gets a button, older ones a quiet note
                if (onRetry != null) Box(Modifier.padding(top = 6.dp).background(c.pill, RoundedCornerShape(percent = 50)).lvClick(onClick = onRetry).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    BasicText("Not finished. Try again", style = LvType.label.copy(fontSize = 13.sp, color = c.pillText))
                } else BasicText("Not finished", style = base.copy(fontSize = 12.sp, color = c.grey))
                continue
            }
            if (line.startsWith(":::steps") || line.startsWith(":::src")) { blk = if (line.startsWith(":::steps")) "steps" else "src"; continue }
            if (line.trim() == ":::photo") { blk = "photo"; continue }
            val im = Regex("^!\\[[^\\]]*]\\((.+?)\\)\\s*$").find(line.trim())
            if (im != null) { AskInlineImage(im.groupValues[1], onOpen = onOpenImage); continue }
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

@Composable
private fun AskPhotoCard(
    photo: AskAgent.TopicImage,
    onOpen: ((String) -> Unit)?,
    onShow: ((AskAgent.TopicImage) -> Unit)?,
    onAnnotate: ((AskAgent.TopicImage) -> Unit)?
) {
    val c = LvTheme.colors
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        AskInlineImage(photo.url, onOpen = onOpen)
        if (photo.credit.isNotBlank()) BasicText(
            photo.credit,
            style = LvType.small.copy(fontSize = 11.sp, color = c.grey),
            modifier = Modifier.padding(start = 4.dp, top = 2.dp)
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onShow != null) {
                Box(Modifier.background(c.pill, RoundedCornerShape(percent = 50)).lvClick { onShow(photo) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)) {
                    BasicText("Show image on screen", style = LvType.label.copy(fontSize = 12.sp, color = c.pillText))
                }
            }
            if (onAnnotate != null) {
                Box(Modifier.background(c.bar, RoundedCornerShape(percent = 50)).lvClick { onAnnotate(photo) }
                    .padding(horizontal = 12.dp, vertical = 7.dp)) {
                    BasicText("Mark and ask", style = LvType.label.copy(fontSize = 12.sp, color = c.ink))
                }
            }
            if (photo.source.startsWith("https://commons.wikimedia.org/")) {
                val cx = LocalContext.current
                BasicText("Source", style = LvType.small.copy(fontSize = 12.sp, color = c.orange),
                    modifier = Modifier.lvClick {
                        try { cx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(photo.source))) } catch (_: Throwable) { }
                    })
            }
        }
    }
}


// ---------------------------------------------------------------------------------------------------------------------
// The popup of the old page (#sheet): easing, "rise/popin" entrance, orb, shimmering heading, card background.
// ---------------------------------------------------------------------------------------------------------------------

/** cubic-bezier(.2,.8,.2,1), the curve the old page uses for the sheet, rise and popin. */
private val AskEase = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** @keyframes rise (from translateY(16px), opacity 0) and popin (from scale .9 + translateY(8px)): .5 s, hidden until [delayMs]. Read in the graphics layer, so no recomposition per frame. */
@Composable
private fun Modifier.lvRise(shown: Boolean, delayMs: Int, dy: Dp = 16.dp, from: Float = 1f): Modifier {
    val p = animateFloatAsState(if (shown) 1f else 0f, tween(500, delayMillis = delayMs, easing = AskEase), label = "rise")
    return this.graphicsLayer {
        val v = p.value
        alpha = v
        translationY = (1f - v) * dy.toPx()
        val sc = from + (1f - from) * v
        scaleX = sc; scaleY = sc
    }
}

/** .orb: 150px box. Pulsing peach disk (::before, 1.8 s), a turning orange ring (::after, 7 s), the icon floating (aifloat, 4 s) and an orange drop shadow. */
@Composable
private fun AskOrb(modifier: Modifier = Modifier, live: Boolean = false, onClick: (() -> Unit)? = null) {
    val c = LvTheme.colors
    // empty chat (live = false): the original colours, untouched. Live call (live = true): only the app palette (LvColors), alpha applied separately.
    val glowC = if (live) c.orange.copy(alpha = 0.40f) else Color(0x66E7772D)
    val diskIn = if (live) c.peachd else Color(0xFFFFA08A)
    val diskOut = if (live) c.peach else Color(0xFFFFD6C6)
    val ringA = if (live) c.orange.copy(alpha = 0f) else Color(0x00FF7A1A)
    val ringB = if (live) c.orange.copy(alpha = 0.55f) else Color(0x8CFF7A1A)
    val ringC = if (live) c.peachd.copy(alpha = 0f) else Color(0x00FFA078)
    val ringD = if (live) c.peachd.copy(alpha = 0.45f) else Color(0x73FFC896)
    val markGlow = if (live) c.orange.copy(alpha = 0.33f) else Color(0x55FF9646)
    val t = rememberInfiniteTransition(label = "askOrb")
    val pulse = t.animateFloat(0.9f, 1.08f, infiniteRepeatable(tween(1800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    val spin = t.animateFloat(0f, 360f, infiniteRepeatable(tween(7000, easing = LinearEasing)), label = "spin")
    val flt = t.animateFloat(0f, 1f, infiniteRepeatable(tween(2000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float")
    Box(modifier.size(150.dp).then(if (onClick != null) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick) else Modifier), contentAlignment = Alignment.Center) {
        // filter: drop-shadow(0 8px 22px rgba(231,119,45,.4))
        Box(Modifier.size(124.dp).offset(y = 8.dp).drawBehind {
            drawCircle(Brush.radialGradient(listOf(glowC, Color.Transparent), center = center, radius = size.minDimension / 2f))
        })
        // .orb::before  radial-gradient(circle,#FFA08A,#FFD6C6 60%,transparent 72%) on a 128px box (farthest-corner = r * 1.4142)
        Box(Modifier.size(128.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }.drawBehind {
            val r = size.width / 2f
            drawCircle(
                Brush.radialGradient(0f to diskIn, 0.60f to diskOut, 0.72f to Color.Transparent, center = center, radius = r * 1.4142f),
                radius = r
            )
        })
        // .orb::after  conic-gradient ring, 132px, masked to a thin ring, turning
        Canvas(Modifier.size(132.dp)) {
            rotate(spin.value - 90f) {
                drawCircle(
                    Brush.sweepGradient(
                        0f to ringA, 0.2f to ringB, 0.4f to ringC, 0.7f to ringD, 1f to ringA,
                        center = center
                    ),
                    radius = 58.dp.toPx(), style = Stroke(width = 5.dp.toPx())
                )
            }
        }
        // .omark: drop-shadow(0 0 12px rgba(255,150,70,.6))
        Box(Modifier.size(104.dp).drawBehind {
            drawCircle(Brush.radialGradient(listOf(markGlow, Color.Transparent), center = center, radius = size.minDimension / 2f))
        })
        Image(
            painter = painterResource(id = R.drawable.ai_assistant_icon), contentDescription = null,
            modifier = Modifier.size(92.dp).graphicsLayer { translationY = -4.dp.toPx() * flt.value; rotationZ = 3f * flt.value }
        )
    }
}

/** "#sheet .hd>div:last-child": ink with an orange (#F28A34) highlight that runs across it, 6 s linear (background-size 200%). */
@Composable
private fun AskShimmerLine(text: String, ink: Color, style: androidx.compose.ui.text.TextStyle) {
    val t = rememberInfiniteTransition(label = "askInk")
    val p = t.animateFloat(0f, 2f, infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "inkflow")
    Box(
        Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            val w = size.width
            val sx = -w * p.value
            drawRect(
                Brush.linearGradient(
                    0f to ink, 0.35f to ink, 0.5f to Color(0xFFF28A34), 0.65f to ink, 1f to ink,
                    start = Offset(sx, 0f), end = Offset(sx + 2f * w, 0f), tileMode = TileMode.Repeated
                ),
                blendMode = BlendMode.SrcIn
            )
        },
        contentAlignment = Alignment.Center
    ) { BasicText(text, style = style) }
}

/** .sheetcard: white (#1A1815 in the dark) + radial-gradient(120% 60% at 50% -10%, peach .34) + radial-gradient(70% 40% at 105% 105%, blue .22) + a 4px white inner line at the bottom (light only). */
private fun Modifier.askCardGlow(dark: Boolean, full: Boolean = false): Modifier = drawBehind {
    drawRect(if (dark) Color(0xFF1A1815) else Color.White)
    val w = size.width
    val h = size.height
    fun glow(cx: Float, cy: Float, rx: Float, ry: Float, stop: Float, col: Color) {
        val r = rx * stop
        val c0 = Offset(cx, cy)
        scale(1f, ry / rx, c0) {
            drawRect(
                Brush.radialGradient(listOf(col, col.copy(alpha = 0f)), center = c0, radius = r),
                topLeft = Offset(cx - r, cy - r), size = Size(2f * r, 2f * r)
            )
        }
    }
    if (full) {   // #sheet.full .sheetcard: radial-gradient(120% 34% at 50% -6%, peach .34 -> 0 at 64%), radial-gradient(70% 26% at 105% 105%, blue .22 -> 0 at 70%)
        glow(w * 0.5f, -h * 0.06f, w * 1.2f, h * 0.34f, 0.64f, Color(0x57FFB078))
        glow(w * 1.05f, h * 1.05f, w * 0.70f, h * 0.26f, 0.70f, Color(0x388CBEFF))
    } else {
        glow(w * 0.5f, -h * 0.10f, w * 1.2f, h * 0.60f, 0.62f, Color(0x57FFB078))
        glow(w * 1.05f, h * 1.05f, w * 0.70f, h * 0.40f, 0.70f, Color(0x388CBEFF))
    }
    if (!dark && !full) drawRect(Color(0x80FFFFFF), topLeft = Offset(0f, h - 4.dp.toPx()), size = Size(w, 4.dp.toPx()))
}

/** The flying orb of a live call. [prog] 0 = small, parked at the bottom, 1 = big in the middle. Scale and position are applied in the graphics layer, so nothing recomposes per frame. */
@Composable
private fun BoxScope.AskLiveOrb(prog: State<Float>, park: State<Float>, level: () -> Float, status: String, error: Boolean, onRetry: () -> Unit) {
    val c = LvTheme.colors
    BoxWithConstraints(Modifier.matchParentSize()) {
        val hPx = with(LocalDensity.current) { maxHeight.toPx() }
        val parkPx = with(LocalDensity.current) { 45.dp.toPx() }
        Box(
            Modifier.align(Alignment.Center).graphicsLayer {
                val p = prog.value * (1f - park.value)
                val sc = (0.45f + 0.12f * park.value + 1.15f * p) * (1f + level().coerceIn(0f, 1f) * 0.10f)
                scaleX = sc; scaleY = sc
                translationY = (hPx / 2f - parkPx) * (1f - p)
                alpha = (prog.value * 3f).coerceIn(0f, 1f) * (if (error) 0.6f else 1f)
            }.then(if (error) Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onRetry() } else Modifier)
        ) {
            AskOrb(live = true)
            if (error) Box(Modifier.size(150.dp).border(3.dp, c.useless.copy(alpha = 0.85f), CircleShape))
        }
        BasicText(
            status,
            style = LvType.small.copy(fontSize = 13.sp, color = if (error) c.useless else c.grey),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).graphicsLayer { alpha = prog.value * (if (error) 1f else (1f - park.value)) }
        )
    }
}

/** Composer while a live call runs: [ + message ] [ mute ] [ end ], like the ChatGPT live bar. */
@Composable
private fun AskLiveBar(
    text: String, onText: (String) -> Unit, muted: Boolean,
    onMute: () -> Unit, onEnd: () -> Unit, onPlus: () -> Unit, onSend: () -> Unit, modifier: Modifier
) {
    val c = LvTheme.colors
    val pill = RoundedCornerShape(percent = 50)
    val sh = Color(0x12000000)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.weight(1f).height(52.dp).shadow(6.dp, pill, ambientColor = sh, spotColor = sh).background(c.tool, pill).border(1.dp, c.line, pill),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(52.dp).lvClick(onClick = onPlus), contentAlignment = Alignment.Center) {
                LvIcon("a20_plus", size = 26.dp, tint = c.ink, contentDescription = "Add photo, files, live camera, screen share")
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (text.isEmpty()) BasicText("Ask Saathi", style = LvType.body.copy(fontSize = 15.sp, color = c.grey), maxLines = 1)
                BasicTextField(
                    value = text, onValueChange = onText, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    textStyle = LvType.body.copy(fontSize = 15.sp, color = c.ink), cursorBrush = SolidColor(c.orange)
                )
            }
            if (text.isNotBlank()) Box(
                Modifier.padding(end = 6.dp).size(40.dp).lvClick(onClick = onSend)
                    .background(Brush.linearGradient(listOf(c.peachd, c.orange)), CircleShape),
                contentAlignment = Alignment.Center
            ) { LvIcon("a_send", size = 22.dp, tint = Color.White, contentDescription = "Send") }
        }
        Box(
            Modifier.size(52.dp).shadow(6.dp, CircleShape, ambientColor = sh, spotColor = sh).background(c.tool, CircleShape).border(1.dp, c.line, CircleShape).lvClick(onClick = onMute),
            contentAlignment = Alignment.Center
        ) { LvIcon(if (muted) "a20_micslash" else "a20_mic", size = 24.dp, tint = c.ink, contentDescription = if (muted) "Unmute" else "Mute") }
        Box(
            Modifier.size(52.dp).background(c.pill, CircleShape).lvClick(onClick = onEnd),
            contentAlignment = Alignment.Center
        ) { LvIcon("x", size = 22.dp, tint = c.pillText, contentDescription = "End") }
    }
}


/** A picture sent in a live talk: [jpeg] goes to Gemini, [bmp] is what the card shows. */
private class AskShotData(val jpeg: ByteArray, val bmp: android.graphics.Bitmap)
private class AskShot(val id: Int, val bmp: ImageBitmap)

/** Upright, at most 1024 px, JPEG 80. Works for a gallery file (EXIF turned) and for a shutter frame. */
private fun askShotFrom(bytes: ByteArray): AskShotData? {
    return try {
        val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) return null
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= 1024) sample *= 2
        val o2 = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2) ?: return null
        val rot = try {
            when (android.media.ExifInterface(java.io.ByteArrayInputStream(bytes)).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
        } catch (_: Throwable) { 0f }
        if (rot != 0f) {
            val m = android.graphics.Matrix().apply { postRotate(rot) }
            bmp = android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val k = 1024f / maxOf(bmp.width, bmp.height)
        if (k < 1f) bmp = android.graphics.Bitmap.createScaledBitmap(bmp, (bmp.width * k).toInt(), (bmp.height * k).toInt(), true)
        val bos = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, bos)
        AskShotData(bos.toByteArray(), bmp)
    } catch (_: Throwable) { null }
}

private fun askLerp(a: FloatArray, d: Float): Float {
    val i = d.toInt().coerceIn(0, a.size - 2)
    val f = (d - i).coerceIn(0f, 1f)
    return a[i] + (a[i + 1] - a[i]) * f
}

/** The pictures sent during a live talk: a pile of tilted cards in the middle (newest on top, a little straighter), like the ChatGPT live screen. */
@Composable
private fun BoxScope.AskShotStack(shots: List<AskShot>, prog: State<Float>) {
    BoxWithConstraints(Modifier.matchParentSize().graphicsLayer { alpha = prog.value }) {
        val ch = minOf(maxOf(maxHeight - 120.dp, 110.dp), 250.dp)
        val cw = ch * 0.75f
        Box(Modifier.align(Alignment.Center).offset(y = (-34).dp).size(cw + 60.dp, ch + 30.dp), contentAlignment = Alignment.Center) {
            val n = shots.size
            shots.forEachIndexed { i, sh -> key(sh.id) { AskShotCard(sh, n - 1 - i, cw, ch) } }
        }
    }
}

@Composable
private fun AskShotCard(sh: AskShot, depth: Int, cw: Dp, ch: Dp) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(520, easing = AskEase)) }
    val d = animateFloatAsState(depth.coerceAtMost(4).toFloat(), tween(420, easing = AskEase), label = "shotDepth")
    val xs = remember { floatArrayOf(0f, 14f, 26f, 34f, 40f) }
    val ys = remember { floatArrayOf(0f, -8f, -14f, -18f, -20f) }
    val rs = remember { floatArrayOf(-3f, 5f, 9f, 12f, 14f) }
    Image(
        bitmap = sh.bmp, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = Modifier.size(cw, ch).graphicsLayer {
            val e = enter.value
            val dd = d.value
            translationX = askLerp(xs, dd).dp.toPx()
            translationY = askLerp(ys, dd).dp.toPx() + (1f - e) * 260.dp.toPx()   // a new picture flies up from the bottom
            rotationZ = askLerp(rs, dd) + (1f - e) * -18f
            val sc = (1f - 0.03f * dd) * (0.55f + 0.45f * e)
            scaleX = sc; scaleY = sc
            alpha = (e * 2f).coerceIn(0f, 1f) * (if (dd > 3.5f) (4.5f - dd).coerceIn(0f, 1f) else 1f)
            shadowElevation = 14.dp.toPx()
            shape = RoundedCornerShape(22.dp)
            clip = true
        }
    )
}

/** Camera card for a live talk (ChatGPT style): rises from the bottom, back button left, round shutter in the middle, flip on the right. */
@Composable
private fun AskShotCamera(modifier: Modifier, onShot: (ByteArray) -> Unit, onBack: () -> Unit) {
    val holder = remember { arrayOfNulls<app.learnvault.CameraFeed>(1) }
    val main = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val cx = LocalContext.current
    DisposableEffect(Unit) { onDispose { try { holder[0]?.stop() } catch (_: Throwable) { }; holder[0] = null } }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(380, easing = AskEase)) }
    val shape = RoundedCornerShape(32.dp)
    Box(
        modifier.graphicsLayer { translationY = (1f - rise.value) * size.height * 0.6f; alpha = rise.value.coerceIn(0f, 1f) }
            .shadow(16.dp, shape, ambientColor = Color(0x59000000), spotColor = Color(0x59000000))
            .clip(shape).background(Color.Black)
    ) {
        androidx.compose.ui.viewinterop.AndroidView(
            factory = { c ->
                val tv = android.view.TextureView(c)
                val f = app.learnvault.CameraFeed(c, tv, { }, { m -> main.post { toast(c, m); onBack() } })
                holder[0] = f
                f.start()
                tv
            },
            modifier = Modifier.fillMaxSize()
        )
        Box(
            Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 22.dp).size(52.dp).background(Color(0x73000000), CircleShape).lvClick(onClick = onBack),
            contentAlignment = Alignment.Center
        ) { LvIcon("back", size = 24.dp, tint = Color.White, contentDescription = "Back") }
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp).size(76.dp).background(Color(0xCC1E1E1E), CircleShape).padding(6.dp)
                .lvClick(onClick = {
                    val j = try { holder[0]?.still() } catch (_: Throwable) { null }
                    if (j == null) toast(cx, "One moment, the camera is starting") else onShot(j)
                })
                .background(Color.White, CircleShape)
        )
        Box(
            Modifier.align(Alignment.BottomEnd).padding(end = 18.dp, bottom = 22.dp).size(52.dp).background(Color(0x73000000), CircleShape)
                .lvClick(onClick = { try { holder[0]?.flip() } catch (_: Throwable) { } }),
            contentAlignment = Alignment.Center
        ) { LvIcon("dots", size = 22.dp, tint = Color.White, contentDescription = "Flip camera") }
    }
}


/** v4.142: the answer while it is being made: the steps so far (thought, searches, pages), then the growing words; before any word, the dot with the real event. */
@Composable
private fun AskStreamBlock(prog: State<AskAgent.Progress?>, kind: String) {
    val p = prog.value
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (p != null && p.steps.isNotEmpty()) AskStepsCard(p.steps)
        if (p != null && p.answer.isNotBlank()) Box(Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 4.dp, bottom = 2.dp)) { AskMarkdown(p.answer) }
        else AskThinking(kind, p?.label.orEmpty())
    }
}

/** Show real agent events when available; otherwise use a neutral status, never a guessed search/thinking step. */
@Composable
private fun AskThinking(kind: String, liveLabel: String = "") {
    val c = LvTheme.colors
    val fallback = when (kind) {
        "img" -> "Creating your picture…"
        "deep" -> "Preparing a detailed answer…"
        else -> "Generating an answer…"
    }
    val t = rememberInfiniteTransition(label = "askThink")
    val b = t.animateFloat(0f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "dot")
    Row(Modifier.padding(start = 2.dp, top = 6.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            Modifier.size(12.dp).graphicsLayer { val v = 0.7f + 0.45f * b.value; scaleX = v; scaleY = v; alpha = 0.55f + 0.45f * b.value }
                .background(Color(0xFFFF7A1A), CircleShape)
        )
        BasicText(liveLabel.ifBlank { fallback }, style = LvType.body.copy(fontSize = 14.5.sp, color = c.grey), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** ":::steps": what Saathi thought and did. One line when closed, the steps when tapped. */
@Composable
private fun AskStepsCard(lines: List<String>) {
    val c = LvTheme.colors
    var open by remember { mutableStateOf(false) }
    val searched = lines.count { it.startsWith("Searched") }
    val head = if (searched > 0) "Thought and searched the web" else "Thought it through"
    Column(
        Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(16.dp)).background(c.bar).lvClick(onClick = { open = !open }).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(Color(0xFFFF7A1A), CircleShape))
            BasicText(head, style = LvType.label.copy(fontSize = 13.sp, color = c.ink), modifier = Modifier.weight(1f))
            BasicText(if (open) "Hide" else "${lines.size} steps", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
        }
        if (open) lines.forEach { l ->
            BasicText(l, style = LvType.small.copy(fontSize = 12.5.sp, lineHeight = 18.sp, color = c.grey))
        }
    }
}

/** ":::src": the pages the answer used, as small tappable chips (the page opens in the browser). */
@Composable
private fun AskSources(items: List<String>) {
    val c = LvTheme.colors
    val cx = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText("Sources", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
        items.take(5).forEach { row ->
            val title = row.substringBefore('|').ifBlank { "Page" }
            val url = row.substringAfter('|', "")
            if (url.startsWith("https://")) Row(
                Modifier.clip(RoundedCornerShape(percent = 50)).background(c.bar)
                    .lvClick(onClick = { try { cx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) { } })
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) { BasicText(title, style = LvType.small.copy(fontSize = 12.5.sp, color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** A picture inside an answer: "lv:name" is a picture Saathi made (private folder), anything else is a web address. */
@Composable
private fun AskInlineImage(ref: String, square: Boolean = false, onOpen: ((String) -> Unit)? = null) {
    val cx = LocalContext.current
    val model: Any = if (ref.startsWith("lv:")) java.io.File(java.io.File(cx.filesDir, "lv_chat_img"), ref.removePrefix("lv:")) else ref
    // a picture always sits in a 1:1 square in the bubble; a tap opens it full size
    coil.compose.AsyncImage(
        model = model, contentDescription = null, contentScale = ContentScale.Crop,
        modifier = (if (square) Modifier.size(200.dp) else Modifier.fillMaxWidth().heightIn(max = 340.dp).padding(vertical = 4.dp))
            .clip(RoundedCornerShape(18.dp)).then(if (onOpen != null) Modifier.clickable { onOpen(ref) } else Modifier)
    )
}


/** The pictures and files waiting to be sent: small squares with a little x (ChatGPT / Claude style). */
@Composable
private fun AskAttachRow(files: List<Pair<String, String>>, names: List<String>, onRemove: (Int) -> Unit, modifier: Modifier = Modifier) {
    val c = LvTheme.colors
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        files.forEachIndexed { i, f ->
            Box(Modifier.size(72.dp)) {
                val isImg = f.first.startsWith("image/")
                val bmp by produceState<ImageBitmap?>(null, f.second) {
                    value = if (!isImg) null else withContext(Dispatchers.IO) {
                        try {
                            val b = Base64.decode(f.second, Base64.NO_WRAP)
                            val o = android.graphics.BitmapFactory.Options().apply { inSampleSize = 6 }
                            android.graphics.BitmapFactory.decodeByteArray(b, 0, b.size, o)?.asImageBitmap()
                        } catch (_: Throwable) { null }
                    }
                }
                Box(Modifier.padding(top = 8.dp, end = 8.dp).fillMaxSize().clip(RoundedCornerShape(14.dp)).background(c.bar), contentAlignment = Alignment.Center) {
                    val bm = bmp
                    if (bm != null) Image(bitmap = bm, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else BasicText(names.getOrNull(i) ?: "File", style = LvType.small.copy(fontSize = 10.sp, color = c.grey), maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(6.dp))
                }
                Box(
                    Modifier.align(Alignment.TopEnd).size(22.dp).background(Color(0xFF111111), CircleShape).lvClick(onClick = { onRemove(i) }),
                    contentAlignment = Alignment.Center
                ) { LvIcon("x", size = 12.dp, tint = Color.White, contentDescription = "Remove") }
            }
        }
    }
}

/** html #recbar: cancel, waveform, stop, send (while the mic types for you). */
@Composable
private fun RowScope.AskRecBar(d: AskDictation, onCancel: () -> Unit, onStop: () -> Unit, onSend: () -> Unit) {
    val c = LvTheme.colors
    Box(Modifier.size(42.dp).lvClick(onClick = onCancel).background(c.bar, CircleShape), contentAlignment = Alignment.Center) {
        LvIcon("x", size = 20.dp, tint = c.ink, contentDescription = "Cancel")
    }
    androidx.compose.foundation.Canvas(Modifier.weight(1f).height(32.dp).padding(horizontal = 6.dp)) {
        val tick = d.tick   // read here so the bars redraw
        val n = d.bars.size
        val step = size.width / n
        for (i in 0 until n) {
            val h = 3.dp.value * density + d.bars[i] * 26.dp.value * density
            val x = step * i + step / 2f
            drawLine(c.ink.copy(alpha = 0.8f), Offset(x, size.height / 2f - h / 2f), Offset(x, size.height / 2f + h / 2f), strokeWidth = 3.dp.value * density, cap = StrokeCap.Round)
        }
    }
    Box(Modifier.size(42.dp).lvClick(onClick = onStop).background(c.bar, CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(14.dp).background(c.ink, RoundedCornerShape(3.dp)))
    }
    Box(Modifier.padding(start = 8.dp).size(42.dp).lvClick(onClick = onSend).background(Brush.linearGradient(listOf(c.peachd, c.orange)), CircleShape), contentAlignment = Alignment.Center) {
        LvIcon("a_send", size = 22.dp, tint = Color.White, contentDescription = "Send")
    }
}

/** Under an answer: copy, speak, rate, and three dots (share, regenerate). */
@Composable
private fun AskActions(
    text: String,
    canRegen: Boolean,
    reaction: Int,
    speaking: Boolean,
    canReact: Boolean,
    onSpeak: (String) -> Unit,
    onReact: (Int) -> Unit,
    onRegen: () -> Unit
) {
    val c = LvTheme.colors
    val cx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val clean = remember(text) { AskAgent.forModel(text).replace(Regex("(?m)^\\[a picture was shown]$"), "").trim() }
    LaunchedEffect(copied) { if (copied) { delay(1400); copied = false } }
    Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).lvClick(onClick = {
                try {
                    val cm = cx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Saathi", clean)); copied = true
                } catch (_: Exception) { toast(cx, "Could not copy reply") }
            }),
            contentAlignment = Alignment.Center
        ) {
            if (copied) LvIcon("check", size = 18.dp, tint = c.grey, contentDescription = "Copied")
            else androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                val sw = 1.7.dp.toPx()
                drawRoundRect(c.grey, topLeft = Offset(5.dp.toPx(), 5.dp.toPx()), size = androidx.compose.ui.geometry.Size(11.dp.toPx(), 11.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                drawRoundRect(c.grey, topLeft = Offset(1.5.dp.toPx(), 1.5.dp.toPx()), size = androidx.compose.ui.geometry.Size(11.dp.toPx(), 11.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
            }
        }
        Box(Modifier.size(40.dp).lvClick(onClick = { onSpeak(clean) }), contentAlignment = Alignment.Center) {
            LvIcon("speaker", size = 19.dp, tint = if (speaking) c.orange else c.grey, contentDescription = if (speaking) "Stop speaking" else "Read reply aloud")
        }
        if (canReact) {
            Box(Modifier.size(36.dp).lvClick(onClick = { onReact(if (reaction == 1) 0 else 1) }), contentAlignment = Alignment.Center) {
                LvIcon("thumb_up", size = 17.dp, tint = if (reaction == 1) c.orange else c.grey, contentDescription = "Like reply")
            }
            Box(Modifier.size(36.dp).lvClick(onClick = { onReact(if (reaction == -1) 0 else -1) }), contentAlignment = Alignment.Center) {
                LvIcon("thumb_down", size = 17.dp, tint = if (reaction == -1) c.orange else c.grey, contentDescription = "Dislike reply")
            }
        }
        Box {
            Box(Modifier.size(40.dp).lvClick(onClick = { menu = true }), contentAlignment = Alignment.Center) {
                LvIcon("dots", size = 20.dp, tint = c.grey, contentDescription = "More")
            }
            if (menu) Popup(alignment = Alignment.TopStart, offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 42.dp.roundToPx() }), onDismissRequest = { menu = false }, properties = PopupProperties(focusable = true)) {
                Column(
                    Modifier.shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x38000000), spotColor = Color(0x38000000))
                        .background(if (c.dark) Color(0xFF191714) else Color(0xFFFAF9F6), RoundedCornerShape(18.dp)).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(6.dp)
                ) {
                    Row(
                        Modifier.widthIn(min = 170.dp).lvClick(onClick = {
                            menu = false
                            try {
                                cx.startActivity(android.content.Intent.createChooser(
                                    android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, clean),
                                    "Share").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                            } catch (_: Throwable) { }
                        }).padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LvIcon("share", size = 19.dp, tint = c.ink, contentDescription = null)
                        BasicText("Share", style = LvType.body.copy(fontSize = 15.sp, color = c.ink))
                    }
                    if (canRegen) Row(
                        Modifier.widthIn(min = 170.dp).lvClick(onClick = { menu = false; onRegen() }).padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LvIcon("spark", size = 19.dp, tint = c.ink, contentDescription = null)
                        BasicText("Regenerate", style = LvType.body.copy(fontSize = 15.sp, color = c.ink))
                    }
                }
            }
        }
    }
}
