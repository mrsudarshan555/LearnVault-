package com.learnvault.app

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** App-wide UI state, loaded from Prefs. Sign-up is stored only on this phone (no server yet). */
object UiState {
    var signedIn by mutableStateOf(false); var onboarded by mutableStateOf(false)
    var name by mutableStateOf(""); var email by mutableStateOf(""); var format by mutableStateOf("pdf")
    fun load(c: android.content.Context) { signedIn = Prefs.bool(c, "signed"); onboarded = Prefs.bool(c, "onb"); name = Prefs.str(c, "name"); email = Prefs.str(c, "email"); format = Prefs.str(c, "fmt", "pdf") }
}

@Composable fun Logo(size: Int = 36) = Image(painterResource(R.drawable.logo), null, Modifier.size(size.dp).clip(RoundedCornerShape((size * .22f).dp)))

@Composable fun SignUp() {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }; var email by remember { mutableStateOf("") }
    fun finish(n: String, e: String) { UiState.name = n; UiState.email = e; UiState.signedIn = true; Prefs.setBool(ctx, "signed", true); Prefs.setStr(ctx, "name", n); Prefs.setStr(ctx, "email", e) }
    Column(Modifier.fillMaxSize().padding(24.dp).statusBarsPadding(), verticalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically) { Logo(); Spacer(Modifier.width(8.dp)); Text("LearnVault", fontFamily = Serif, fontSize = 20.sp) }
        Hero()
        Column {
            Text("Create your account", fontFamily = Serif, fontSize = 22.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Your name") }, singleLine = true, shape = RoundedCornerShape(20.dp))
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true, shape = RoundedCornerShape(20.dp))
            Spacer(Modifier.height(14.dp))
            Pill("Sign up", Modifier.fillMaxWidth(), enabled = name.isNotBlank() && email.contains("@")) { finish(name.trim(), email.trim()) }
            TextButton({ finish("Learner", "") }, Modifier.align(Alignment.CenterHorizontally)) { Text("Skip for now", color = T.Grey) }
            Text("Your details stay on this phone. Google and Apple sign-in need a server and come later.", color = T.Grey, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun Onboarding() {
    val ctx = LocalContext.current
    var outLang by remember { mutableStateOf(Langs.current(ctx).code) }
    var page by remember { mutableStateOf(0) }; var goal by remember { mutableStateOf(Prefs.goal(ctx)) }
    Column(Modifier.fillMaxSize().padding(24.dp).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) { Logo(); Spacer(Modifier.width(8.dp)); Text("LearnVault", fontFamily = Serif, fontSize = 20.sp) }
            if (page < 3) Surface(Modifier.clip(RoundedCornerShape(50)).clickable { page = 3 }, color = Color.White, shape = RoundedCornerShape(50), shadowElevation = 2.dp) { Text("Skip", Modifier.padding(horizontal = 18.dp, vertical = 9.dp), fontSize = 13.sp) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
            when (page) {
                0 -> { Spacer(Modifier.height(10.dp)); WelcomeCards(); Spacer(Modifier.height(24.dp)); Hero() }
                1 -> {
                    Text("Your learning goal", fontFamily = Serif, fontSize = 32.sp)
                    Text("We use it to decide which videos are Useful, Okay or Useless for you.", color = T.Grey, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 20.dp))
                    OutlinedTextField(goal, { goal = it }, Modifier.fillMaxWidth(), placeholder = { Text("What are you trying to learn?") }, singleLine = true, shape = RoundedCornerShape(20.dp))
                    FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("UPSC", "Coding", "Video editing", "English", "Stock market").forEach { Chip(it, goal == it) { goal = it } }
                    }
                }
                2 -> {
                    Text("How should your notes look?", fontFamily = Serif, fontSize = 32.sp, lineHeight = 36.sp)
                    Text("Pick one. You can export the others any time.", color = T.Grey, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Formats.all.forEach { (k, n) -> Chip(n, UiState.format == k) { UiState.format = k } } }
                    Spacer(Modifier.height(16.dp)); Text("Preview (demo)", color = T.Grey, fontSize = 12.sp); Spacer(Modifier.height(6.dp))
                    Crossfade(UiState.format, label = "preview") { FormatPreview(it) }
                    Spacer(Modifier.height(22.dp))
                    Text("Which language should your notes be in?", fontFamily = Serif, fontSize = 22.sp, lineHeight = 26.sp)
                    Text("PDF, article and summaries will be written in this language. \"Same as video\" follows whatever you watch.", color = T.Grey, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                    LangChips(outLang) { outLang = it; Langs.set(ctx, it) }
                }
                else -> Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Orb(110); Spacer(Modifier.height(8.dp)); Text("Your privacy promise", fontFamily = Serif, fontSize = 30.sp)
                    Text("LearnVault listens to the sound your phone plays, turns it into text on your phone, and throws the sound away. Audio is never saved or uploaded.",
                        color = T.Grey, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.Center) {
            repeat(4) { i -> Box(Modifier.padding(horizontal = 3.dp).height(6.dp).width(if (i == page) 26.dp else 6.dp).clip(RoundedCornerShape(6.dp)).background(if (i == page) T.Ink else Color(0xFFD0CCC8))) }
        }
        Pill(listOf("Get started", "Continue", "Continue", "I understand")[page], Modifier.fillMaxWidth()) {
            if (page == 1) Prefs.setGoal(ctx, goal)
            if (page == 2) Prefs.setStr(ctx, "fmt", UiState.format)
            if (page < 3) page++ else { Prefs.setStr(ctx, "fmt", UiState.format); Prefs.setBool(ctx, "onb", true); UiState.onboarded = true }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun LangChips(selected: String, onPick: (String) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Langs.all.forEach { Chip(it.label, selected == it.code) { onPick(it.code) } } }

@Composable fun Chip(text: String, on: Boolean, onClick: () -> Unit) = Surface(
    Modifier.clip(RoundedCornerShape(50)).clickable { onClick() }, shape = RoundedCornerShape(50), color = if (on) T.Orange else Color.White,
    shadowElevation = 1.dp) { Text(text, Modifier.padding(horizontal = 16.dp, vertical = 9.dp), fontSize = 13.sp, color = if (on) Color.White else T.Ink) }

@Composable fun Orb(size: Int) {
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "orb")
    val s by pulse.animateFloat(.94f, 1.06f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(1600), androidx.compose.animation.core.RepeatMode.Reverse), label = "s")
    Box(Modifier.size(size.dp).graphicsLayer(scaleX = s, scaleY = s).background(Brush.radialGradient(listOf(Color(0xFFFFB27A), Color(0x99FFD9C0), Color.Transparent)), CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size((size * .45f).dp).background(Brush.linearGradient(listOf(Color(0xFFFFA45C), T.Orange)), CircleShape), contentAlignment = Alignment.Center) { Text("✦", color = Color.White, fontSize = (size * .22f).sp) }
    }
}

@Composable fun WelcomeCards() = Box(Modifier.fillMaxWidth().height(250.dp)) {
    GlassCard(Modifier.width(250.dp).align(Alignment.TopStart)) {
        Text("Your Video Mix", fontFamily = Serif, fontSize = 20.sp); Text("This week", color = T.Grey, fontSize = 12.sp)
        listOf("Useful" to .62f to T.Good, "Okay" to .3f to T.Medium, "Useless" to .18f to T.Bad).forEach { (p, c) ->
            Spacer(Modifier.height(8.dp)); Text(p.first, fontSize = 11.sp, color = T.Grey)
            Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFEFEDEB))) { Box(Modifier.fillMaxWidth(p.second).fillMaxHeight().background(c)) }
        }
    }
    GlassCard(Modifier.width(230.dp).align(Alignment.BottomEnd)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Note · UPSC", color = T.Grey, fontSize = 12.sp); Text("🔖") }
        Text("Polity – Fundamental Rights", fontFamily = Serif, fontSize = 19.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

/** Demo of what each notes format looks like. */
@Composable fun FormatPreview(fmt: String) {
    val mono = FontFamily.Monospace
    when (fmt) {
        "pdf" -> GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) { Logo(24); Spacer(Modifier.width(8.dp)); Text("LearnVault", fontFamily = Serif, fontSize = 18.sp) }
            Text("Saturday, 14 November 2026", color = T.Grey, fontSize = 11.sp)
            Text("Learning score 72%", fontFamily = Serif, fontSize = 22.sp, color = T.Orange, modifier = Modifier.padding(top = 6.dp))
            Text("9:12 AM · Polity – Fundamental Rights", fontFamily = Serif, fontSize = 15.sp, modifier = Modifier.padding(top = 8.dp))
            Text("USEFUL · about a minute", color = T.Good, fontSize = 10.sp)
            Text("Articles 14 to 18 give equality. Article 19 lists six freedoms.", fontSize = 12.sp, color = Color.DarkGray)
            Text("Page 1 of 1", fontSize = 9.sp, color = T.Soft, modifier = Modifier.align(Alignment.End))
        }
        "md" -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF1E1E1E)).padding(16.dp)) {
            Text("# LearnVault · 14 November\n**72%** · 14 videos\n\n## 9:12 AM · Polity\n`Useful` · about a minute\n\nArticles 14 to 18 give equality.\n- Article 19: six freedoms\n- Article 21: life and liberty", fontFamily = mono, fontSize = 12.sp, color = Color(0xFFE6E6E6), lineHeight = 18.sp)
        }
        "html" -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFFFFE7D0), Color(0xFFDCEBFA)))).padding(16.dp)) {
            Text("LearnVault", fontFamily = Serif, fontSize = 26.sp)
            Row(Modifier.padding(vertical = 6.dp)) { Surface(shape = RoundedCornerShape(50), color = T.Orange) { Text("Learning score 72%", Modifier.padding(horizontal = 12.dp, vertical = 3.dp), color = Color.White, fontSize = 11.sp) } }
            Surface(shape = RoundedCornerShape(18.dp), color = Color.White) { Column(Modifier.padding(12.dp)) {
                Surface(shape = RoundedCornerShape(50), color = T.Good) { Text("Useful", Modifier.padding(horizontal = 8.dp, vertical = 1.dp), color = Color.White, fontSize = 10.sp) }
                Text("Polity – Fundamental Rights", fontFamily = Serif, fontSize = 17.sp); Text("Equality first, then the six freedoms.", fontSize = 12.sp, color = Color.DarkGray) } }
            Text("A web page you open in any browser, share as a link or print.", fontSize = 11.sp, color = T.Grey, modifier = Modifier.padding(top = 8.dp))
        }
        else -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFFF2F1F0)).padding(16.dp)) {
            Text("LearnVault · 14 November\n72% · 14 videos\n\n9:12 AM · Polity\nUseful · about a minute\nArticles 14 to 18 give equality.", fontFamily = mono, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}
