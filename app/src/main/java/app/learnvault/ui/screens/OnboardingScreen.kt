package app.learnvault.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.R
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import org.json.JSONObject

private val OB_LANGS = listOf(
    "Auto" to "Same as video",
    "Arabic" to "العربية",
    "Assamese" to "অসমীয়া",
    "Bengali" to "বাংলা",
    "Chinese" to "中文",
    "Dutch" to "Nederlands",
    "English" to "English",
    "Filipino" to "Filipino",
    "French" to "Français",
    "German" to "Deutsch",
    "Greek" to "Ελληνικά",
    "Gujarati" to "ગુજરાતી",
    "Hebrew" to "עברית",
    "Hindi" to "हिन्दी",
    "Hinglish" to "Hinglish",
    "Indonesian" to "Bahasa Indonesia",
    "Italian" to "Italiano",
    "Japanese" to "日本語",
    "Kannada" to "ಕನ್ನಡ",
    "Korean" to "한국어",
    "Malay" to "Bahasa Melayu",
    "Malayalam" to "മലയാളം",
    "Marathi" to "मराठी",
    "Nepali" to "नेपाली",
    "Odia" to "ଓଡ଼ିଆ",
    "Persian" to "فارسی",
    "Polish" to "Polski",
    "Portuguese" to "Português",
    "Punjabi" to "ਪੰਜਾਬੀ",
    "Russian" to "Русский",
    "Spanish" to "Español",
    "Swahili" to "Kiswahili",
    "Swedish" to "Svenska",
    "Tamil" to "தமிழ்",
    "Telugu" to "తెలుగు",
    "Thai" to "ไทย",
    "Turkish" to "Türkçe",
    "Ukrainian" to "Українська",
    "Urdu" to "اردو",
    "Vietnamese" to "Tiếng Việt"
)

private val OB_FORMATS = listOf(
    "PDF" to "A4 pages with headings and page numbers. Best for printing or sharing.",
    "Article" to "A clean web page. Opens in any browser.",
    "Markdown" to "Text with # headings. For Notion, Obsidian or GitHub.",
    "Plain text" to "Simple text that opens anywhere."
)

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    var page by remember { mutableStateOf(0) }
    var goal by remember { mutableStateOf(state.goal) }
    var lang by remember { mutableStateOf(state.cfgString("lang", "Auto")) }
    var picked by remember { mutableStateOf(state.cfgBool("lpk", false)) }
    var langOpen by remember { mutableStateOf(false) }
    var langQ by remember { mutableStateOf("") }
    var fmt by remember { mutableStateOf(state.cfgString("fmt", "PDF")) }
    var agree by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val langTitle = when (lang) {
        "Hindi" -> "गोपनीयता नीति और शर्तें"; "Hinglish" -> "Privacy Policy aur Terms"; else -> "Privacy Policy and Terms"
    }
    val chk = when (lang) {
        "Hindi" -> "मैंने गोपनीयता नीति और नियम व शर्तें पढ़ ली हैं और मैं उनसे सहमत हूँ।"
        "Hinglish" -> "Maine Privacy Policy aur Terms and Conditions padh li hain aur main unse sehmat hoon."
        else -> "I have read and agree to the Privacy Policy and the Terms and Conditions."
    }

    fun next() {
        error = ""
        if (page == 1) {
            if (goal.trim().isEmpty()) { error = "Write your learning goal to continue"; return }
            if (!picked) { error = "Choose the language for your notes"; return }
        }
        if (page < 2) { page++; return }
        if (!agree) { error = "Please tick the box to confirm you have read the Privacy Policy and Terms."; return }
        Repo.update { st ->
            st.copy(
                ob = true, goal = goal.trim().take(500), acc = maxOf(System.currentTimeMillis(), app.learnvault.LvPolicy.CHANGED_AT),
                cfg = JSONObject(st.cfg.toString()).put("lang", lang).put("lpk", true).put("fmt", fmt)
            )
        }
        toast(ctx, "Welcome to LearnVault")
        onDone()
    }

    Box(Modifier.fillMaxSize().background(c.base).statusBarsPadding()) {
        // soft corner colour, like .obblob
        Box(
            Modifier.fillMaxWidth().height(330.dp).background(
                Brush.radialGradient(
                    listOf(Color(0x55FFB48C), Color(0x33CEE2FA), Color.Transparent),
                    radius = 900f
                )
            )
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = 16.dp, bottom = 24.dp).navigationBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(
                    painterResource(R.drawable.splash_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(34.dp).width(34.dp)
                )
                BasicText("LearnVault", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink))
            }

            if (page == 0) {
                Column(Modifier.weight(1f)) {
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.fillMaxWidth().height(300.dp)) {
                        val mixShape = RoundedCornerShape(26.dp)
                        Box(
                            Modifier.align(Alignment.TopStart).padding(top = 24.dp).width(250.dp)
                                .shadow(10.dp, mixShape, ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
                                .clip(mixShape).background(c.card).border(1.dp, c.line, mixShape)
                        ) {
                            Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(Color.Transparent, Color(0x40FFD9C0)))))
                            Column(Modifier.padding(16.dp)) {
                                BasicText("Your Video Mix", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 20.sp, color = c.ink))
                                BasicText("This week", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(bottom = 12.dp))
                                val week = intArrayOf(0, 0, 0)
                                val total = (week[0] + week[1] + week[2]).coerceAtLeast(1)
                                listOf("Good", "Medium", "Useless").forEachIndexed { i, name ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        BasicText(name, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                                        BasicText(
                                            week[i].toString() + (if (week[i] == 1) " video" else " videos"),
                                            style = LvType.body.copy(fontSize = 11.sp, color = c.ink, fontWeight = FontWeight.Medium)
                                        )
                                    }
                                    Box(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp).height(5.dp).clip(RoundedCornerShape(9.dp)).background(c.bar)) {
                                        Box(Modifier.fillMaxWidth(week[i].toFloat() / total).height(5.dp).clip(RoundedCornerShape(9.dp)).background(listOf(c.gs, c.ms, c.us)[i]))
                                    }
                                }
                            }
                        }
                        LvCard(
                            modifier = Modifier.align(Alignment.TopEnd).padding(top = 190.dp).width(230.dp),
                            padding = 16.dp
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                BasicText("Note · UPSC", style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                                LvIcon("bm", size = 18.dp, tint = Color(0xFFFF7A1A))
                            }
                            BasicText("Polity – Fundamental Rights", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 19.sp, color = c.ink), modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val av = listOf(
                                    Color(0xFFFFB27A) to Color(0xFFFF7A1A),
                                    Color(0xFF9CCBFF) to Color(0xFF4F9DE8),
                                    Color(0xFFB8E3C8) to Color(0xFF2E9E5B)
                                )
                                Box(Modifier.width(64.dp).height(26.dp)) {
                                    listOf("A", "B", "C").forEachIndexed { i, ch ->
                                        Box(
                                            Modifier.offset(x = (i * 19).dp).size(26.dp).clip(RoundedCornerShape(percent = 50))
                                                .background(Brush.linearGradient(listOf(av[i].first, av[i].second)))
                                                .border(2.dp, c.card, RoundedCornerShape(percent = 50)),
                                            contentAlignment = Alignment.Center
                                        ) { BasicText(ch, style = LvType.strong.copy(fontSize = 11.sp, color = Color.White)) }
                                    }
                                }
                                BasicText("+243", style = LvType.body.copy(fontSize = 13.sp, color = c.ink))
                            }
                        }
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(top = 110.dp, end = 6.dp).size(46.dp)
                                .shadow(8.dp, RoundedCornerShape(percent = 50), ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
                                .clip(RoundedCornerShape(percent = 50)).background(c.card).border(1.dp, c.line, RoundedCornerShape(percent = 50)),
                            contentAlignment = Alignment.Center
                        ) { LvIcon("book", size = 22.dp, tint = c.ink) }
                    }
                    Spacer(Modifier.weight(1f))
                    BasicText(
                        "LearnVault",
                        style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 44.sp, color = c.soft, textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth()
                    )
                    BasicText(
                        "Whatever we saw and learned, count it and save the notes on your phone.",
                        style = LvType.body.copy(fontFamily = LvFonts.sans, fontSize = 18.sp, color = c.grey, lineHeight = 26.sp, textAlign = TextAlign.Center),
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp, start = 10.dp, end = 10.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                ) {
                    if (page == 1) {
                        BasicText("Your learning goal", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 30.sp, color = c.ink), modifier = Modifier.padding(top = 8.dp))
                        BasicText(
                            "We use it to decide which videos are Good, Medium or Useless for you. Write it to continue.",
                            style = LvType.body.copy(fontSize = 13.5.sp, color = c.grey, lineHeight = 20.sp),
                            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                        )
                        LvInput(goal, { goal = it }, placeholder = "What are you trying to learn?")
                        Spacer(Modifier.height(18.dp))
                        BasicText("Your notes", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 26.sp, color = c.ink))
                        BasicText("Pick a language and a format.", style = LvType.small.copy(color = c.grey), modifier = Modifier.padding(top = 4.dp))
                        BasicText("Language", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                        val cur = OB_LANGS.firstOrNull { it.first == lang } ?: OB_LANGS[0]
                        val pickShape = RoundedCornerShape(18.dp)
                        Row(
                            Modifier.fillMaxWidth()
                                .then(
                                    if (langOpen) Modifier.shadow(3.dp, pickShape, ambientColor = Color(0x2EFF8A4C), spotColor = Color(0x2EFF8A4C))
                                    else Modifier
                                )
                                .clip(pickShape).background(c.chip)
                                .border(1.5.dp, if (langOpen) c.orange else c.line, pickShape)
                                .lvClick { langOpen = !langOpen; if (!langOpen) langQ = "" }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(Modifier.weight(1f)) {
                                BasicText(
                                    if (!picked) "Choose your language" else cur.second,
                                    style = LvType.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink)
                                )
                                if (picked && cur.second != cur.first) {
                                    BasicText(cur.first, style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                                }
                            }
                            BasicText(if (langOpen) "▴" else "▾", style = LvType.body.copy(fontSize = 14.sp, color = c.grey))
                        }
                        if (langOpen) {
                            val listShape = RoundedCornerShape(18.dp)
                            Column(
                                Modifier.fillMaxWidth().padding(top = 8.dp)
                                    .shadow(10.dp, listShape, ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000))
                                    .clip(listShape).background(c.chip).border(1.dp, c.line, listShape)
                                    .padding(8.dp)
                            ) {
                                BasicTextField(
                                    value = langQ,
                                    onValueChange = { langQ = it },
                                    singleLine = true,
                                    textStyle = LvType.body.copy(fontSize = 14.sp, color = c.ink),
                                    cursorBrush = SolidColor(c.orange),
                                    modifier = Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp)).background(c.chip)
                                        .border(1.dp, c.line, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    decorationBox = { inner ->
                                        Box {
                                            if (langQ.isEmpty()) BasicText("Search language…", style = LvType.body.copy(fontSize = 14.sp, color = c.grey))
                                            inner()
                                        }
                                    }
                                )
                                Spacer(Modifier.height(6.dp))
                                val q = langQ.trim().lowercase()
                                Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                                    OB_LANGS.filter { q.isEmpty() || (it.first + " " + it.second).lowercase().contains(q) }.forEach { (key, label) ->
                                        val sel = picked && lang == key
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                                .background(if (sel) Color(0x24FF8A4C) else Color.Transparent)
                                                .lvClick { lang = key; picked = true; langOpen = false; langQ = "" }
                                                .padding(horizontal = 10.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            BasicText(label, style = LvType.body.copy(fontSize = 15.sp, color = c.ink), modifier = Modifier.weight(1f))
                                            if (label != key) BasicText(key, style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                                            if (sel) BasicText("✓", style = LvType.strong.copy(fontSize = 15.sp, color = c.orange))
                                        }
                                    }
                                }
                            }
                        }
                        BasicText("Format", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OB_FORMATS.chunked(2).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    row.forEach { (key, sub) ->
                                        val sel = fmt == key
                                        val fShape = RoundedCornerShape(18.dp)
                                        Column(
                                            Modifier.weight(1f)
                                                .then(
                                                    if (sel) Modifier.shadow(3.dp, fShape, ambientColor = Color(0x2EFF8A4C), spotColor = Color(0x2EFF8A4C))
                                                    else Modifier
                                                )
                                                .clip(fShape).background(c.chip)
                                                .border(1.5.dp, if (sel) c.orange else c.line, fShape)
                                                .lvClick { fmt = key }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            BasicText(key, style = LvType.body.copy(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.ink))
                                            BasicText(sub, style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey, lineHeight = 15.5.sp))
                                        }
                                    }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                        val langLabel = OB_LANGS.firstOrNull { it.first == lang }?.second ?: lang
                        BasicText("How a $fmt will look in $langLabel", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
                        val sample = remember {
                            org.json.JSONObject()
                                .put("title", "Fundamental Rights – Polity").put("platform", "YouTube").put("channel", "").put("cls", 0)
                                .put("summary", "The video explains the six Fundamental Rights in the Indian Constitution and how courts protect them. It also shows which rights can be limited during an emergency.")
                                .put("points", org.json.JSONArray(listOf("Six rights: equality, freedom, against exploitation, religion, culture and education, and constitutional remedies.", "Article 32 lets you go straight to the Supreme Court.")))
                                .put("terms", org.json.JSONArray().put(org.json.JSONObject().put("w", "Writ").put("m", "A court order to protect a right.")))
                        }
                        DocView(sample, lang, fmt)
                        Spacer(Modifier.height(16.dp))
                    } else {
                        BasicText(langTitle, style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 30.sp, color = c.ink), modifier = Modifier.padding(top = 8.dp))
                        BasicText(
                            "Please read everything below. Scroll to the end to continue.",
                            style = LvType.body.copy(fontSize = 13.5.sp, color = c.grey, lineHeight = 20.sp),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        BasicText("Last updated: 17 December 2026", style = LvType.small.copy(fontSize = 11.sp, color = c.grey), modifier = Modifier.padding(top = 14.dp))
                        BasicText("Part 1 – Privacy Policy", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 23.sp, color = c.orange), modifier = Modifier.padding(top = 20.dp))
                        listOf(
                            "About this policy" to "LearnVault is an Android app that helps you count what you watch and learn from videos, reels and shorts, and turns it into notes, quizzes and revision. This explains what the app uses, where it goes and your choices.",
                            "The short version" to "• Almost everything stays on your phone: goal, notes, counts, folders, tags, settings and quiz progress.\n• The sound your phone plays is turned into text on your phone. The sound is not saved or uploaded.\n• We never sell your data and never show ads based on what you watch.",
                            "What stays on your phone" to "Your profile, goal, language and notes format, settings, the list of counted videos, your notes, quiz answers, speech model files and a random install ID.",
                            "Permissions the app asks for, and why" to "Internet, notifications, microphone for Ask LearnVault, screen and audio capture consent for tracking and for Share screen, display over other apps for the floating panel, foreground service and start after restart. Accessibility is optional and off until you turn it on.",
                            "The sound from your videos" to "Tracking listens to media playback in short pieces, converts speech to text on your phone and discards the sound. Some apps block capture; the app will say so instead of pretending.",
                            "What leaves your phone" to "AI requests go through LearnVault's server to Google Gemini. The server does not save what you send; it keeps a random install ID, date and daily usage. Sign-in and Community posts are kept on the server while you are signed in. " + app.learnvault.LvPolicy.WHAT + "",
                            "How long data is kept" to "Your data stays on your phone until you delete it. Exported files stay in Downloads/LearnVault until you delete them. Data sent to Google follows Google's rules.",
                            "Your choices and rights" to "Edit or delete any note, turn tracking off, use Wi-Fi only, turn off reminders or withdraw permissions in Android Settings. You can ask for access, correction or deletion under applicable law.",
                            "Children" to "LearnVault is for people 18 and over, or younger users with a parent or guardian's permission.",
                            "Security" to "Data is kept in the app's private storage. Connections use HTTPS. No system is perfectly safe: use a screen lock.",
                            "Contact" to "support@learnvault.app"
                        ).forEachIndexed { i, (h, body) ->
                            BasicText("${i + 1}. $h", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink), modifier = Modifier.padding(top = 16.dp))
                            BasicText(body, style = LvType.body.copy(fontSize = 13.sp, color = c.grey, lineHeight = 20.sp), modifier = Modifier.padding(top = 4.dp))
                        }
                        BasicText("Part 2 – Terms and Conditions", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 23.sp, color = c.orange), modifier = Modifier.padding(top = 30.dp))
                        listOf(
                            "Agreement and eligibility" to "By ticking the box and tapping Get started you agree to these Terms and to the Privacy Policy above. You must be 18 or older, or have a parent or guardian's permission.",
                            "What LearnVault does, and what it does not" to "It counts videos, reels and shorts, writes notes with AI, rates them against your goal and helps you revise. Counts are approximate. It is a learning aid, not a teacher, school or professional advice.",
                            "Your profile and your phone" to "Your profile is stored on your phone. You are responsible for your phone and screen lock. Export the notes that matter; deleted notes cannot be recovered.",
                            "AI service and limits" to "AI runs through LearnVault's server and Google's Gemini. Daily limits apply and can change. AI may stop working if a service or limit is unavailable.",
                            "Acceptable use" to "Use the app only for content you are allowed to watch and take notes from. Do not record calls or private conversations, copy protected content, or misuse the app. Do not post illegal, hateful, abusive or spam content in Community.",
                            "Your content and copyright" to "Your own notes, goal and profile belong to you. Videos belong to their creators. Do not republish or sell creators' work.",
                            "AI notes can be wrong" to "Transcripts, summaries, ratings, quizzes and answers are made automatically and can be incomplete or wrong. Check important facts yourself.",
                            "Limits of tracking" to "Some apps block audio capture and battery savers can stop tracking, so not every video can be counted.",
                            "Premium and payments" to "Premium plans are billed through Google Play, renew automatically until cancelled, and refunds follow Google Play's rules.",
                            "No warranty and limit of liability" to "As far as the law allows, the app is provided as is and we are not liable for indirect loss, lost data or decisions taken from AI notes.",
                            "Governing law" to "These Terms are governed by the laws of India. Contact support@learnvault.app first so we can try to settle a dispute."
                        ).forEachIndexed { i, (h, body) ->
                            BasicText("${i + 1}. $h", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink), modifier = Modifier.padding(top = 16.dp))
                            BasicText(body, style = LvType.body.copy(fontSize = 13.sp, color = c.grey, lineHeight = 20.sp), modifier = Modifier.padding(top = 4.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = 26.dp)
                                .clip(RoundedCornerShape(20.dp)).background(c.chip)
                                .border(1.5.dp, if (error.isNotBlank()) Color(0xFFE5484D) else c.line, RoundedCornerShape(20.dp))
                                .lvClick { agree = !agree; if (agree) error = "" }
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Box(
                                Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                                    .background(if (agree) c.orange else Color.Transparent)
                                    .border(2.dp, if (agree) c.orange else c.grey, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center
                            ) { if (agree) BasicText("✓", style = LvType.strong.copy(fontSize = 15.sp, color = Color.White)) }
                            BasicText(chk, style = LvType.body.copy(fontSize = 14.sp, color = c.ink, lineHeight = 20.sp))
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                }
            }

            if (error.isNotBlank()) {
                BasicText(error, style = LvType.small.copy(fontSize = 13.sp, color = Color(0xFFE5484D)), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                repeat(3) { i ->
                    Box(
                        Modifier.padding(horizontal = 3.dp).height(6.dp).width(if (i == page) 26.dp else 6.dp)
                            .clip(RoundedCornerShape(6.dp)).background(if (i == page) c.ink else c.dotline)
                    )
                }
            }
            LvPill(
                if (page == 2) "Get started" else if (page == 0) "Get started" else "Continue",
                { next() },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

