package app.learnvault.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import app.learnvault.data.CommunityApi
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.launch
import org.json.JSONObject

/*
 * Community part 2b: communities (list, header with Join/Leave/Delete, create), the menu drawer and report-user.
 * Routes (same as community2.js): GET /community/list, GET /community/c/:id, POST /community/join, POST /community/create,
 * DELETE /community/c/:id, POST /community/report-user.
 */

private fun members(n: Int): String = n.toString() + (if (n == 1) " member" else " members")

/** The "Communities" page: All posts card, your communities, popular communities, New community. */
@Composable
fun CommunitiesList(comms: List<JSONObject>, wait: Int, onOpen: (String) -> Unit, onAll: () -> Unit, onNew: () -> Unit) {
    val c = LvTheme.colors
    val joined = comms.filter { it.optBoolean("joined") }
    val others = comms.filter { !it.optBoolean("joined") }
    GCard {
        BasicText("Everyone", style = LvType.small.copy(color = c.grey))
        BasicText("All posts", style = LvType.title.copy(fontSize = 22.sp, color = c.ink), modifier = Modifier.padding(top = 2.dp))
        BasicText("See what everyone is sharing, across all communities.", style = LvType.body.copy(fontSize = 14.sp, color = c.grey), modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        LvPill("Open", onClick = onAll, modifier = Modifier.fillMaxWidth().height(46.dp))
    }
    if (joined.isNotEmpty()) {
        BasicText("Your communities", style = LvType.title.copy(fontSize = 20.sp, color = c.ink), modifier = Modifier.padding(start = 4.dp, top = 24.dp))
        for (x in joined) CommunityCard(x, onOpen)
    }
    BasicText(if (joined.isNotEmpty()) "Popular communities" else "Communities", style = LvType.title.copy(fontSize = 20.sp, color = c.ink), modifier = Modifier.padding(start = 4.dp, top = 24.dp))
    if (others.isEmpty()) {
        GCard { BasicText(if (comms.isEmpty()) "No communities yet. Create the first one." else "You have joined every community.", style = LvType.small.copy(color = c.grey)) }
    } else for (x in others) CommunityCard(x, onOpen)
    Spacer(Modifier.height(14.dp))
    LvPill("＋ New community", onClick = onNew, modifier = Modifier.fillMaxWidth().height(46.dp), secondary = true)
    if (wait > 0) BasicText("You can create a community after " + Math.ceil(wait / 86400000.0).toInt() + " more day(s).", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp, start = 4.dp))
}

@Composable
private fun CommunityCard(x: JSONObject, onOpen: (String) -> Unit) {
    val c = LvTheme.colors
    val name = x.optString("name")
    GCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(name, name, "", 42)
            Column(modifier = Modifier.weight(1f)) {
                BasicText(members(x.optInt("n")) + (if (x.optBoolean("joined")) " · Joined ✓" else ""), style = LvType.small.copy(color = c.grey))
                BasicText(name, style = LvType.title.copy(fontSize = 18.sp, color = c.ink), modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (x.optString("about").isNotEmpty()) BasicText(x.optString("about"), style = LvType.body.copy(fontSize = 14.sp, color = c.grey), modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(10.dp))
        LvPill("Open", onClick = { onOpen(x.optString("id")) }, modifier = Modifier.fillMaxWidth().height(46.dp))
    }
}

/** Header of one open community. onChanged gets the updated community (after Join / Leave). */
@Composable
fun CommunityHeader(cur: JSONObject, onBack: () -> Unit, onChanged: (JSONObject) -> Unit, onDeleted: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    val joined = cur.optBoolean("joined")
    GCard {
        BasicText("← All communities", style = LvType.label.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.lvClick(onClick = onBack))
        BasicText(cur.optString("name"), style = LvType.title.copy(fontSize = 24.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp))
        BasicText(
            members(cur.optInt("n")) + (if (cur.optString("owner").isNotEmpty()) " · by " + cur.optString("owner") else ""),
            style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 2.dp)
        )
        if (cur.optString("about").isNotEmpty()) BasicText(cur.optString("about"), style = LvType.body.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.padding(top = 8.dp))
        if (cur.optString("rules").isNotEmpty()) {
            BasicText("Rules", style = LvType.strong.copy(fontSize = 13.sp, color = c.ink), modifier = Modifier.padding(top = 10.dp))
            BasicText(cur.optString("rules"), style = LvType.body.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip(if (joined) "Leave" else "Join", on = !joined, onClick = {
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/join", JSONObject().put("id", cur.optString("id")))
                    if (r.ok) {
                        val cp = JSONObject(cur.toString())
                        val j = r.json?.optBoolean("joined") ?: !joined
                        cp.put("joined", j)
                        cp.put("n", r.json?.optInt("n", cur.optInt("n")) ?: cur.optInt("n"))
                        toast(ctx, if (j) "Joined" else "Left")
                        onChanged(cp)
                    } else toast(ctx, "Could not do that, try again")
                }
            })
            if (cur.optBoolean("mine")) LvChip("Delete", onClick = { confirmDelete = true })
        }
    }
    if (confirmDelete) {
        LvSheet(onDismiss = { confirmDelete = false }) {
            BasicText("Delete this community?", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(6.dp))
            BasicText("Members are removed. Posts stay but leave the community.", style = LvType.body.copy(fontSize = 14.sp, color = c.grey))
            Spacer(Modifier.height(14.dp))
            LvPill("Delete", onClick = {
                confirmDelete = false
                scope.launch {
                    val r = CommunityApi.call(ctx, "DELETE", "/community/c/" + cur.optString("id"))
                    if (r.ok) { toast(ctx, "Deleted"); onDeleted() } else toast(ctx, "Could not delete")
                }
            }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            LvPill("Cancel", onClick = { confirmDelete = false }, modifier = Modifier.fillMaxWidth(), secondary = true)
        }
    }
}

@Composable
fun NewCommunitySheet(wait: Int, onDismiss: () -> Unit, onCreated: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    var rules by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    LvSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
            BasicText("New community", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
            Spacer(Modifier.height(10.dp))
            LvInput(value = name, onValueChange = { if (it.length <= 30) name = it }, placeholder = "Name (3 to 30 letters or numbers)")
            Spacer(Modifier.height(8.dp))
            LvInput(value = about, onValueChange = { if (it.length <= 200) about = it }, placeholder = "What is it about?")
            Spacer(Modifier.height(8.dp))
            LvInput(value = rules, onValueChange = { if (it.length <= 500) rules = it }, placeholder = "Rules, one per line", singleLine = false, minHeight = 84.dp, maxLines = 6)
            Spacer(Modifier.height(14.dp))
            LvPill(if (busy) "Creating…" else "Create", enabled = !busy, modifier = Modifier.fillMaxWidth(), onClick = {
                if (wait > 0) { toast(ctx, "You can create a community after " + Math.ceil(wait / 86400000.0).toInt() + " more day(s)"); return@LvPill }
                busy = true
                scope.launch {
                    val r = CommunityApi.call(ctx, "POST", "/community/create", JSONObject().put("name", name.trim()).put("about", about.trim()).put("rules", rules.trim()))
                    busy = false
                    if (r.ok) { toast(ctx, "Community created"); onCreated() }
                    else toast(ctx, when (r.error) {
                        "name_taken" -> "This name is taken"
                        "too_new" -> "New accounts must wait 3 days"
                        "bad_name" -> "Name: 3 to 30 letters or numbers"
                        "limit" -> "You can create up to 3 communities"
                        else -> "Could not create"
                    })
                }
            })
        }
    }
}

/** The menu of the Community tab. Projects, Champions and Tools are part 3 and are marked "Soon". */
@Composable
fun CommunityDrawer(inCommunities: Boolean, extraTab: String, onExtra: (String) -> Unit, onDismiss: () -> Unit, onCommunities: () -> Unit, onFeed: () -> Unit, onFilter: (String) -> Unit, onMyProfile: () -> Unit, currentFilter: String) {
    val c = LvTheme.colors
    val flt = listOf("all" to "All", "following" to "Following", "discussion" to "Discussions", "question" to "Questions", "poll" to "Polls", "showcase" to "Showcase", "joined" to "My communities", "saved" to "Saved", "mine" to "My posts")
    @Composable
    fun item(icon: String, label: String, on: Boolean, soon: Boolean, onClick: () -> Unit) {
        Row(
            modifier = Modifier.fillMaxWidth().lvClick(enabled = !soon, onClick = onClick).padding(horizontal = 6.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon.isNotEmpty()) LvIcon(icon, size = 20.dp, tint = if (soon) c.grey else c.ink) else Spacer(Modifier.size(20.dp))
            BasicText(label, modifier = Modifier.weight(1f), style = LvType.label.copy(fontSize = 15.sp, color = if (soon) c.grey else c.ink))
            if (soon) BasicText("Soon", style = LvType.small.copy(color = c.grey))
            else if (on) BasicText("✓", style = LvType.small.copy(color = c.orange))
        }
    }
    val hostView = LocalView.current.rootView
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val inner = LocalView.current
        val window = (inner.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.let {
                it.setDimAmount(0f)
                app.learnvault.ui.components.lvFullWindow(it, inner, hostView)
                it.statusBarColor = android.graphics.Color.TRANSPARENT
                it.navigationBarColor = android.graphics.Color.TRANSPARENT
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    it.isStatusBarContrastEnforced = false
                    it.isNavigationBarContrastEnforced = false
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().background(Color(0x61000000))
                    .clickable(onClick = onDismiss)
            )
            Column(
                modifier = Modifier.fillMaxHeight().fillMaxWidth(0.82f).widthIn(max = 330.dp)
                    .statusBarsPadding().navigationBarsPadding().background(c.base, RectangleShape)
                    .padding(start = 14.dp, end = 14.dp, top = 16.dp, bottom = 14.dp)
            ) {
                BasicText("Community", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Spacer(Modifier.height(6.dp))
                    BasicText("Browse", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(start = 6.dp, top = 8.dp))
                    item("c_users", "Communities", inCommunities && extraTab.isEmpty(), false, onCommunities)
                    item("home", "Home feed", !inCommunities && extraTab.isEmpty(), false, onFeed)
                    item("c_proj", "Projects", extraTab == "proj", false, { onExtra("proj") })
                    item("c_cup", "Champions", extraTab == "champ", false, { onExtra("champ") })
                    item("c_tool", "Tools", extraTab == "tools", false, { onExtra("tools") })
                    BasicText("Feed", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(start = 6.dp, top = 12.dp))
                    for (f in flt) item("", f.second, !inCommunities && extraTab.isEmpty() && currentFilter == f.first, false, { onFilter(f.first) })
                    BasicText("You", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(start = 6.dp, top = 12.dp))
                    item("c_user", "My profile", false, false, onMyProfile)
                }
            }
        }
    }
}

@Composable
fun ReportUserSheet(uid: String, onDismiss: () -> Unit, onDone: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val reasons = listOf("Spam or fake account", "Harassment or abuse", "Hate speech", "Impersonation", "Something else")
    LvSheet(onDismiss = onDismiss) {
        BasicText("Report profile", style = LvType.title.copy(fontSize = 22.sp, color = c.ink))
        BasicText("Why are you reporting this profile?", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
        for (r in reasons) {
            LvPill(r, secondary = true, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp), onClick = {
                scope.launch {
                    val res = CommunityApi.call(ctx, "POST", "/community/report-user", JSONObject().put("uid", uid).put("reason", r))
                    if (res.ok) { toast(ctx, "Report sent. Thank you"); onDone() } else toast(ctx, "Could not send, try again")
                }
            })
        }
    }
}
