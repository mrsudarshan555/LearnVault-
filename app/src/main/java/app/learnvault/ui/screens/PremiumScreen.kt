package app.learnvault.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Billing
import app.learnvault.Store
import app.learnvault.data.CommunityApi
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * "Plan & usage" (p6PlanPage of the old page): crown orb, credits left with the usage bar, what a credit buys, Free vs Premium,
 * the four plans (Yearly / Monthly / Weekly / Pro), Invite a friend, Where the count lives. Data from GET /community/usage.
 */

private fun planName(k: String): String = when (k) { "year" -> "Yearly"; "pro" -> "Pro"; "week" -> "Weekly"; else -> "Monthly" }

private fun findAct(c: Context): Activity? {
    var x: Context? = c
    while (x is ContextWrapper) { if (x is Activity) return x; x = x.baseContext }
    return null
}

@Composable
private fun Gl(text: String) {
    BasicText(text, style = LvType.small.copy(fontSize = 13.sp, color = LvTheme.colors.grey), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp))
}

/** the old "pill" button, in its quiet form (chip background, hairline border, no shadow) or the solid form */
@Composable
private fun PillBtn(text: String, quiet: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LvTheme.colors
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = modifier.height(56.dp).lvClick(onClick = onClick)
            .then(if (quiet) Modifier else Modifier.shadow(8.dp, shape, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000)))
            .background(if (quiet) c.chip else c.pill, shape)
            .then(if (quiet) Modifier.border(1.dp, c.line, shape) else Modifier),
        contentAlignment = Alignment.Center
    ) { BasicText(text, style = LvType.label.copy(fontSize = 16.sp, color = if (quiet) c.ink else c.pillText)) }
}

@Composable
fun PremiumScreen(onBack: () -> Unit, onPage: (String) -> Unit = {}) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Repo.state.collectAsState()
    var usage by remember { mutableStateOf<JSONObject?>(null) }
    var checking by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var friendCode by remember { mutableStateOf("") }

    // Play billing. Its "page" callback is the old JS call lvPurchased('plan', on); here it updates the app state instead.
    val billing = remember {
        val act = findAct(ctx)
        if (act == null) null else Billing(act, Store(ctx), { js ->
            val m = Regex("lvPurchased\\(\\s*['\"]([a-z]+)['\"]\\s*,\\s*(true|false)").find(js)
            if (m != null) {
                val plan = m.groupValues[1]
                val on = m.groupValues[2] == "true"
                Repo.update { st -> st.copy(prem = on, plan = if (on && plan != "free") plan else st.plan) }
                reload++
            }
        }, { msg -> android.os.Handler(android.os.Looper.getMainLooper()).post { toast(ctx, msg) } })
    }

    LaunchedEffect(reload) {
        checking = true
        val r = CommunityApi.call(ctx, "GET", "/community/usage")
        if (r.ok) usage = r.json
        checking = false
    }

    val u = usage ?: JSONObject()
    val cr = u.optJSONObject("credits")
    val limit = cr?.optInt("limit") ?: 0
    val used = cr?.optInt("used") ?: 0
    val left = cr?.optInt("left") ?: 0
    val pct = if (cr != null && limit > 0) minOf(100, Math.round(100f * used / limit)) else 0
    val resetsAt = u.optLong("resetsAt", 0L)
    val resetText = if (resetsAt > 0L) SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(resetsAt)) else "midnight"
    val planUntil = u.optLong("planUntil", 0L)
    val now = System.currentTimeMillis()
    val expiry = if (planUntil > now) SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(planUntil)) else ""
    val soon = planUntil > now && planUntil - now < 3 * 86400000L
    val pName = if (state.prem) planName(state.plan) else "Free"

    LvScreen {
        Row(Modifier.fillMaxWidth().padding(bottom = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LvCircleButton("back", onBack, description = "Back")
            BasicText("Plan & usage", style = LvType.title.copy(fontSize = 28.sp, color = c.ink), modifier = Modifier.weight(1f))
        }

        // hero: crown orb, "Plan &" / "usage", one line
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(128.dp).clip(CircleShape)
                        .background(Brush.radialGradient(0f to Color(0xFFFFA08A), 0.83f to Color(0xFFFFD6C6), 1f to Color.Transparent))
                )
                LvIcon("crown", size = 34.dp, tint = Color.White)
            }
            BasicText("Plan &", style = LvType.title.copy(fontSize = 30.sp, lineHeight = 34.5.sp, color = c.soft, textAlign = TextAlign.Center))
            BasicText("usage", style = LvType.title.copy(fontSize = 30.sp, lineHeight = 34.5.sp, color = c.ink, textAlign = TextAlign.Center))
            BasicText(
                "One simple credit scale. No surprise bill.",
                style = LvType.body.copy(fontSize = 13.sp, color = c.grey, textAlign = TextAlign.Center),
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 16.dp)
            )
        }

        // credits card
        LvCard(padding = 16.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column {
                    BasicText("$pName plan", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(bottom = 4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        BasicText(if (cr != null) left.toString() else "—", style = LvType.title.copy(fontSize = 34.sp, lineHeight = 34.sp, color = c.ink))
                        BasicText(" credits left", style = LvType.body.copy(fontSize = 14.sp, color = c.grey))
                    }
                }
                BasicText(
                    (if (cr != null) "$used / $limit used" else if (checking) "Checking…" else "Not available") + "\nresets at $resetText",
                    style = LvType.small.copy(fontSize = 12.sp, color = c.grey, textAlign = TextAlign.End)
                )
            }
            Box(Modifier.fillMaxWidth().padding(top = 14.dp).height(9.dp).clip(RoundedCornerShape(99.dp)).background(c.bar)) {
                Box(Modifier.fillMaxWidth(pct / 100f).height(9.dp).clip(RoundedCornerShape(99.dp)).background(Brush.horizontalGradient(listOf(Color(0xFFFFB06A), Color(0xFFFF7A1A)))))
            }
            val bonus = cr?.optInt("bonus") ?: 0
            if (bonus > 0) BasicText(
                "Includes +$bonus bonus credits today" + (if (u.optBoolean("welcome")) " · welcome week" else "") + (if (u.optBoolean("referralUsed")) " · referral month" else ""),
                style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 8.dp)
            )
            if (u.optBoolean("slow")) {
                Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(Color(0x1FE9A23B), RoundedCornerShape(26.dp)).border(1.dp, Color(0x59E9A23B), RoundedCornerShape(26.dp)).padding(horizontal = 12.dp, vertical = 10.dp)) {
                    BasicText("Slow mode is on", style = LvType.strong.copy(fontSize = 13.sp, color = c.ink))
                    BasicText("Replies may take longer and are shorter. New notes and PDFs need fresh credits.", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                }
            }
            if (pct >= 80) {
                val full = pct >= 100
                Column(Modifier.fillMaxWidth().padding(top = 12.dp).background(c.chip, RoundedCornerShape(26.dp)).border(1.dp, if (full) Color(0xFFE5484D) else Color(0xFFE9A23B), RoundedCornerShape(26.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                    BasicText(if (full) "Today’s credits are used" else "You have used $pct% of today’s credits", style = LvType.strong.copy(fontSize = 14.sp, color = if (full) Color(0xFFE5484D) else Color(0xFFB7791F)))
                    BasicText(
                        if (full) "AI answers now come slowly. Your notes, PDFs, revision and saved chats still work." else "A big PDF or a long YouTube note costs more. Save it for tomorrow if you can.",
                        style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 3.dp)
                    )
                }
            }
            if (expiry.isNotEmpty()) {
                BasicText(
                    (if (soon) "Renews or ends soon: " else "Paid until ") + expiry + ". Your notes, chats and memory stay even if the plan ends.",
                    style = LvType.small.copy(fontSize = 12.sp, color = if (soon) Color(0xFFB7791F) else c.grey), modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        Gl("What a credit buys")
        LvCard(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                listOf("Chat message" to "1", "Note or quiz" to "2", "PDF" to "3", "Long YouTube note" to "5", "Live talk" to "1 / minute").forEachIndexed { i, x ->
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        BasicText(x.first, style = LvType.body.copy(fontSize = 14.sp, color = c.ink))
                        BasicText(x.second, style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                    }
                }
            }
        }

        Gl("Free vs Premium")
        LvCard(padding = 0.dp) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Spacer(Modifier.weight(1f))
                    BasicText("Free", style = LvType.strong.copy(fontSize = 12.sp, color = c.soft, textAlign = TextAlign.Center), modifier = Modifier.width(74.dp))
                    BasicText("Premium", style = LvType.strong.copy(fontSize = 12.sp, color = c.soft, textAlign = TextAlign.Center), modifier = Modifier.width(88.dp))
                }
                listOf(
                    Triple("AI credits / day", "100", "300–1,500"),
                    Triple("Heavy model for PDF / video", "Basic", "Bigger model"),
                    Triple("Daily PDF and tags", "Yes", "Yes"),
                    Triple("Live voice", "Included", "More time"),
                    Triple("Priority processing", "—", "Yes")
                ).forEach { x ->
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(x.first, style = LvType.body.copy(fontSize = 13.sp, color = c.ink), modifier = Modifier.weight(1f))
                        BasicText(x.second, style = LvType.body.copy(fontSize = 13.sp, color = c.ink, textAlign = TextAlign.Center), modifier = Modifier.width(74.dp))
                        BasicText(x.third, style = LvType.body.copy(fontSize = 13.sp, color = c.orange, textAlign = TextAlign.Center), modifier = Modifier.width(88.dp))
                    }
                }
            }
        }

        if (state.prem) {
            LvCard(modifier = Modifier.padding(top = 18.dp), padding = 16.dp) {
                BasicText("You are Premium ✦", style = LvType.title.copy(fontSize = 22.sp, color = c.ink, textAlign = TextAlign.Center), modifier = Modifier.fillMaxWidth())
                BasicText(planName(state.plan) + " plan" + (if (expiry.isNotEmpty()) " · $expiry" else ""), style = LvType.small.copy(fontSize = 12.sp, color = c.grey, textAlign = TextAlign.Center), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            PillBtn("Manage subscription", quiet = true, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast(ctx, "Open Google Play > Payments and subscriptions") }
            }
            PillBtn("Restore purchase", quiet = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { billing?.restore() ?: toast(ctx, "Restore works in the Android app") }
        } else {
            Column(Modifier.fillMaxWidth().padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    arrayOf("year", "Yearly", "₹799", "Best value · save 33% · 5× AI"),
                    arrayOf("month", "Monthly", "₹99", "3× AI · cancel anytime"),
                    arrayOf("week", "Weekly", "₹49", "UPI / Google Play · 2× AI"),
                    arrayOf("pro", "Pro", "₹299", "1 month · 15× AI · bigger model")
                ).forEach { p ->
                    val on = state.plan == p[0]
                    val shape = RoundedCornerShape(26.dp)
                    Row(
                        Modifier.fillMaxWidth().lvClick(onClick = { Repo.update { st -> st.copy(plan = p[0]) } })
                            .shadow(10.dp, shape, ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
                            .background(c.card, shape).border(1.5.dp, if (on) c.orange else c.line, shape)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            BasicText(p[1], style = LvType.label.copy(fontSize = 15.sp, color = c.ink))
                            BasicText(p[3], style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                        }
                        BasicText(p[2], style = LvType.title.copy(fontSize = 26.sp, color = c.ink))
                    }
                }
            }
            PillBtn("Continue with " + planName(state.plan), quiet = false, modifier = Modifier.fillMaxWidth().padding(top = 16.dp)) {
                billing?.buy(state.plan) ?: toast(ctx, "Buying works in the Android app")
            }
            BasicText(
                "Google Play is the working payment today. UPI for the weekly plan is being enabled; nothing is charged until it is live. Your plan starts only after Play confirms it.",
                style = LvType.small.copy(fontSize = 12.sp, lineHeight = 19.sp, color = c.grey, textAlign = TextAlign.Center),
                modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp)
            )
        }

        Gl("Invite a friend")
        LvCard(padding = 16.dp) {
            BasicText("Both of you get +40 credits a day for 30 days.", style = LvType.body.copy(fontSize = 14.sp, color = c.ink))
            val code = u.optString("referralCode")
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).background(c.chip, RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(16.dp)) {
                    BasicText(code, style = LvType.body.copy(fontSize = 15.sp, fontFamily = FontFamily.Monospace, color = c.ink), maxLines = 1)
                }
                Box(
                    Modifier.height(44.dp).lvClick(onClick = {
                        if (code.isBlank()) toast(ctx, "Code is not ready yet") else {
                            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("code", code))
                            toast(ctx, "Referral code copied")
                        }
                    }).shadow(8.dp, RoundedCornerShape(percent = 50), ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000)).background(c.pill, RoundedCornerShape(percent = 50)).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) { BasicText("Copy", style = LvType.label.copy(fontSize = 15.sp, color = c.pillText)) }
            }
            if (u.optBoolean("referralUsed")) {
                BasicText("A referral is already active on this account.", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 10.dp))
            } else {
                PillBtn("Share my link", quiet = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    if (code.isBlank()) toast(ctx, "Code is not ready yet") else {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, "LearnVault joins us: use my code $code and we both get extra credits. https://learnvault.app/r/$code")
                        try { ctx.startActivity(Intent.createChooser(send, "LearnVault").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast(ctx, "Link copied") }
                    }
                }
                Box(Modifier.fillMaxWidth().padding(top = 10.dp).background(c.chip, RoundedCornerShape(20.dp)).border(1.dp, c.line, RoundedCornerShape(20.dp)).padding(16.dp)) {
                    if (friendCode.isEmpty()) BasicText("Enter a friend’s code", style = LvType.body.copy(fontSize = 15.sp, color = c.grey))
                    BasicTextField(value = friendCode, onValueChange = { if (it.length <= 24) friendCode = it }, singleLine = true, textStyle = LvType.body.copy(fontSize = 15.sp, color = c.ink), cursorBrush = SolidColor(c.orange), modifier = Modifier.fillMaxWidth())
                }
                PillBtn("Add friend’s code", quiet = false, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    val v = friendCode.trim()
                    if (v.isEmpty()) toast(ctx, "Enter a friend’s code first") else scope.launch {
                        val r = CommunityApi.call(ctx, "POST", "/community/referral/redeem", JSONObject().put("code", v))
                        if (r.ok) { toast(ctx, "+40 credits a day for 30 days"); friendCode = ""; reload++ }
                        else toast(ctx, if (r.error == "already_referred") "This account already used a code" else "That code did not work")
                    }
                }
            }
        }

        Gl("Where the count lives")
        LvCard(padding = 14.dp) {
            BasicText(
                u.optString("where").ifBlank { "This phone and LearnVault’s server both keep counts. The server never stores your messages." },
                style = LvType.small.copy(fontSize = 12.sp, lineHeight = 19.sp, color = c.grey)
            )
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val shape = RoundedCornerShape(percent = 50)
                Box(Modifier.height(44.dp).lvClick(onClick = { reload++ }).background(c.chip, shape).border(1.dp, c.line, shape).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    BasicText("Refresh", style = LvType.label.copy(fontSize = 15.sp, color = c.ink))
                }
                BasicText("Resets at $resetText", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
            }
        }

        Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("Your chats, notes and memory are not deleted when a plan ends.", style = LvType.small.copy(fontSize = 12.sp, lineHeight = 19.sp, color = c.grey, textAlign = TextAlign.Center))
            Row {
                BasicText("Terms", style = LvType.small.copy(fontSize = 12.sp, color = c.grey, textDecoration = TextDecoration.Underline), modifier = Modifier.lvClick(onClick = { onPage("terms") }))
                BasicText(" · ", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                BasicText("Privacy", style = LvType.small.copy(fontSize = 12.sp, color = c.grey, textDecoration = TextDecoration.Underline), modifier = Modifier.lvClick(onClick = { onPage("privacy") }))
            }
        }
    }
}
