package app.learnvault.ui.screens

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import app.learnvault.data.CommunityApi
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.openUrl
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * Community tab, part 1 (feed): the native version of community2.js "feed" view, talking to the real worker through CommunityApi.
 * Done here: sign-in card, filter picker (All, Following, Discussions ...), day strip, new post (discussion, question, poll, showcase, quiz),
 * like, save, comments (add / delete), poll vote, edit own post, delete own post, report post, block user, share, play a quiz.
 * Part 2 (not here yet): communities list and header, profiles and follow, notifications, messages, file attach.
 * Part 3: projects, champions, tools, trophy room.
 */

private val KIND_LABEL: List<Pair<String, String>> = listOf(
    "discussion" to "Discussion", "question" to "Question", "poll" to "Poll", "showcase" to "Showcase", "quiz" to "Quiz"
)
private val FILTERS: List<Pair<String, String>> = listOf(
    "all" to "All", "following" to "Following", "discussion" to "Discussions", "question" to "Questions", "poll" to "Polls",
    "showcase" to "Showcase", "joined" to "My communities", "saved" to "Saved", "mine" to "My posts"
)
private val AV_COLORS: List<Pair<Long, Long>> = listOf(
    0xFFFFB27AL to 0xFFFF7A1AL, 0xFF9CCBFFL to 0xFF4F9DE8L, 0xFFB8E3C8L to 0xFF2E9E5BL, 0xFFF6C1D3L to 0xFFD66A92L, 0xFFE3D3F7L to 0xFF8F6BD1L
)

/** Keeps the last feed in memory so coming back to the tab shows posts at once and refreshes in the background. */
private object CommunityCache {
    var posts: List<JSONObject> = emptyList()
    var comms: List<JSONObject> = emptyList()
    var wait: Int = 0
}

private val FILE_MIME: Set<String> = setOf("image/jpeg", "image/png", "image/webp", "application/pdf", "text/plain", "text/markdown", "text/csv", "application/json")

private fun guessMime(ctx: Context, u: android.net.Uri, name: String): String {
    val m = (ctx.contentResolver.getType(u) ?: "").lowercase()
    if (m in FILE_MIME) return m
    return when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"; "pdf" -> "application/pdf"
        "txt" -> "text/plain"; "md" -> "text/markdown"; "csv" -> "text/csv"; "json" -> "application/json"
        else -> ""
    }
}

private fun fileSize(n: Int): String = if (n > 1048576) String.format(Locale.US, "%.1f MB", n / 1048576.0) else Math.max(1, Math.round(n / 1024.0)).toString() + " KB"

private fun findActivity(ctx: Context): Activity? {
    var c: Context? = ctx
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** ago(t) of community2.js */
internal fun ago(t: Long): String {
    val d = (System.currentTimeMillis() - t) / 1000L
    return when {
        d < 60 -> "now"
        d < 3600 -> (d / 60).toString() + "m"
        d < 86400 -> (d / 3600).toString() + "h"
        else -> (d / 86400).toString() + "d"
    }
}

private fun dayDiff(t: Long): Int {
    val a = Calendar.getInstance(); a.timeInMillis = t
    a.set(Calendar.HOUR_OF_DAY, 0); a.set(Calendar.MINUTE, 0); a.set(Calendar.SECOND, 0); a.set(Calendar.MILLISECOND, 0)
    val n = Calendar.getInstance()
    n.set(Calendar.HOUR_OF_DAY, 0); n.set(Calendar.MINUTE, 0); n.set(Calendar.SECOND, 0); n.set(Calendar.MILLISECOND, 0)
    return Math.round((n.timeInMillis - a.timeInMillis) / 864e5).toInt()
}

private fun dayOptions(): List<Pair<String, String>> {
    val o = ArrayList<Pair<String, String>>()
    o.add("all" to "All"); o.add("0" to "Today"); o.add("1" to "Yesterday")
    val f = SimpleDateFormat("d MMM", Locale.US)
    for (i in 2..6) o.add(i.toString() to f.format(Date(System.currentTimeMillis() - i * 86_400_000L)))
    return o
}

private fun copyOf(p: JSONObject): JSONObject = JSONObject(p.toString())

private fun errorText(code: String, fallback: String): String = when (code) {
    "not_member" -> "Join this community first"
    "daily_limit" -> "Daily limit reached"
    "file_too_big" -> "File is too big (max 700 KB)"
    "bad_file_type" -> "This file type is not allowed"
    "file_not_set_up" -> "The server is not ready for files yet. Try without the file"
    else -> fallback
}

@Composable
fun CommunityScreen(onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Repo.state.collectAsState()

    var hasSession by remember { mutableStateOf(CommunityApi.hasSession(ctx)) }
    val signed: Boolean = state.auth && hasSession
    val myUid: String = remember(hasSession) { CommunityApi.myUid(ctx) }

    var filter by remember { mutableStateOf("all") }
    var day by remember { mutableStateOf("all") }
    var posts by remember { mutableStateOf<List<JSONObject>>(CommunityCache.posts) }
    var loaded by remember { mutableStateOf(CommunityCache.posts.isNotEmpty()) }
    var loadFailed by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }

    var showFilter by remember { mutableStateOf(false) }
    var showComposer by remember { mutableStateOf(false) }
    var commentsFor by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<JSONObject?>(null) }
    var moreFor by remember { mutableStateOf<JSONObject?>(null) }
    var deleting by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<JSONObject?>(null) }
    var signingIn by remember { mutableStateOf(false) }
    var profileUid by remember { mutableStateOf<String?>(null) }
    var myPhoto by remember { mutableStateOf("") }
    val photoCtx = androidx.compose.ui.platform.LocalContext.current
    androidx.compose.runtime.LaunchedEffect(myUid, profileUid) {
        if (myUid.isNotEmpty() && profileUid == null) {
            val r = CommunityApi.call(photoCtx, "GET", "/community/user/$myUid")
            if (r.ok) myPhoto = r.json?.optString("photo").orEmpty()
        }
    }
    var chatUid by remember { mutableStateOf<String?>(null) }
    var showNotifs by remember { mutableStateOf(false) }
    var tabComm by remember { mutableStateOf(false) }
    var cur by remember { mutableStateOf<JSONObject?>(null) }
    var comms by remember { mutableStateOf<List<JSONObject>>(CommunityCache.comms) }
    var wait by remember { mutableStateOf(CommunityCache.wait) }
    var showDrawer by remember { mutableStateOf(false) }
    var showNewComm by remember { mutableStateOf(false) }
    var extraTab by remember { mutableStateOf("") }   // "", "proj", "champ" or "tools"
    val curId: String? = cur?.optString("id")
    var unseen by remember { mutableStateOf(0) }

    fun patch(id: String, fn: (JSONObject) -> Unit) {
        posts = posts.map { p -> if (p.optString("id") == id) { val q = copyOf(p); fn(q); q } else p }
    }

    LaunchedEffect(signed, filter, reload, curId) {
        if (!signed) return@LaunchedEffect
        loadFailed = false
        val sf = if (filter == "saved" || filter == "mine" || filter == "joined" || filter == "following") filter else "all"
        val r = CommunityApi.call(ctx, "GET", "/community/posts?filter=$sf" + (if (curId != null) "&cid=$curId" else ""))
        if (r.ok) {
            val a = r.json?.optJSONArray("posts") ?: JSONArray()
            val out = ArrayList<JSONObject>()
            for (i in 0 until a.length()) {
                val p = a.optJSONObject(i) ?: continue
                // the kind filters (discussion, question ...) are applied here, like the old page
                if (sf == filter || p.optString("kind") == filter) out.add(p)
            }
            posts = out
            loaded = true
            if (sf == "all" && filter == "all" && curId == null) CommunityCache.posts = out
        } else {
            loaded = true
            loadFailed = r.code != 401
            if (r.code == 401) hasSession = false
        }
    }

    LaunchedEffect(signed, reload) {
        if (!signed) return@LaunchedEffect
        val r = CommunityApi.call(ctx, "GET", "/community/list")
        if (r.ok) {
            val a = r.json?.optJSONArray("communities") ?: JSONArray()
            val out = ArrayList<JSONObject>()
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
            comms = out
            wait = r.json?.optInt("wait") ?: 0
            CommunityCache.comms = out; CommunityCache.wait = wait
        }
    }

    LaunchedEffect(signed, reload, showNotifs) {
        if (!signed) return@LaunchedEffect
        val a = CommunityApi.call(ctx, "GET", "/community/notifs")
        val b = CommunityApi.call(ctx, "GET", "/community/unread")
        unseen = (if (a.ok) (a.json?.optInt("unseen") ?: 0) else 0) + (if (b.ok) (b.json?.optInt("n") ?: 0) else 0)
    }

    val visible: List<JSONObject> = if (day == "all") posts else posts.filter { dayDiff(it.optLong("at")) == day.toIntOrNull() }
    val normal = visible.filter { !it.has("quiz") || it.isNull("quiz") }
    val quizzes = visible.filter { it.has("quiz") && !it.isNull("quiz") }.sortedByDescending { it.optJSONObject("quiz")?.optInt("plays") ?: 0 }

    LvScreen {
        BasicText("Community", style = LvType.title.copy(fontSize = 28.sp, color = c.ink), modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))

        if (!signed) {
            SignInCard(busy = signingIn) {
                val act = findActivity(ctx)
                if (act == null) { toast(ctx, "Sign in from Settings"); return@SignInCard }
                signingIn = true
                app.learnvault.Account.signIn(act) { j ->
                    act.runOnUiThread {
                        signingIn = false
                        val r = try { JSONObject(j) } catch (e: Exception) { JSONObject() }
                        if (r.optBoolean("ok")) {
                            Repo.update { st ->
                                val prof = JSONObject(st.prof.toString())
                                val email = r.optString("email")
                                val other = prof.optString("email").isNotEmpty() && email.isNotEmpty() && prof.optString("email") != email
                                prof.put("via", "Google"); prof.put("email", email)
                                if (other) { prof.put("name", r.optString("name").ifEmpty { "Learner" }); prof.put("photo", "") }
                                val nm = prof.optString("name").trim()
                                if (nm.isEmpty() || nm == "Learner" || nm == "Guest") prof.put("name", r.optString("name").ifEmpty { "Learner" })
                                st.copy(auth = true, prof = prof)
                            }
                            hasSession = true
                            reload++
                        } else toast(ctx, r.optString("msg").ifEmpty { "Sign-in failed. Try again." })
                    }
                }
            }
            LocalCommunity(state.prof.optString("name").ifEmpty { "You" })
            return@LvScreen
        }

        // filter picker + current filter name
        val commView: Boolean = tabComm && cur == null
        val extraView: Boolean = extraTab.isNotEmpty()
        Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.lvClick(onClick = { showDrawer = true }).size(40.dp).clip(CircleShape).background(c.chip).border(1.dp, c.line, CircleShape),
                contentAlignment = Alignment.Center
            ) { LvIcon("c_menu", size = 20.dp, tint = c.ink, contentDescription = "Menu") }
            Spacer(Modifier.width(10.dp))
            if (!commView && !extraView) Row(
                modifier = Modifier
                    .lvClick(onClick = { showFilter = true })
                    .height(40.dp)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(c.chip)
                    .border(1.dp, c.line, RoundedCornerShape(percent = 50))
                    .padding(start = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicText("Everyone", style = LvType.label.copy(fontSize = 14.sp, color = c.ink))
                LvIcon("chev", size = 14.dp, tint = c.ink)
            }
            Spacer(Modifier.weight(1f))
            if (!commView && !extraView) BasicText(FILTERS.firstOrNull { it.first == filter }?.second ?: "All", style = LvType.small.copy(color = c.grey))
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier.lvClick(onClick = { showNotifs = true }).size(40.dp).clip(CircleShape).background(c.chip).border(1.dp, c.line, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                LvIcon("c_bell", size = 20.dp, tint = c.ink, contentDescription = "Notifications")
                if (unseen > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp).size(9.dp).clip(CircleShape).background(c.orange))
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.lvClick(onClick = { profileUid = myUid }).size(40.dp).clip(CircleShape).background(c.chip).border(1.dp, c.line, CircleShape),
                contentAlignment = Alignment.Center
            ) { Avatar(myUid, state.prof.optString("name"), myPhoto.ifEmpty { state.prof.optString("photo") }, 40) }
        }

        if (extraView) {
            when (extraTab) {
                "proj" -> ProjectsView(myUid = myUid, onOpenUser = { profileUid = it }, onChat = { chatUid = it })
                "champ" -> ChampionsView(myUid = myUid, onOpenUser = { profileUid = it })
                else -> ToolsView()
            }
            return@LvScreen
        }
        if (commView) {
            CommunitiesList(
                comms = comms, wait = wait,
                onOpen = { id ->
                    scope.launch {
                        val r = CommunityApi.call(ctx, "GET", "/community/c/$id")
                        if (r.ok && r.json != null) { cur = r.json; filter = "all"; day = "all"; posts = emptyList(); loaded = false }
                        else toast(ctx, "Could not open it")
                    }
                },
                onAll = { tabComm = false; cur = null; filter = "all"; loaded = false },
                onNew = { showNewComm = true }
            )
            return@LvScreen
        }
        val curNow = cur
        if (curNow != null) {
            CommunityHeader(
                cur = curNow,
                onBack = { cur = null; tabComm = true; posts = emptyList(); loaded = false },
                onChanged = { cp -> cur = cp; reload++ },
                onDeleted = { cur = null; tabComm = true; posts = emptyList(); loaded = false; reload++ }
            )
        }

        if (visible.isEmpty() && loaded) {
            GCard {
                BasicText(
                    if (loadFailed) "Could not load, check your internet" else if (day != "all") "No posts on this day."
                    else if (filter == "saved") "Nothing saved yet." else "No posts yet. Be the first to share.",
                    style = LvType.small.copy(color = c.grey)
                )
                if (loadFailed) {
                    Spacer(Modifier.height(10.dp))
                    LvChip("Retry", onClick = { loaded = false; reload++ })
                }
            }
        }
        for (p in normal) key(p.optString("id")) {
            PostCard(
                p = p, myUid = myUid,
                onUser = { profileUid = p.optString("uid") },
                onLike = {
                    scope.launch {
                        val r = CommunityApi.call(ctx, "POST", "/community/like", JSONObject().put("id", p.optString("id")))
                        if (r.ok) patch(p.optString("id")) { q -> q.put("liked", r.json?.optBoolean("on") ?: false); q.put("likes", r.json?.optInt("n") ?: 0) }
                        else toast(ctx, "Could not like, try again")
                    }
                },
                onSave = {
                    scope.launch {
                        val r = CommunityApi.call(ctx, "POST", "/community/save", JSONObject().put("id", p.optString("id")))
                        if (r.ok) {
                            val on = r.json?.optBoolean("on") ?: false
                            patch(p.optString("id")) { q -> q.put("saved", on) }
                            if (filter == "saved" && !on) posts = posts.filter { it.optString("id") != p.optString("id") }
                        } else toast(ctx, "Could not save, try again")
                    }
                },
                onComments = { commentsFor = p.optString("id") },
                onVote = { i ->
                    scope.launch {
                        val r = CommunityApi.call(ctx, "POST", "/community/vote", JSONObject().put("id", p.optString("id")).put("opt", i))
                        if (r.ok) patch(p.optString("id")) { q ->
                            val poll = q.optJSONObject("poll")
                            if (poll != null) { poll.put("counts", r.json?.optJSONArray("counts") ?: JSONArray()); poll.put("mine", r.json?.optInt("mine", -1) ?: -1) }
                        } else toast(ctx, "Could not vote, try again")
                    }
                },
                onEdit = { editing = p },
                onDelete = { deleting = p.optString("id") },
                onMore = { moreFor = p },
                onShare = {
                    val t = p.optString("title") + (if (p.optString("text").isNotEmpty()) "\n" + p.optString("text") else "")
                    try {
                        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t)
                        ctx.startActivity(Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (e: Exception) { }
                },
                onPlay = { }
            )
        }
        if (quizzes.isNotEmpty()) {
            BasicText("Popular Quizzes", style = LvType.title.copy(fontSize = 20.sp, color = c.ink), modifier = Modifier.padding(start = 4.dp, top = 26.dp))
            for (p in quizzes) key(p.optString("id")) {
                PostCard(
                    p = p, myUid = myUid, onLike = {}, onSave = {}, onComments = {}, onVote = {}, onEdit = {},
                    onDelete = { deleting = p.optString("id") }, onMore = { moreFor = p }, onShare = {}, onPlay = { playing = p },
                    onUser = { profileUid = p.optString("uid") }
                )
            }
        }
        if (curNow == null || curNow.optBoolean("joined")) {
            LvPill("＋ New post", onClick = { showComposer = true }, modifier = Modifier.fillMaxWidth().height(46.dp).padding(top = 12.dp))
        } else {
            BasicText("Join this community to post.", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 12.dp, start = 4.dp))
        }
    }

    // ---------- sheets ----------
    if (showFilter) {
        LvSheet(onDismiss = { showFilter = false }) {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                BasicText("Show posts", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
                Spacer(Modifier.height(8.dp))
                for (f in FILTERS) {
                    Row(
                        modifier = Modifier.fillMaxWidth().lvClick(onClick = { filter = f.first; loaded = false; showFilter = false })
                            .background(if (filter == f.first) c.chip else Color.Transparent, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) { BasicText(f.second, style = LvType.body.copy(fontSize = 15.sp, color = c.ink)) }
                }
                BasicText("Date", style = LvType.label.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (d in dayOptions()) DayChip(d.second, on = day == d.first, onClick = { day = d.first; showFilter = false })
                }
            }
        }
    }

    if (showComposer) {
        ComposerSheet(
            onDismiss = { showComposer = false }, onPosted = { showComposer = false; filter = "all"; reload++ },
            curId = curId, curName = cur?.optString("name").orEmpty(), joined = comms.filter { it.optBoolean("joined") }
        )
    }

    val cid = commentsFor
    if (cid != null) {
        CommentsSheet(postId = cid, myUid = myUid, onDismiss = { commentsFor = null }, onCount = { delta ->
            patch(cid) { q -> q.put("ncom", Math.max(0, q.optInt("ncom") + delta)) }
        })
    }

    val ed = editing
    if (ed != null) {
        EditSheet(post = ed, onDismiss = { editing = null }, onSaved = { t, x ->
            patch(ed.optString("id")) { q -> q.put("title", t); q.put("text", x); q.put("edited", 1) }
            editing = null
        })
    }

    val mp = moreFor
    if (mp != null) {
        LvSheet(onDismiss = { moreFor = null }) {
            BasicText("This post", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(12.dp))
            LvPill("Report post", onClick = {
                moreFor = null
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/report", JSONObject().put("id", mp.optString("id")))
                    if (r.ok) { posts = posts.filter { it.optString("id") != mp.optString("id") }; toast(ctx, "Reported. Thank you") }
                    else toast(ctx, "Could not send, try again")
                }
            }, modifier = Modifier.fillMaxWidth(), secondary = true)
            Spacer(Modifier.height(8.dp))
            LvPill("Block this person", onClick = {
                moreFor = null
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/block", JSONObject().put("uid", mp.optString("uid")))
                    if (r.ok) { posts = posts.filter { it.optString("uid") != mp.optString("uid") }; toast(ctx, "User blocked") }
                    else toast(ctx, "Could not block, try again")
                }
            }, modifier = Modifier.fillMaxWidth(), secondary = true)
            Spacer(Modifier.height(8.dp))
            LvPill("Close", onClick = { moreFor = null }, modifier = Modifier.fillMaxWidth(), secondary = true)
        }
    }

    if (showDrawer) {
        CommunityDrawer(
            inCommunities = tabComm && cur == null, extraTab = extraTab, currentFilter = filter, onDismiss = { showDrawer = false },
            onCommunities = { showDrawer = false; extraTab = ""; tabComm = true; cur = null },
            onFeed = { showDrawer = false; extraTab = ""; tabComm = false; cur = null; filter = "all"; loaded = false },
            onExtra = { t -> showDrawer = false; extraTab = t; tabComm = false; cur = null },
            onFilter = { f -> showDrawer = false; extraTab = ""; tabComm = false; filter = f; loaded = false },
            onMyProfile = { showDrawer = false; profileUid = myUid }
        )
    }
    if (showNewComm) NewCommunitySheet(wait = wait, onDismiss = { showNewComm = false }, onCreated = { showNewComm = false; reload++ })
    val pu = profileUid
    if (pu != null && pu.isNotEmpty()) {
        ProfileSheet(uid = pu, myUid = myUid, onDismiss = { profileUid = null }, onOpenUser = { profileUid = it }, onMessage = { chatUid = it })
    }
    val cu = chatUid
    if (cu != null) ChatSheet(uid = cu, onDismiss = { chatUid = null }, onOpenUser = { chatUid = null; profileUid = it })
    if (showNotifs) {
        NotifsSheet(onDismiss = { showNotifs = false }, onOpenUser = { showNotifs = false; profileUid = it }, onOpenChat = { showNotifs = false; chatUid = it }, onSeen = { unseen = 0 })
    }

    val dl = deleting
    if (dl != null) {
        LvSheet(onDismiss = { deleting = null }) {
            BasicText("Delete this post?", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(6.dp))
            BasicText("It is removed for everyone, with its comments.", style = LvType.body.copy(fontSize = 14.sp, color = c.grey))
            Spacer(Modifier.height(14.dp))
            LvPill("Delete", onClick = {
                deleting = null
                scope.launch {
                    val r = CommunityApi.call(ctx, "DELETE", "/community/post/$dl")
                    if (r.ok) { posts = posts.filter { it.optString("id") != dl }; toast(ctx, "Deleted") } else toast(ctx, "Could not delete")
                }
            }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            LvPill("Cancel", onClick = { deleting = null }, modifier = Modifier.fillMaxWidth(), secondary = true)
        }
    }

    val pq = playing
    if (pq != null) {
        QuizSheet(post = pq, onDismiss = { playing = null }, onScore = { pc, plays ->
            patch(pq.optString("id")) { q -> val z = q.optJSONObject("quiz"); if (z != null) { z.put("plays", plays); z.put("mine", pc) } }
        })
    }
}

// ---------------------------------------------------------------- pieces

@Composable
private fun gradientCard(): Brush {
    val c = LvTheme.colors
    return if (c.dark) Brush.linearGradient(listOf(Color(0xFF2B2320), Color(0xFF212823), Color(0xFF1F2631)))
    else Brush.linearGradient(listOf(Color(0xFFFBE8D6), Color(0xFFF3F1EA), Color(0xFFE4EBDC)))
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.cmGlow(cx: Float, cy: Float, rx: Float, ry: Float, color: Color) {
    val ox = size.width * cx; val oy = size.height * cy; val rw = size.width * rx; val rh = size.height * ry
    if (rw <= 0f || rh <= 0f) return
    withTransform({ scale(1f, rh / rw, Offset(ox, oy)) }) {
        drawCircle(brush = Brush.radialGradient(0f to color, 1f to color.copy(alpha = 0f), center = Offset(ox, oy), radius = rw), radius = rw, center = Offset(ox, oy))
    }
}

/** html .cmd: day chip, height q*54, black (#090909) when selected. */
@Composable
internal fun DayChip(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Box(
        Modifier.height(40.dp).clip(shape).background(if (on) Color(0xFF090909) else c.card, shape).lvClick(onClick = onClick).padding(horizontal = 13.dp),
        contentAlignment = Alignment.Center
    ) { BasicText(text, maxLines = 1, style = LvType.body.copy(fontSize = 11.5.sp, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal, color = if (on) Color.White else c.ink)) }
}

@Composable
internal fun GCard(quiz: Boolean = false, content: @Composable () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(27.dp)   // html .cmc: radius q*36, padding q*24 q*25, margin-top q*24 (q = 393/522)
    val quizBrush: Brush = if (c.dark) Brush.linearGradient(listOf(Color(0xFF35261F), Color(0xFF1B1B1B), Color(0xFF1D2A36)))
    else Brush.linearGradient(listOf(Color(0xFFF5D6C8), Color(0xFFFDEEE8), Color(0xFFEAF4FC), Color(0xFFD4E8F6)))
    Box(
        modifier = Modifier.padding(top = 18.dp).fillMaxWidth()
            .shadow(5.dp, shape, ambientColor = Color(0x08000000), spotColor = Color(0x08000000))
            .clip(shape).background(c.card)
            .then(if (quiz) Modifier.background(quizBrush) else Modifier)
            .then(if (c.dark || quiz) Modifier else Modifier.background(Brush.verticalGradient(listOf(Color(0xFFFFF6F0), Color(0xFFFFFFFF)))))
            .border(1.dp, c.line, shape)
            .padding(start = 19.dp, end = 19.dp, top = 18.dp, bottom = 19.dp)
    ) { Column { content() } }
}

@Composable
internal fun Avatar(uid: String, name: String, photo: String, size: Int) {
    val nm = name.trim()
    val ci: Int = if (nm.isNotEmpty()) nm[0].code else (Math.abs(uid.hashCode()) % 26) + 65
    val col = AV_COLORS[((if (nm.isNotEmpty()) ci else Math.abs(uid.hashCode())) % 5 + 5) % 5]
    val bmp = remember(photo) {
        if (photo.startsWith("data:image/jpeg;base64,")) {
            try {
                val b = Base64.decode(photo.substringAfter("base64,"), Base64.DEFAULT)
                BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
            } catch (e: Exception) { null }
        } else null
    }
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(col.first), Color(col.second)))),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp))
        else if (photo.startsWith("https://")) {
            BasicText(String(Character.toChars(ci)).uppercase(), style = LvType.strong.copy(fontSize = (size * 0.42f).sp, color = Color.White))
            AsyncImage(model = photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size.dp).clip(CircleShape))
        } else BasicText(String(Character.toChars(ci)).uppercase(), style = LvType.strong.copy(fontSize = (size * 0.42f).sp, color = Color.White))
    }
}

/** Signed-out mode like the old page: notes stay on this phone, day strip, composer. */
@Composable
private fun LocalCommunity(myName: String) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(app.learnvault.data.Community.posts(ctx)) }
    var day by remember { mutableStateOf("0") }
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    val cal = Calendar.getInstance()
    val fmt = SimpleDateFormat("d MMM", Locale.US)
    val days = (-3..3).map { off ->   // html chipsHtml: three days back, today, three days ahead
        val t = System.currentTimeMillis() + off * 86_400_000L
        (-off).toString() to (if (off == 0) "Today" else fmt.format(Date(t)))
    }
    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (d in days) DayChip(d.second, on = day == d.first, onClick = { day = d.first })
    }
    val shown = list.filter { dayDiff(it.optLong("t")) == day.toIntOrNull() }
    if (shown.isEmpty()) GCard { BasicText(if ((day.toIntOrNull() ?: 0) < 0) "Nothing here yet." else "No notes shared on this day.", style = LvType.body.copy(fontSize = 15.sp, color = c.grey, textAlign = androidx.compose.ui.text.style.TextAlign.Center), modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp)) }
    for (p in shown) key(p.optString("id")) {
        GCard {
            BasicText("Learning Community", style = LvType.small.copy(fontSize = 10.sp, color = c.grey))
            BasicText(p.optString("title").ifEmpty { p.optString("text").lineSequence().firstOrNull().orEmpty().take(50).ifEmpty { "Untitled note" } },
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = LvType.title.copy(fontSize = 18.sp, lineHeight = 25.sp, color = c.ink))
            if (p.optString("text").isNotEmpty()) BasicText(p.optString("text"), style = LvType.body.copy(fontSize = 15.sp, lineHeight = 22.sp, color = c.ink), modifier = Modifier.padding(top = 8.dp))
            Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(ago(p.optLong("t")), style = LvType.small.copy(color = c.grey))
                Spacer(Modifier.weight(1f))
                FootBtn("🗑", false, { app.learnvault.data.Community.delete(ctx, p.optString("id")); list = app.learnvault.data.Community.posts(ctx) })
            }
        }
    }
    GCard {
        BasicText("Sign in with Google to share with everyone. For now your notes stay on this phone.", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
        Spacer(Modifier.height(10.dp))
        LvInput(title.take(80), { title = it }, placeholder = "Note title, e.g. Polity – Fundamental Rights")
        Spacer(Modifier.height(8.dp))
        LvInput(text.take(2000), { text = it }, singleLine = false, minHeight = 90.dp, maxLines = 8, placeholder = "Share a note, summary or tip with everyone…")
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1f))
            LvPill("Share", onClick = {
                if (title.isBlank() && text.isBlank()) { toast(ctx, "Write something first"); return@LvPill }
                app.learnvault.data.Community.add(ctx, myName, text, title)
                title = ""; text = ""; day = "0"
                list = app.learnvault.data.Community.posts(ctx)
                toast(ctx, "Shared")
            }, modifier = Modifier.height(46.dp))
        }
    }
}

@Composable
private fun SignInCard(busy: Boolean, onSignIn: () -> Unit) {
    val c = LvTheme.colors
    GCard {
        BasicText("Sign in to join", style = LvType.title.copy(fontSize = 21.sp, color = c.ink))
        Spacer(Modifier.height(6.dp))
        BasicText(
            "Posts, polls, likes and comments are shared with everyone, so you need a Google sign-in first.",
            style = LvType.body.copy(fontSize = 14.5.sp, lineHeight = 21.sp, color = c.ink)
        )
        Spacer(Modifier.height(14.dp))
        LvPill(if (busy) "Signing in…" else "Sign in with Google", onClick = { if (!busy) onSignIn() }, modifier = Modifier.height(46.dp))
    }
}

@Composable
private fun PostCard(
    p: JSONObject, myUid: String,
    onLike: () -> Unit, onSave: () -> Unit, onComments: () -> Unit, onVote: (Int) -> Unit,
    onEdit: () -> Unit, onDelete: () -> Unit, onMore: () -> Unit, onShare: () -> Unit, onPlay: () -> Unit,
    onUser: () -> Unit = {}
) {
    val c = LvTheme.colors
    val uid = p.optString("uid")
    val mine = uid == myUid && myUid.isNotEmpty()
    val kind = p.optString("kind", "discussion")
    val quiz: JSONObject? = p.optJSONObject("quiz")
    val title = p.optString("title")
    val text = p.optString("text")
    val who = p.optString("name").ifEmpty { "Learner" }
    val label = if (p.optString("cname").isNotEmpty()) p.optString("cname") else (KIND_LABEL.firstOrNull { it.first == kind }?.second ?: "Discussion")

    GCard(quiz = quiz != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(modifier = Modifier.lvClick(onClick = onUser)) { Avatar(uid, who, p.optString("photo"), 52) }
            Column(modifier = Modifier.weight(1f)) {
                val sub = if (quiz != null) quiz.optInt("n").toString() + " Questions · " + who
                else label + " · " + (if (title.isNotEmpty()) who + " · " else "") + ago(p.optLong("at")) + (if (p.optInt("edited") != 0) " · edited" else "")
                BasicText(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LvType.small.copy(fontSize = 10.sp, lineHeight = 13.5.sp, color = c.grey))
                BasicText(
                    if (quiz != null) title.ifEmpty { "Quiz" } else if (title.isNotEmpty()) title else who,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = LvType.title.copy(fontSize = 18.sp, lineHeight = 25.sp, color = c.ink), modifier = Modifier.padding(top = 1.dp)
                )
            }
            if (quiz == null) {
                val saved = p.optBoolean("saved")
                Box(
                    modifier = Modifier.size(40.dp).shadow(4.dp, CircleShape, ambientColor = Color(0x0D000000), spotColor = Color(0x0D000000)).lvClick(onClick = onSave).clip(CircleShape).background(c.card),
                    contentAlignment = Alignment.Center
                ) { LvIcon("bm", size = 20.dp, tint = if (saved) c.orange else c.grey) }
            }
        }

        if (quiz != null) {
            val best = quiz.optInt("mine", -1)
            Spacer(Modifier.height(14.dp))
            LvPill(if (best >= 0) "Play again · best $best%" else "Play Now", onClick = onPlay, modifier = Modifier.fillMaxWidth().height(46.dp))
            val plays = quiz.optInt("plays")
            if (plays > 0) BasicText(plays.toString() + (if (plays == 1) " play" else " plays"), style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 10.dp).fillMaxWidth())
            if (mine) Row(modifier = Modifier.padding(top = 6.dp)) { FootBtn("🗑", false, onDelete) }
            return@GCard
        }

        // the picture / video / file always comes first (on top of the text and the poll), in a 1:1 square; a tap opens it full size
        val pf: JSONObject? = p.optJSONObject("file")
        if (pf != null && pf.optString("id").isNotEmpty()) PostFile(pf)
        val poll: JSONObject? = p.optJSONObject("poll")
        val hasBody = text.isNotEmpty() || poll != null || kind == "showcase"
        if (hasBody) {
            Column(
                modifier = Modifier.padding(top = 22.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                    .background(if (c.dark) Color(0x4D000000) else Color(0xFFF9F9F9)).padding(start = 15.dp, end = 15.dp, top = 14.dp, bottom = 14.dp)
            ) {
                if (text.isNotEmpty()) BasicText(text, maxLines = 5, overflow = TextOverflow.Ellipsis, style = LvType.title.copy(fontSize = 22.sp, lineHeight = 25.sp, color = c.ink))
                if (poll != null) PollView(poll, onVote)
                if (kind == "showcase") {
                    val prog = p.optInt("progress")
                    Spacer(Modifier.height(10.dp))
                    Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(9.dp)).background(c.chip)) {
                        Box(modifier = Modifier.fillMaxWidth(prog.coerceIn(0, 100) / 100f).fillMaxHeight().background(Color(0xFF2FA86B)))
                    }
                    Row(modifier = Modifier.padding(top = 4.dp)) {
                        BasicText("$prog% done", style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey))
                        val link = p.optString("link")
                        if (link.startsWith("https://") || link.startsWith("http://")) {
                            val ctx = LocalContext.current
                            BasicText(" · Open demo", style = LvType.small.copy(fontSize = 11.5.sp, color = c.ink), modifier = Modifier.lvClick(onClick = { openUrl(ctx, link) }))
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val liked = p.optBoolean("liked")
            val mem = p.optInt("m")
            BasicText(if (mem > 0) (if (mem >= 1000) "${mem / 1000}K" else "$mem") + "+ Members" else "Just shared", style = LvType.small.copy(fontSize = 9.sp, color = c.grey), modifier = Modifier.padding(end = 8.dp))
            FootBtn((if (liked) "♥ " else "♡ ") + p.optInt("likes"), liked, onLike)
            FootBtn("💬 " + p.optInt("ncom"), false, onComments)
            Spacer(Modifier.weight(1f))
            if (mine) { FootBtn("✎", false, onEdit); FootBtn("🗑", false, onDelete) } else FootBtn("⋯", false, onMore)
            Box(modifier = Modifier.size(36.dp).lvClick(onClick = onShare), contentAlignment = Alignment.Center) { LvIcon("share", size = 18.dp, tint = c.grey) }
        }
    }
}

@Composable
private fun PostFile(f: JSONObject) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val id = f.optString("id")
    val name = f.optString("name").ifEmpty { "File" }
    val type = f.optString("type")
    val isImg = type.startsWith("image/")
    var img by remember(id) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var busy by remember(id) { mutableStateOf(false) }

    suspend fun fetch(): ByteArray? {
        val r = CommunityApi.call(ctx, "GET", "/community/file/$id")
        val d = r.json?.optString("data").orEmpty()
        if (!r.ok || d.isEmpty()) return null
        return withContext(Dispatchers.Default) { try { Base64.decode(d, Base64.DEFAULT) } catch (e: Exception) { null } }
    }

    if (isImg) {
        LaunchedEffect(id) {
            val b = fetch() ?: return@LaunchedEffect
            img = withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }
        }
        val bm = img
        var full by remember(id) { mutableStateOf(false) }
        Box(modifier = Modifier.padding(top = 18.dp).fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(26.dp)).background(c.chip)
            .then(if (bm != null) Modifier.lvClick(onClick = { full = true }) else Modifier)) {
            if (bm != null) Image(bitmap = bm, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            else Unit
        }
        if (full && bm != null) androidx.compose.ui.window.Dialog(
            onDismissRequest = { full = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(Modifier.fillMaxSize().background(Color.Black).lvClick(onClick = { full = false }), contentAlignment = Alignment.Center) {
                Image(bitmap = bm, contentDescription = name, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
        return
    }
    Row(
        modifier = Modifier.padding(top = 20.dp).fillMaxWidth().heightIn(min = 57.dp).clip(RoundedCornerShape(17.dp)).background(c.card)
            .lvClick(onClick = {
                if (busy) return@lvClick
                busy = true
                scope.launch {
                    val b = fetch()
                    busy = false
                    if (b == null) { toast(ctx, "Could not open the file"); return@launch }
                    try {
                        val dir = File(ctx.cacheDir, "exports"); dir.mkdirs()
                        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").ifEmpty { "file" }
                        val out = File(dir, safe)
                        withContext(Dispatchers.IO) { out.writeBytes(b) }
                        val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", out)
                        val i = Intent(Intent.ACTION_VIEW).setDataAndType(u, type.ifEmpty { "*/*" })
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        ctx.startActivity(i)
                    } catch (e: Exception) { toast(ctx, "No app can open this file") }
                }
            })
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(width = 44.dp, height = 46.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFE5484D)), contentAlignment = Alignment.Center) {
            BasicText(if (type == "application/pdf") "PDF" else "FILE", style = LvType.strong.copy(fontSize = 11.sp, color = Color.White))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = LvType.body.copy(fontSize = 12.5.sp, color = c.ink))
            BasicText((if (busy) "Opening…" else "File size: " + fileSize(f.optInt("size")) + " · tap to open"), style = LvType.small.copy(fontSize = 10.5.sp, color = c.grey))
        }
    }
}

@Composable
private fun FootBtn(text: String, on: Boolean, onClick: () -> Unit) {
    val c = LvTheme.colors
    Box(modifier = Modifier.height(34.dp).lvClick(onClick = onClick).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
        BasicText(text, style = LvType.body.copy(fontSize = 12.5.sp, color = if (on) Color(0xFFE5484D) else c.grey))
    }
}

@Composable
private fun PollView(poll: JSONObject, onVote: (Int) -> Unit) {
    val c = LvTheme.colors
    val opts = poll.optJSONArray("options") ?: JSONArray()
    val counts = poll.optJSONArray("counts") ?: JSONArray()
    var tot = 0
    for (i in 0 until counts.length()) tot += counts.optInt(i)
    val mineIdx = poll.optInt("mine", -1)
    val voted = mineIdx >= 0
    Column(modifier = Modifier.padding(top = 10.dp)) {
        for (i in 0 until opts.length()) {
            val pc = if (tot > 0) Math.round(counts.optInt(i) * 100f / tot) else 0
            val shape = RoundedCornerShape(14.dp)
            Box(
                modifier = Modifier.padding(top = 6.dp).fillMaxWidth().clip(shape).background(if (c.dark) Color(0x14FFFFFF) else Color(0x0D000000))
                    .then(if (mineIdx == i) Modifier.border(2.dp, c.ink, shape) else Modifier)
                    .lvClick(onClick = { onVote(i) })
            ) {
                if (voted) Box(modifier = Modifier.fillMaxWidth(pc / 100f).height(44.dp).background(Color(0x38507AFF)))
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    BasicText(opts.optString(i), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.weight(1f))
                    if (voted) BasicText("$pc%", style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                }
            }
        }
        BasicText(
            tot.toString() + (if (tot == 1) " vote" else " votes") + (if (voted) "" else " · tap to vote"),
            style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey), modifier = Modifier.padding(top = 6.dp)
        )
    }
}

// ---------------------------------------------------------------- composer

@Composable
private fun ComposerSheet(onDismiss: () -> Unit, onPosted: () -> Unit, curId: String?, curName: String, joined: List<JSONObject>) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf("discussion") }
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var opts by remember { mutableStateOf(listOf("", "")) }
    var prog by remember { mutableStateOf(30) }
    var link by remember { mutableStateOf("") }
    // quiz: 3 questions to start, each with 4 options and the index of the right one
    var qs by remember { mutableStateOf(List(3) { QDraft() }) }
    var busy by remember { mutableStateOf(false) }
    var pickId by remember { mutableStateOf("0") }
    var fName by remember { mutableStateOf("") }
    var fType by remember { mutableStateOf("") }
    var fData by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u == null) return@rememberLauncherForActivityResult
        scope.launch {
            val res = withContext(Dispatchers.IO) {
                try {
                    var nm = "file"
                    ctx.contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cu -> if (cu.moveToFirst()) nm = cu.getString(0) ?: "file" }
                    val mime = guessMime(ctx, u, nm)
                    val bytes = ctx.contentResolver.openInputStream(u)?.use { it.readBytes() }
                    Triple(nm, mime, bytes)
                } catch (e: Exception) { Triple("file", "", null) }
            }
            val bytes = res.third
            if (bytes == null) { toast(ctx, "Could not read the file"); return@launch }
            if (res.second.isEmpty()) { toast(ctx, "Only photos, PDF, text, CSV and JSON files work here"); return@launch }
            if (bytes.size > 700 * 1024) { toast(ctx, "File is too big (max 700 KB)"); return@launch }
            fName = res.first; fType = res.second; fData = Base64.encodeToString(bytes, Base64.NO_WRAP)
        }
    }

    LvSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState())) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    BasicText("Create a post", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
                    BasicText("Share an idea with your community", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 2.dp))
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(c.chip).lvClick(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) { LvIcon("x", size = 18.dp, tint = c.ink, contentDescription = "Close") }
            }
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (k in KIND_LABEL) LvChip(k.second, onClick = { kind = k.first }, on = kind == k.first)
            }
            if (curId != null) {
                BasicText("Posting in " + curName.ifEmpty { "this community" }, style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 8.dp))
            } else if (joined.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LvChip("Post to everyone", on = pickId == "0", onClick = { pickId = "0" })
                    for (j in joined) LvChip(j.optString("name"), on = pickId == j.optString("id"), onClick = { pickId = j.optString("id") })
                }
            }
            Spacer(Modifier.height(10.dp))
            LvInput(
                title.take(80), { title = it },
                placeholder = when (kind) { "question" -> "Your question"; "showcase" -> "Project name"; "poll" -> "Poll question"; "quiz" -> "Quiz title"; else -> "Title" }
            )
            if (kind != "quiz") {
                Spacer(Modifier.height(8.dp))
                LvInput(
                    text.take(2000), { text = it }, singleLine = false, minHeight = 90.dp, maxLines = 8,
                    placeholder = when (kind) {
                        "showcase" -> "What it does, what is done so far, what is next…"
                        "question" -> "Explain your problem, add the error if any…"
                        else -> "Write here…"
                    }
                )
            }
            if (kind == "poll") {
                opts.forEachIndexed { i, o ->
                    Spacer(Modifier.height(8.dp))
                    LvInput(o.take(60), { v -> opts = opts.mapIndexed { j, x -> if (j == i) v else x } }, placeholder = "Option ${i + 1}")
                }
                if (opts.size < 4) {
                    Spacer(Modifier.height(8.dp))
                    LvChip("+ Add option", onClick = { opts = opts + "" })
                }
            }
            if (kind == "quiz") {
                qs.forEachIndexed { qi, q ->
                    Column(modifier = Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.chip).padding(12.dp)) {
                        LvInput(q.q.take(240), { v -> qs = qs.mapIndexed { j, x -> if (j == qi) x.copy(q = v) else x } }, placeholder = "Question ${qi + 1}")
                        q.o.forEachIndexed { oi, ov ->
                            Row(modifier = Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier.size(24.dp).lvClick(onClick = { qs = qs.mapIndexed { j, x -> if (j == qi) x.copy(a = oi) else x } })
                                        .clip(CircleShape).border(2.dp, c.ink, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) { if (q.a == oi) Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(c.ink)) }
                                Spacer(Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    LvInput(ov.take(80), { v -> qs = qs.mapIndexed { j, x -> if (j == qi) x.copy(o = x.o.mapIndexed { k2, s -> if (k2 == oi) v else s }) else x } },
                                        placeholder = "Option ${oi + 1}" + (if (oi == 0) " (tick the right one)" else ""))
                                }
                            }
                        }
                    }
                }
                if (qs.size < 10) {
                    Spacer(Modifier.height(8.dp))
                    LvChip("+ Add question", onClick = { qs = qs + QDraft() })
                }
            }
            if (kind == "showcase") {
                Spacer(Modifier.height(10.dp))
                BasicText("Progress: $prog%", style = LvType.small.copy(color = c.grey))
                Spacer(Modifier.height(6.dp))
                ProgressBar(prog) { prog = it }
                Spacer(Modifier.height(8.dp))
                LvInput(link.take(200), { link = it }, placeholder = "Demo or project link (https://…, optional)")
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier.size(44.dp).lvClick(onClick = { pick.launch("*/*") }).clip(CircleShape).background(c.chip).border(1.dp, c.line, CircleShape),
                    contentAlignment = Alignment.Center
                ) { LvIcon("clip", size = 20.dp, tint = c.ink, contentDescription = "Attach image or file") }
                if (fName.isNotEmpty()) {
                    LvChip(fName.take(26) + "  ✕", on = true, onClick = { fName = ""; fType = ""; fData = "" })
                } else BasicText("Attach a photo or file (max 700 KB)", style = LvType.small.copy(color = c.grey))
            }
            Spacer(Modifier.height(14.dp))
            LvPill(if (busy) "Posting…" else "Post", enabled = !busy, modifier = Modifier.fillMaxWidth().height(46.dp), onClick = {
                val ti = title.trim(); val t = text.trim()
                if (t.isEmpty() && ti.isEmpty() && fData.isEmpty() && kind != "quiz") { toast(ctx, "Write something first"); return@LvPill }
                val body = JSONObject().put("kind", kind).put("title", if (ti.isNotEmpty()) ti else t.lineSequence().firstOrNull().orEmpty().take(50)).put("text", t)
                val cidStr: String = curId ?: pickId
                body.put("cid", cidStr.toLongOrNull() ?: cidStr)
                if (kind == "poll") {
                    val o = opts.map { it.trim() }.filter { it.isNotEmpty() }
                    if (o.size < 2) { toast(ctx, "Add at least 2 options"); return@LvPill }
                    body.put("poll", JSONArray(o))
                }
                if (kind == "quiz") {
                    val out = JSONArray()
                    for (z in qs) {
                        val o = ArrayList<String>(); var a = -1
                        z.o.forEachIndexed { j, s -> if (s.trim().isNotEmpty()) { if (j == z.a) a = o.size; o.add(s.trim()) } }
                        if (z.q.trim().isNotEmpty() && o.size >= 2 && a >= 0) out.put(JSONObject().put("q", z.q.trim()).put("o", JSONArray(o)).put("a", a))
                    }
                    if (out.length() < 3) { toast(ctx, "Add at least 3 complete questions, each with the right option ticked"); return@LvPill }
                    body.put("quiz", out)
                }
                if (kind == "showcase") { body.put("progress", prog); body.put("link", link.trim()) }
                if (fData.isNotEmpty()) body.put("file", JSONObject().put("name", fName).put("type", fType).put("data", fData))
                busy = true
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/post", body)
                    busy = false
                    if (r.ok) { toast(ctx, "Posted"); onPosted() } else toast(ctx, errorText(r.error, if (fData.isNotEmpty()) "Could not send the file. Check the internet and try again" else "Could not post, try again"))
                }
            })
        }
    }
}

private data class QDraft(val q: String = "", val o: List<String> = listOf("", "", "", ""), val a: Int = 0)

/** The old page used <input type=range>; this is a plain bar you tap or drag. */
@Composable
internal fun ProgressBar(value: Int, onChange: (Int) -> Unit) {
    val c = LvTheme.colors
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(32.dp)) {
        val w = constraints.maxWidth.toFloat()
        Box(
            modifier = Modifier.fillMaxWidth().height(32.dp)
                .pointerInput(w) { detectTapGestures { o -> onChange(Math.round(100f * (o.x / w)).coerceIn(0, 100)) } }
                .pointerInput(w) { detectDragGestures { ch, _ -> onChange(Math.round(100f * (ch.position.x / w)).coerceIn(0, 100)) } },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(9.dp)).background(c.bar))
            Box(modifier = Modifier.fillMaxWidth(value / 100f).height(8.dp).clip(RoundedCornerShape(9.dp)).background(c.orange))
        }
    }
}

// ---------------------------------------------------------------- comments, edit, quiz

@Composable
private fun CommentsSheet(postId: String, myUid: String, onDismiss: () -> Unit, onCount: (Int) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var tick by remember { mutableStateOf(0) }

    LaunchedEffect(tick) {
        val r = CommunityApi.call(ctx, "GET", "/community/comments/$postId")
        if (r.ok) {
            val a = r.json?.optJSONArray("comments") ?: JSONArray()
            val out = ArrayList<JSONObject>()
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
            list = out; failed = false
        } else failed = true
    }

    LvSheet(onDismiss = onDismiss) {
        BasicText("Comments", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        Column(modifier = Modifier.padding(top = 8.dp).heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            val l = list
            if (failed) BasicText("Could not load comments", style = LvType.small.copy(color = c.grey))
            else if (l == null) Unit
            else if (l.isEmpty()) BasicText("No comments yet.", style = LvType.small.copy(color = c.grey))
            else for (cm in l) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Avatar(cm.optString("uid"), cm.optString("name"), cm.optString("photo"), 28)
                        BasicText(cm.optString("name").ifEmpty { "Learner" }, style = LvType.strong.copy(fontSize = 12.5.sp, color = c.ink))
                        BasicText(ago(cm.optLong("at")), style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey))
                        if (cm.optString("uid") == myUid && myUid.isNotEmpty()) {
                            BasicText("delete", style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey), modifier = Modifier.lvClick(onClick = {
                                scope.launch {
                                    val r = CommunityApi.call(ctx, "DELETE", "/community/comment/" + cm.optString("id"))
                                    if (r.ok) { onCount(-1); tick++ } else toast(ctx, "Could not delete")
                                }
                            }))
                        }
                    }
                    BasicText(cm.optString("text"), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.weight(1f)) { LvInput(input.take(500), { input = it }, placeholder = "Write a comment…") }
            LvChip("Send", on = true, onClick = {
                val t = input.trim()
                if (t.isEmpty()) return@LvChip
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/comment", JSONObject().put("id", postId).put("text", t))
                    if (r.ok) { input = ""; onCount(1); tick++ } else toast(ctx, errorText(r.error, "Could not send, try again"))
                }
            })
        }
    }
}

@Composable
private fun EditSheet(post: JSONObject, onDismiss: () -> Unit, onSaved: (String, String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(post.optString("title")) }
    var text by remember { mutableStateOf(post.optString("text")) }
    LvSheet(onDismiss = onDismiss) {
        BasicText("Edit post", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        Spacer(Modifier.height(10.dp))
        LvInput(title.take(80), { title = it }, placeholder = "Title")
        Spacer(Modifier.height(8.dp))
        LvInput(text.take(2000), { text = it }, singleLine = false, minHeight = 120.dp, maxLines = 8, placeholder = "Write here…")
        Spacer(Modifier.height(14.dp))
        LvPill("Save", modifier = Modifier.fillMaxWidth().height(46.dp), onClick = {
            val t = title.trim(); val x = text.trim()
            if (t.isEmpty() && x.isEmpty()) { toast(ctx, "Write something first"); return@LvPill }
            scope.launch {
                val r = CommunityApi.call(ctx, "POST", "/community/post/" + post.optString("id") + "/edit", JSONObject().put("title", t).put("text", x))
                if (r.ok) { toast(ctx, "Post updated"); onSaved(t, x) } else toast(ctx, "Could not save. Try again")
            }
        })
    }
}

@Composable
private fun QuizSheet(post: JSONObject, onDismiss: () -> Unit, onScore: (Int, Int) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val qs: JSONArray = post.optJSONObject("quiz")?.optJSONArray("qs") ?: JSONArray()
    var i by remember { mutableStateOf(0) }
    var score by remember { mutableStateOf(0) }
    var pick by remember { mutableStateOf(-1) }

    LvSheet(onDismiss = onDismiss) {
        if (qs.length() == 0) {
            BasicText("This quiz has no questions.", style = LvType.body.copy(color = c.grey))
        } else if (i >= qs.length()) {
            val pc = Math.round(score * 100f / qs.length())
            BasicText("$pc%", style = LvType.title.copy(fontSize = 26.sp, color = c.ink))
            BasicText("$score of ${qs.length()} right", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp, bottom = 12.dp))
            LvPill("Close", onClick = onDismiss, modifier = Modifier.fillMaxWidth(), secondary = true)
        } else {
            val z = qs.optJSONObject(i) ?: JSONObject()
            val o = z.optJSONArray("o") ?: JSONArray()
            val right = z.optInt("a")
            BasicText("Question ${i + 1} of ${qs.length()}", style = LvType.small.copy(color = c.grey))
            BasicText(z.optString("q"), style = LvType.title.copy(fontSize = 21.sp, lineHeight = 26.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
            for (j in 0 until o.length()) {
                val bg: Color = if (pick < 0) c.chip else if (j == right) Color(0xFFD9F0E0) else if (j == pick) Color(0xFFFBDCDC) else c.chip
                val fg: Color = if (pick < 0) c.ink else if (j == right) Color(0xFF14532D) else if (j == pick) Color(0xFF7F1D1D) else c.ink
                Box(
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            if (pick < 0) { pick = j; if (j == right) score++ }
                        }
                        .padding(horizontal = 14.dp, vertical = 13.dp)
                ) { BasicText(o.optString(j), style = LvType.body.copy(fontSize = 15.sp, color = fg)) }
            }
            if (pick >= 0) {
                Spacer(Modifier.height(14.dp))
                LvPill(if (i + 1 >= qs.length()) "See result" else "Next", modifier = Modifier.fillMaxWidth().height(46.dp), onClick = {
                    val last = i + 1 >= qs.length()
                    i++; pick = -1
                    if (last) {
                        val pc = Math.round(score * 100f / qs.length())
                        scope.launch {
                            val r = CommunityApi.call(ctx, "POST", "/community/quiz/play", JSONObject().put("id", post.optString("id")).put("score", pc))
                            if (r.ok) onScore(pc, r.json?.optInt("plays") ?: 0)
                        }
                    }
                })
            }
        }
    }
}
