package app.learnvault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.CommunityApi
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * Community part 2 (people): profile page with follow, followers/following lists, notifications + message inbox, one-to-one chat.
 * Same worker routes as community2.js: GET /community/user/:uid, /user/:uid/posts?tab=, /trophies/:uid, /followers/:uid, /following/:uid,
 * /notifs, /threads, /messages/:uid, /unread; POST /follow, /profile, /block, /message, /notifs/seen.
 */

private fun objs(a: JSONArray?): List<JSONObject> {
    val out = ArrayList<JSONObject>()
    if (a != null) for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(it) }
    return out
}

/** pfN of community2.js: 1200 -> 1.2k */
private fun fmtN(n: Int): String =
    if (n >= 1000000) String.format(Locale.US, "%.1fM", n / 1e6) else if (n >= 1000) String.format(Locale.US, "%.1fk", n / 1e3) else n.toString()

private fun joinedText(t: Long): String = try { SimpleDateFormat("MMM yyyy", Locale("en", "IN")).format(Date(t)) } catch (e: Exception) { "" }

@Composable
private fun Row2(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val c = LvTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().lvClick(onClick = onClick)
            .background(c.card, RoundedCornerShape(16.dp)).border(1.dp, c.line, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) { content() }
}

// ------------------------------------------------------------------ notifications + inbox

@Composable
fun NotifsSheet(onDismiss: () -> Unit, onOpenUser: (String) -> Unit, onOpenChat: (String) -> Unit, onSeen: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var notifs by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var threads by remember { mutableStateOf<List<JSONObject>>(emptyList()) }

    LaunchedEffect(Unit) {
        val r = CommunityApi.call(ctx, "GET", "/community/notifs")
        val t = CommunityApi.call(ctx, "GET", "/community/threads")
        if (r.ok) {
            notifs = objs(r.json?.optJSONArray("notifs"))
            threads = if (t.ok) objs(t.json?.optJSONArray("threads")) else emptyList()
            loading = false
            if ((r.json?.optInt("unseen") ?: 0) > 0) {
                CommunityApi.call(ctx, "POST", "/community/notifs/seen", JSONObject())
                onSeen()
            }
        } else {
            loading = false
            failed = true
        }
    }

    LvSheet(onDismiss = onDismiss) {
        BasicText("Notifications", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
            if (loading) BasicText("Loading…", style = LvType.small.copy(color = c.grey))
            else if (failed) BasicText("Could not load", style = LvType.small.copy(color = c.grey))
            else if (threads.isEmpty() && notifs.isEmpty()) {
                BasicText("Nothing yet. Messages, likes, comments and new followers show up here.", style = LvType.small.copy(color = c.grey))
            } else {
                if (threads.isNotEmpty()) {
                    BasicText("Messages", style = LvType.label.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                    for (x in threads.take(6)) {
                        val uid = x.optString("uid")
                        val unseen = x.optInt("unseen")
                        Row2(onClick = { onOpenChat(uid) }) {
                            Avatar(uid, x.optString("name"), x.optString("photo"), 32)
                            Column(modifier = Modifier.weight(1f)) {
                                BasicText(
                                    x.optString("name").ifEmpty { "Learner" },
                                    style = LvType.label.copy(fontSize = 14.sp, color = c.ink, fontWeight = if (unseen > 0) FontWeight.SemiBold else FontWeight.Medium)
                                )
                                BasicText(
                                    (if (x.optBoolean("mine")) "You: " else "") + x.optString("last"),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = LvType.small.copy(color = c.grey)
                                )
                            }
                            BasicText(ago(x.optLong("at")) + (if (unseen > 0) " · $unseen" else ""), style = LvType.small.copy(color = c.grey))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                }
                if (notifs.isNotEmpty()) {
                    BasicText("Activity", style = LvType.label.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                    for (n in notifs) {
                        val what = when (n.optString("kind")) {
                            "like" -> "liked your post"
                            "comment" -> "commented on your post"
                            else -> "started following you"
                        }
                        val seen = n.optBoolean("seen")
                        Row(
                            modifier = Modifier.fillMaxWidth().lvClick(onClick = { onOpenUser(n.optString("actor")) }).padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BasicText(
                                n.optString("name").ifEmpty { "Someone" } + " " + what,
                                modifier = Modifier.weight(1f),
                                style = LvType.body.copy(fontSize = 14.sp, color = c.ink, fontWeight = if (seen) FontWeight.Normal else FontWeight.SemiBold)
                            )
                            BasicText(ago(n.optLong("at")), style = LvType.small.copy(color = c.grey))
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ chat

@Composable
fun ChatSheet(uid: String, onDismiss: () -> Unit, onOpenUser: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember(uid) { mutableStateOf("") }
    var photo by remember(uid) { mutableStateOf("") }
    var msgs by remember(uid) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var blocked by remember(uid) { mutableStateOf(false) }
    var loading by remember(uid) { mutableStateOf(true) }
    var failed by remember(uid) { mutableStateOf(false) }
    var draft by remember(uid) { mutableStateOf("") }
    var sending by remember(uid) { mutableStateOf(false) }
    val scroll = rememberScrollState()

    suspend fun load() {
        val r = CommunityApi.call(ctx, "GET", "/community/messages/$uid")
        if (r.ok) {
            name = r.json?.optString("name") ?: ""
            photo = r.json?.optString("photo") ?: ""
            msgs = objs(r.json?.optJSONArray("messages"))
            blocked = r.json?.optBoolean("blocked") ?: false
            failed = false
        } else failed = true
        loading = false
    }
    LaunchedEffect(uid) { load() }
    LaunchedEffect(msgs.size) { scroll.scrollTo(scroll.maxValue) }

    LvSheet(onDismiss = onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(modifier = Modifier.lvClick(onClick = { onOpenUser(uid) })) { Avatar(uid, name, photo, 36) }
            BasicText(name.ifEmpty { "Chat" }, style = LvType.title.copy(fontSize = 22.sp, color = c.ink), modifier = Modifier.lvClick(onClick = { onOpenUser(uid) }))
        }
        Column(modifier = Modifier.heightIn(max = 330.dp).verticalScroll(scroll).padding(top = 8.dp)) {
            if (loading) BasicText("Loading…", style = LvType.small.copy(color = c.grey))
            else if (failed) BasicText("Could not open this chat", style = LvType.small.copy(color = c.grey))
            else if (msgs.isEmpty()) BasicText("Say hello 👋", style = LvType.small.copy(color = c.grey))
            for (m in msgs) {
                val mine = m.optBoolean("mine")
                if (m.optString("kind") == "collab") {
                    Column(
                        modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth().background(c.chip, RoundedCornerShape(18.dp)).padding(12.dp)
                    ) {
                        BasicText("🤝 Collaboration request", style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                        BasicText(
                            (if (mine) "You asked to join " else "Wants to join ") + m.optString("ptitle").ifEmpty { "a project" },
                            style = LvType.small.copy(color = c.grey)
                        )
                        if (m.optString("body").isNotEmpty()) BasicText(m.optString("body"), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 4.dp))
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Box(
                            modifier = Modifier.widthIn(max = 300.dp).background(if (mine) c.pill else c.chip, RoundedCornerShape(16.dp)).padding(horizontal = 13.dp, vertical = 9.dp)
                        ) {
                            BasicText(m.optString("body"), style = LvType.body.copy(fontSize = 14.sp, color = if (mine) c.pillText else c.ink))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        if (blocked) {
            BasicText("You cannot message this person.", style = LvType.small.copy(color = c.grey))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    LvInput(value = draft, onValueChange = { if (it.length <= 1000) draft = it }, placeholder = "Write a message…", minHeight = 44.dp)
                }
                LvChip("Send", on = true, enabled = !sending && draft.isNotBlank(), onClick = {
                    val t = draft.trim()
                    if (t.isEmpty() || sending) return@LvChip
                    sending = true
                    scope.launch {
                        val r = CommunityApi.call(ctx, "POST", "/community/message", JSONObject().put("to", uid).put("body", t))
                        sending = false
                        if (r.ok) { draft = ""; load() }
                        else toast(ctx, when (r.error) {
                            "daily_limit" -> "Daily message limit reached"
                            "blocked" -> "You cannot message this person"
                            else -> "Could not send"
                        })
                    }
                })
            }
        }
    }
}

// ------------------------------------------------------------------ profile

@Composable
fun ProfileSheet(uid: String, myUid: String, onDismiss: () -> Unit, onOpenUser: (String) -> Unit, onMessage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by remember(uid) { mutableStateOf<JSONObject?>(null) }
    var userFailed by remember(uid) { mutableStateOf(false) }
    var retry by remember(uid) { mutableStateOf(0) }
    var tab by remember(uid) { mutableStateOf("posts") }
    var items by remember(uid) { mutableStateOf<List<JSONObject>>(emptyList()) }
    var next by remember(uid) { mutableStateOf<String?>(null) }
    var listBusy by remember(uid) { mutableStateOf(true) }
    var listFailed by remember(uid) { mutableStateOf(false) }
    var listPrivate by remember(uid) { mutableStateOf(false) }
    var trophies by remember(uid) { mutableStateOf("") }
    var followKind by remember(uid) { mutableStateOf<String?>(null) }
    var editing by remember(uid) { mutableStateOf(false) }
    var menu by remember(uid) { mutableStateOf(false) }
    var reporting by remember(uid) { mutableStateOf(false) }
    var more by remember(uid) { mutableStateOf(0) }

    LaunchedEffect(uid, retry) {
        userFailed = false
        val r = CommunityApi.call(ctx, "GET", "/community/user/$uid")
        if (r.ok) user = r.json else userFailed = true
        val t = CommunityApi.call(ctx, "GET", "/community/trophies/$uid")
        val tj = t.json
        if (t.ok && tj != null && !tj.optBoolean("private")) {
            val parts = ArrayList<String>()
            val y = objs(tj.optJSONArray("yearly")); val m = objs(tj.optJSONArray("monthly"))
            for (x in y.take(2)) parts.add("🥇 " + x.optString("year") + " " + x.optString("cat") + " winner")
            for (x in m.take(2)) parts.add("🏅 " + x.optString("month") + " " + x.optString("cat"))
            trophies = parts.joinToString(" · ")
        }
    }

    val locked: Boolean = user?.let { !it.optBoolean("show", true) || it.optBoolean("blockedByThem") } ?: false
    LaunchedEffect(user?.optString("uid"), tab, more) {
        if (user == null || locked) return@LaunchedEffect
        listBusy = true; listFailed = false
        val reset = more == 0 || items.isEmpty()
        val q = "/community/user/$uid/posts?tab=$tab" + (if (!reset && next != null) "&before=" + next else "")
        val r = CommunityApi.call(ctx, "GET", q)
        if (r.ok) {
            if (r.json?.optBoolean("private") == true) listPrivate = true
            else {
                val got = objs(r.json?.optJSONArray("items"))
                items = if (reset) got else items + got
                next = r.json?.optString("next")?.takeIf { it.isNotEmpty() && it != "null" }
            }
        } else listFailed = true
        listBusy = false
    }

    val u = user
    LvSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 600.dp).verticalScroll(rememberScrollState())) {
            if (u == null) {
                BasicText(if (userFailed) "Could not load this profile." else "Loading…", style = LvType.small.copy(color = c.grey))
                if (userFailed) { Spacer(Modifier.height(8.dp)); LvChip("Retry", onClick = { retry++ }) }
            } else {
                val mine = u.optBoolean("mine") || (myUid.isNotEmpty() && u.optString("uid") == myUid)
                val nm = u.optString("name").ifEmpty { "Learner" }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(u.optString("uid"), nm, u.optString("photo"), 72)
                    Spacer(Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (mine) {
                            LvChip("Edit profile", on = true, onClick = { editing = true })
                        } else {
                            val following = u.optBoolean("isFollowing")
                            LvChip(if (following) "Following" else "Follow", on = !following, onClick = {
                                scope.launch {
                                    val r = CommunityApi.call(ctx, "POST", "/community/follow", JSONObject().put("uid", u.optString("uid")))
                                    if (r.ok) {
                                        val on = r.json?.optBoolean("on") ?: false
                                        val cp = JSONObject(u.toString())
                                        cp.put("isFollowing", on)
                                        cp.put("followers", Math.max(0, u.optInt("followers") + if (on) 1 else -1))
                                        user = cp
                                        toast(ctx, if (on) "Following" else "Unfollowed")
                                    } else toast(ctx, "Could not follow, try again")
                                }
                            })
                            if (u.optBoolean("canMessage")) LvChip("Message", onClick = { onMessage(u.optString("uid")) })
                            LvChip("⋯", onClick = { menu = true })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                BasicText(nm, style = LvType.title.copy(fontSize = 24.sp, color = c.ink))
                BasicText("@" + u.optString("username"), style = LvType.small.copy(fontSize = 13.sp, color = c.grey))
                if (!locked && u.optString("bio").isNotEmpty()) BasicText(u.optString("bio"), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp))
                if (u.optBoolean("blocked")) BasicText("You blocked this profile.", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp))
                val meta = ArrayList<String>()
                if (u.optString("city").isNotEmpty()) meta.add("📍 " + u.optString("city"))
                if (u.optLong("joined") > 0L) meta.add("Joined " + joinedText(u.optLong("joined")))
                if (meta.isNotEmpty()) BasicText(meta.joinToString("   "), style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp))
                if (trophies.isNotEmpty()) BasicText(trophies, style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp))
                Row(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    BasicText(fmtN(u.optInt("followers")) + " followers", style = LvType.label.copy(fontSize = 13.sp, color = c.ink), modifier = Modifier.lvClick(onClick = { followKind = "followers" }))
                    BasicText(fmtN(u.optInt("following")) + " following", style = LvType.label.copy(fontSize = 13.sp, color = c.ink), modifier = Modifier.lvClick(onClick = { followKind = "following" }))
                    BasicText(fmtN(u.optInt("posts")) + " posts", style = LvType.label.copy(fontSize = 13.sp, color = c.grey))
                }
                Spacer(Modifier.height(12.dp))
                if (locked) {
                    BasicText(if (u.optBoolean("blockedByThem")) "This profile is not available." else "🔒 This profile is private.", style = LvType.small.copy(color = c.grey))
                } else {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val tabs = if (mine) listOf("posts", "replies", "media", "saved") else listOf("posts", "replies", "media")
                        for (t in tabs) LvChip(t.replaceFirstChar { it.uppercase() }, on = tab == t, onClick = { if (tab != t) { tab = t; items = emptyList(); next = null; more = 0; listPrivate = false } })
                    }
                    Spacer(Modifier.height(10.dp))
                    if (listPrivate) BasicText("🔒 This profile is private.", style = LvType.small.copy(color = c.grey))
                    else if (listFailed) {
                        BasicText("Could not load.", style = LvType.small.copy(color = c.grey))
                        Spacer(Modifier.height(6.dp)); LvChip("Retry", onClick = { more++ })
                    } else if (listBusy && items.isEmpty()) BasicText("Loading…", style = LvType.small.copy(color = c.grey))
                    else if (items.isEmpty()) {
                        BasicText(
                            when (tab) { "posts" -> "No posts yet."; "replies" -> "No replies yet."; "media" -> "No media posts yet."; else -> "Nothing saved yet." },
                            style = LvType.small.copy(color = c.grey)
                        )
                    } else {
                        for (p in items) {
                            if (tab == "replies") {
                                val pp = p.optJSONObject("post")
                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).background(c.card, RoundedCornerShape(18.dp)).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(12.dp)) {
                                    BasicText(p.optString("name").ifEmpty { "Learner" } + " · " + ago(p.optLong("at")), style = LvType.small.copy(color = c.grey))
                                    BasicText(p.optString("text"), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 4.dp))
                                    if (pp != null) BasicText(
                                        "On " + pp.optString("name").ifEmpty { "Learner" } + ": " + pp.optString("title").ifEmpty { pp.optString("text") },
                                        maxLines = 2, overflow = TextOverflow.Ellipsis, style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp)
                                    )
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).background(c.card, RoundedCornerShape(18.dp)).border(1.dp, c.line, RoundedCornerShape(18.dp)).padding(12.dp)) {
                                    BasicText(
                                        (if (p.optString("cname").isNotEmpty()) p.optString("cname") else p.optString("kind", "discussion").replaceFirstChar { it.uppercase() }) + " · " + ago(p.optLong("at")),
                                        style = LvType.small.copy(color = c.grey)
                                    )
                                    if (p.optString("title").isNotEmpty()) BasicText(p.optString("title"), style = LvType.title.copy(fontSize = 17.sp, color = c.ink), modifier = Modifier.padding(top = 3.dp))
                                    if (p.optString("text").isNotEmpty()) BasicText(p.optString("text"), maxLines = 4, overflow = TextOverflow.Ellipsis, style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 4.dp))
                                    BasicText("♥ " + p.optInt("likes") + "   💬 " + p.optInt("ncom"), style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                        if (next != null) { LvChip("Load more", onClick = { more++ }, enabled = !listBusy) }
                    }
                }
            }
        }
    }

    val fk = followKind
    if (fk != null) FollowListSheet(kind = fk, uid = uid, onDismiss = { followKind = null }, onOpenUser = { followKind = null; onOpenUser(it) })

    if (editing && u != null) {
        EditProfileSheet(u, onDismiss = { editing = false }, onSaved = { nm, bio, city, pub ->
            val cp = JSONObject(u.toString())
            cp.put("name", nm); cp.put("bio", bio); cp.put("city", city); cp.put("show", pub)
            user = cp
            editing = false
        })
    }
    if (menu && u != null) {
        LvSheet(onDismiss = { menu = false }) {
            BasicText(u.optString("name").ifEmpty { "This person" }, style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(12.dp))
            val wasBlocked = u.optBoolean("blocked")
            LvPill(if (wasBlocked) "Unblock" else "Block this person", onClick = {
                menu = false
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/block", JSONObject().put("uid", u.optString("uid")).put("unblock", wasBlocked))
                    if (r.ok) {
                        toast(ctx, if (wasBlocked) "Unblocked" else "Blocked")
                        val cp = JSONObject(u.toString()); cp.put("blocked", !wasBlocked); user = cp
                        if (!wasBlocked) onDismiss()
                    } else toast(ctx, "Could not do that, try again")
                }
            }, modifier = Modifier.fillMaxWidth(), secondary = true)
            Spacer(Modifier.height(8.dp))
            LvPill("Report profile", onClick = { menu = false; reporting = true }, modifier = Modifier.fillMaxWidth(), secondary = true)
            Spacer(Modifier.height(8.dp))
            LvPill("Close", onClick = { menu = false }, modifier = Modifier.fillMaxWidth(), secondary = true)
        }
    }
    if (reporting) ReportUserSheet(uid = uid, onDismiss = { reporting = false }, onDone = { reporting = false })
}

@Composable
private fun FollowListSheet(kind: String, uid: String, onDismiss: () -> Unit, onOpenUser: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var priv by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var users by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    LaunchedEffect(kind, uid) {
        val r = CommunityApi.call(ctx, "GET", "/community/$kind/$uid")
        if (r.ok) {
            if (r.json?.optBoolean("private") == true) priv = true else users = objs(r.json?.optJSONArray("users"))
        } else failed = true
        loading = false
    }
    LvSheet(onDismiss = onDismiss) {
        BasicText(if (kind == "followers") "Followers" else "Following", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (loading) BasicText("Loading…", style = LvType.small.copy(color = c.grey))
            else if (failed) BasicText("Could not load", style = LvType.small.copy(color = c.grey))
            else if (priv) BasicText("This profile is private.", style = LvType.small.copy(color = c.grey))
            else if (users.isEmpty()) BasicText(if (kind == "followers") "No followers yet." else "Not following anyone yet.", style = LvType.small.copy(color = c.grey))
            else for (x in users) {
                Row2(onClick = { onOpenUser(x.optString("uid")) }) {
                    Avatar(x.optString("uid"), x.optString("name"), x.optString("photo"), 34)
                    Column(modifier = Modifier.weight(1f)) {
                        BasicText(x.optString("name").ifEmpty { "Learner" }, style = LvType.label.copy(fontSize = 14.sp, color = c.ink))
                        if (x.optString("username").isNotEmpty()) BasicText("@" + x.optString("username"), style = LvType.small.copy(color = c.grey))
                    }
                }
            }
        }
    }
}

@Composable
private fun EditProfileSheet(u: JSONObject, onDismiss: () -> Unit, onSaved: (String, String, String, Boolean) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(u.optString("name")) }
    var bio by remember { mutableStateOf(u.optString("bio")) }
    var city by remember { mutableStateOf(u.optString("city")) }
    var pub by remember { mutableStateOf(u.optBoolean("show", true)) }
    var busy by remember { mutableStateOf(false) }
    LvSheet(onDismiss = onDismiss) {
        BasicText("Edit profile", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        Spacer(Modifier.height(10.dp))
        LvInput(value = name, onValueChange = { if (it.length <= 40) name = it }, placeholder = "Name")
        Spacer(Modifier.height(8.dp))
        LvInput(value = bio, onValueChange = { if (it.length <= 160) bio = it }, placeholder = "Bio", singleLine = false, minHeight = 80.dp)
        Spacer(Modifier.height(8.dp))
        LvInput(value = city, onValueChange = { if (it.length <= 40) city = it }, placeholder = "City")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LvChip("Public profile", on = pub, onClick = { pub = true })
            LvChip("Private", on = !pub, onClick = { pub = false })
        }
        Spacer(Modifier.height(14.dp))
        LvPill(if (busy) "Saving…" else "Save", enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
            val nm = name.trim()
            if (nm.isEmpty()) { toast(ctx, "Name cannot be empty"); return@LvPill }
            busy = true
            scope.launch {
                val r = CommunityApi.call(ctx, "POST", "/community/profile", JSONObject().put("name", nm).put("bio", bio.trim()).put("city", city.trim()).put("public", pub))
                busy = false
                if (r.ok) { toast(ctx, "Profile updated"); onSaved(nm, bio.trim(), city.trim(), pub) } else toast(ctx, "Could not save, try again")
            }
        })
    }
}
