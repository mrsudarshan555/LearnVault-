package app.learnvault.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import app.learnvault.Models
import app.learnvault.Speaker
import app.learnvault.Store
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvHeaderButton
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.SolidColor
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.openUrl
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import app.learnvault.ui.theme.ThemeState
import org.json.JSONArray
import org.json.JSONObject

private data class SettingPicker(
    val title: String,
    val options: List<Pair<String, String>>,
    val selected: String,
    val searchable: Boolean = false,
    val onPick: (String) -> Unit
)

private val SETTINGS_LANGS = listOf(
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

/** Where the last tapped setting row sits on screen (window px) - the dropdown opens right under it, like the HTML `.v3dd`. */
internal object SettingAnchor {
    var rect: androidx.compose.ui.geometry.Rect = androidx.compose.ui.geometry.Rect.Zero
}

@Composable
private fun SettingPickerSheet(picker: SettingPicker, onDismiss: () -> Unit) {
    val c = LvTheme.colors
    val density = androidx.compose.ui.platform.LocalDensity.current
    val anchor = remember { SettingAnchor.rect }
    var query by remember(picker.title) { mutableStateOf("") }
    val p = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        p.animateTo(1f, androidx.compose.animation.core.tween(160, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    val leftPx = with(density) { 40.dp.toPx() }
    val rightPx = with(density) { 2.dp.toPx() }
    val upPx = with(density) { 6.dp.toPx() }
    val widthDp = with(density) { (anchor.width - leftPx - rightPx).coerceAtLeast(200f).toDp() }
    val provider = remember(anchor) {
        object : androidx.compose.ui.window.PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: androidx.compose.ui.unit.IntRect,
                windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                popupContentSize: androidx.compose.ui.unit.IntSize
            ): androidx.compose.ui.unit.IntOffset {
                val x = (anchor.left + leftPx).toInt().coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0))
                var y = (anchor.bottom - upPx).toInt()
                if (y + popupContentSize.height > windowSize.height) {
                    y = (anchor.top + upPx - popupContentSize.height).toInt().coerceAtLeast(0)
                }
                return androidx.compose.ui.unit.IntOffset(x, y)
            }
        }
    }
    val shape = RoundedCornerShape(18.dp)
    androidx.compose.ui.window.Popup(
        popupPositionProvider = provider,
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)
    ) {
        Column(
            Modifier
                .width(widthDp)
                .heightIn(max = 380.dp)
                .androidx_graphicsLayer(p)
                .shadow(18.dp, shape, ambientColor = Color(0x3D000000), spotColor = Color(0x3D000000))
                .background(if (c.dark) Color(0xFF24211D) else Color.White, shape)
                .border(1.dp, c.line, shape)
                .clip(shape)
                .verticalScroll(rememberScrollState())
                .padding(6.dp)
        ) {
            if (picker.searchable) {
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = LvType.body.copy(fontSize = 14.sp, color = c.ink),
                    cursorBrush = SolidColor(c.orange),
                    modifier = Modifier.fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.chip)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) BasicText("Search…", style = LvType.body.copy(fontSize = 14.sp, color = c.grey))
                            inner()
                        }
                    }
                )
            }
            val q = query.trim().lowercase()
            val shown = if (!picker.searchable || q.isEmpty()) picker.options
            else picker.options.filter { (k, l) -> (k + " " + l).lowercase().contains(q) }
            shown.forEach { (value, label) ->
                val on = value == picker.selected
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (on) Color(0x24FF8A4C) else Color.Transparent)
                        .lvClick { picker.onPick(value); onDismiss() }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        BasicText(
                            label,
                            style = LvType.body.copy(
                                fontSize = 14.sp,
                                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                color = c.ink
                            )
                        )
                        if (label != value && picker.searchable) {
                            BasicText(value, style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                        }
                    }
                    if (on) BasicText("\u2713", style = LvType.strong.copy(fontSize = 14.sp, color = c.orange))
                }
            }
        }
    }
}

/** HTML `v3dd` entrance: opacity 0->1, translateY -6px -> 0, scaleY .9 -> 1, origin top, 160ms. */
private fun Modifier.androidx_graphicsLayer(p: androidx.compose.animation.core.Animatable<Float, *>): Modifier =
    this.then(Modifier.graphicsLayer {
        val v = p.value
        alpha = v
        translationY = -6.dp.toPx() * (1f - v)
        scaleY = 0.9f + 0.1f * v
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
    })

@Composable
internal fun SettingRow(
    icon: String,
    title: String,
    sub: String = "",
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val c = LvTheme.colors
    var rowRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { rowRect = it.boundsInWindow() }
            .then(if (onClick != null) Modifier.lvClick(onClick = { SettingAnchor.rect = rowRect; onClick() }) else Modifier)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(30.dp).background(c.bar, CircleShape),
            contentAlignment = Alignment.Center
        ) { LvIcon(icon, size = 16.dp, tint = c.orange) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(title, style = LvType.label.copy(fontSize = 14.sp, color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) BasicText(
                sub, style = LvType.small.copy(fontSize = 11.5.sp, color = c.grey, lineHeight = 15.sp),
                modifier = Modifier.padding(top = 1.dp), maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            LvIcon("chev", size = 18.dp, tint = c.grey)
        }
    }
}

@Composable
internal fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    val c = LvTheme.colors
    if (title.isNotBlank()) {
        BasicText(
            title,
            style = LvType.small.copy(fontSize = 13.sp, color = c.grey),
            modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp)
        )
    }
    val dividers = remember { mutableListOf<Float>() }
    Layout(
        content = content,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
            .background(c.card, RoundedCornerShape(26.dp))
            .border(1.dp, c.line, RoundedCornerShape(26.dp))
            .padding(horizontal = 14.dp, vertical = 2.dp)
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
fun SettingsScreen(onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    val store = remember { Store(ctx) }
    val lang = state.lang
    val premiumDark = c.base.luminance() < 0.45f
    var picker by remember { mutableStateOf<SettingPicker?>(null) }
    var openFolder by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    BackHandler(enabled = openFolder != null || searchQuery.isNotBlank()) {
        if (searchQuery.isNotBlank()) searchQuery = "" else openFolder = null
    }

    fun setCfg(key: String, value: Any) {
        Repo.update { st -> st.copy(cfg = JSONObject(st.cfg.toString()).put(key, value)) }
    }
    fun toggle(key: String, current: Boolean) = setCfg(key, !current)
    fun next(order: List<String>, cur: String): String =
        order[(order.indexOf(cur).coerceAtLeast(0) + 1) % order.size]
    @Composable fun valText(v: String) = BasicText(v, style = LvType.small.copy(fontSize = 12.sp, color = c.grey), maxLines = 1)

    LvScreen {
        LvTopBar(
            title = openFolder ?: "Settings", serif = openFolder == null, titleSize = if (openFolder == null) 32 else 22,
            actions = {
                LvHeaderButton("back", {
                    if (searchQuery.isNotBlank()) searchQuery = ""
                    else if (openFolder != null) openFolder = null
                    else onPage("home")
                }, description = "Back")
            }
        )
        Spacer(Modifier.height(6.dp))
        LvInput(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "Search settings (voice, theme, backup, bug...)",
            leadingIcon = "search",
            singleLine = true
        )
        Spacer(Modifier.height(8.dp))

        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            val hits = listOf(
                Triple("account_and_profile/", "Profile, goal & interests", "profile goal name interests memory plan premium"),
                Triple("appearance_and_display/", "Theme, accent, font & AMOLED", "theme dark light amoled accent font size large text"),
                Triple("ai_and_voice/", "Language, voice, speed & Live search", "language voice speed saathi web search live ai key"),
                Triple("notes_and_tracking/", "Auto notes, PDFs, reels & playback", "notes pdf reels youtube tracking folder playback"),
                Triple("notifications_and_alarms/", "Notifications, reminders & alarm quiz", "notifications alarm reminder daily summary permissions"),
                Triple("privacy_and_backup/", "Export chats, backup, restore & legal", "export backup restore crash privacy terms delete data"),
                Triple("support_and_bugs/", "Support Gmail, Bug Report Gmail & About", "support complaint bug email gmail help faq rate share about version")
            ).filter { (_, title, kw) -> title.lowercase().contains(q) || kw.contains(q) }
            SettingsGroup("Matching folders") {
                if (hits.isEmpty()) {
                    SettingRow("help", "No matching settings", "Try: voice, theme, alarm, backup, or bug", onClick = { searchQuery = "" })
                } else {
                    for ((folder, desc, _) in hits) {
                        SettingRow("folder", folder, desc, onClick = { searchQuery = ""; openFolder = folder })
                    }
                }
            }
        } else if (openFolder == null) {
        // profile card (.pf)
        LvCard(onClick = { onPage("profile") }, padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Avatar(name = state.displayName, size = 58.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BasicText(
                            if (state.displayName.isNotBlank()) state.displayName else "Your name",
                            style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 22.sp, fontWeight = FontWeight.Normal, color = c.ink),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (state.prem) BasicText(" ✦", style = LvType.body.copy(fontSize = 15.sp, color = c.ink))
                    }
                    BasicText(
                        state.profString("email").ifBlank { "Guest account" },
                        style = LvType.small.copy(fontSize = 12.sp, color = c.grey),
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    val comm = state.prof.optJSONArray("comm") ?: org.json.JSONArray()
                    if (comm.length() > 0) {
                        Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            for (i in 0 until minOf(2, comm.length())) {
                                Box(Modifier.background(c.bar, RoundedCornerShape(999.dp)).padding(horizontal = 9.dp, vertical = 2.dp)) {
                                    BasicText(comm.optString(i), style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                                }
                            }
                            if (comm.length() > 2) {
                                Box(Modifier.background(c.bar, RoundedCornerShape(999.dp)).padding(horizontal = 9.dp, vertical = 2.dp)) {
                                    BasicText("+${comm.length() - 2}", style = LvType.small.copy(fontSize = 11.sp, color = c.grey))
                                }
                            }
                        }
                    }
                }
                LvIcon("chev", size = 18.dp, tint = c.grey)
            }
        }

        // premium card (.prem)
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp)
                .shadow(10.dp, RoundedCornerShape(26.dp), ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
                .clip(RoundedCornerShape(26.dp))
                .background(
                    Brush.linearGradient(
                        if (premiumDark) listOf(Color(0xFF3A2A1A), Color(0xFF2A1F16))
                        else listOf(Color(0xFFFFFBEA), Color(0xFFFFE3C8))
                    )
                )
                .border(1.dp, if (premiumDark) Color(0x40FF963C) else Color(0x00FFFFFF), RoundedCornerShape(26.dp))
                .lvClick { onPage("premium") }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFFC08A), Color(0xFFFF7A1A)))),
                contentAlignment = Alignment.Center
            ) { LvIcon("crown", size = 20.dp, tint = Color.White) }
            Column(Modifier.weight(1f)) {
                BasicText(
                    if (state.prem) "Plan & usage · Premium" else "Plan & usage",
                    style = LvType.label.copy(fontSize = 14.sp, color = if (premiumDark) Color(0xFFF4F1EB) else Color(0xFF111111))
                )
                BasicText(
                    if (state.prem) "Credits, renewal and restore" else "Free credits, Premium and restore",
                    style = LvType.small.copy(fontSize = 12.sp, color = if (premiumDark) Color(0xFFC9BFB0) else Color(0xFF777777))
                )
            }
            LvIcon("chev", size = 18.dp, tint = if (premiumDark) Color(0xFFC9BFB0) else Color(0xFF111111))
        }


            SettingsGroup("settings/") {
                SettingRow("doc", "account_and_profile/", "Profile, goal, interests & plan", trailing = { valText("3 items") }, onClick = { openFolder = "account_and_profile/" })
                SettingRow("moon", "appearance_and_display/", "Theme, accent color, font & AMOLED", trailing = { valText("5 items") }, onClick = { openFolder = "appearance_and_display/" })
                SettingRow("spark", "ai_and_voice/", "Language, Saathi voice, speed & Live search", trailing = { valText("2 groups") }, onClick = { openFolder = "ai_and_voice/" })
                SettingRow("doc", "notes_and_tracking/", "Auto notes, PDFs, reels & playback", trailing = { valText("all") }, onClick = { openFolder = "notes_and_tracking/" })
                SettingRow("bell", "notifications_and_alarms/", "Notifications, reminders, summary & alarm quiz", trailing = { valText("6 items") }, onClick = { openFolder = "notifications_and_alarms/" })
                SettingRow("shield", "privacy_and_backup/", "Export chats, backup/restore, crash & legal", trailing = { valText("7 items") }, onClick = { openFolder = "privacy_and_backup/" })
                SettingRow("mail", "support_and_bugs/", "Complaints, bug reports (Gmail), FAQ & About", trailing = { valText("6 items") }, onClick = { openFolder = "support_and_bugs/" })
            }
        } else {
            when (openFolder) {
                "account_and_profile/" -> {
        SettingsGroup("About me") {
            SettingRow("doc", "My profile and goal", "Name, goal and profile mode", onClick = { onPage("profile") })
            SettingRow("spark", "My interests", "Tell Saathi what you like to learn. It becomes a memory line", onClick = { onPage("memory") })
        }

        SettingsGroup("Plan") {
            SettingRow(
                "crown",
                if (state.prem) "Premium" else "Free plan",
                if (state.prem) "Credits, renewal and restore" else "Free credits, Premium and restore",
                onClick = { onPage("premium") }
            )
        }

                }
                "appearance_and_display/" -> {
        SettingsGroup("Appearance") {
            SettingRow("moon", "Theme", "Light, Dark, or the same as your phone",
                onClick = {
                    picker = SettingPicker(
                        "Theme",
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark"),
                        ThemeState.mode
                    ) { ThemeState.set(ctx, it) }
                },
                trailing = { valText(when (ThemeState.mode) { "light" -> "Light"; "dark" -> "Dark"; else -> "System" }) })
            SettingRow("doc", "Reply text size", "How big the chat answers are",
                onClick = {
                    val cur = state.cfgString("rsize", "Medium")
                    picker = SettingPicker(
                        "Reply text size",
                        listOf("Small", "Medium", "Large").map { it to it },
                        cur
                    ) { setCfg("rsize", it) }
                },
                trailing = { valText(state.cfgString("rsize", "Medium")) })
        }

                }
                "ai_and_voice/" -> {
        SettingsGroup("Language") {
            SettingRow("globe", "Notes language", "Auto follows the video",
                onClick = {
                    picker = SettingPicker(
                        "Notes language",
                        SETTINGS_LANGS,
                        lang,
                        searchable = true
                    ) { store.lang = it; setCfg("lang", it) }
                },
                trailing = { valText(lang) })
            SettingRow("mic", "Speaking language", "Which language the phone audio is turned into text in",
                onClick = {
                    val cur = if (store.speechLang == "en") "en" else "hi"
                    picker = SettingPicker(
                        "Speaking language",
                        listOf("hi" to "Hindi / Hinglish", "en" to "English (India)"),
                        cur
                    ) { store.speechLang = it }
                },
                trailing = { valText(if (store.speechLang == "en") "English (India)" else "Hindi / Hinglish") })
        }

        SettingsGroup("Voice") {
            SettingRow("mic", "Saathi voice", "The voice you hear from Saathi",
                onClick = {
                    val cur = store.voice.ifBlank { "Aoede" }
                    picker = SettingPicker(
                        "Saathi voice",
                        listOf("Aoede", "Puck", "Kore", "Charon", "Fenrir", "Leda").map { it to it },
                        cur
                    ) { store.voice = it }
                },
                trailing = { valText(store.voice.ifBlank { "Aoede" }) })
            SettingRow("mic", "Hear a sample", "Plays the chosen voice", onClick = {
                Speaker.onFail = { toast(ctx, "Add your Gemini key in AI settings to hear the voices") }
                Speaker.speak(ctx, "Namaste. Main Saathi hoon. Aaj hum kya seekhna chahte hain?")
            })
            var liveSearch by remember { mutableStateOf(store.liveSearch) }
            SettingRow("mic", "Web search in Live (experimental)", "Saathi can search Google during a voice talk. If calls stop connecting, switch it off",
                onClick = { liveSearch = !liveSearch; store.liveSearch = liveSearch },
                trailing = { LvSwitch(on = liveSearch, onChange = { liveSearch = it; store.liveSearch = it }) })
            SettingRow("mic", "Alarm voice", "Who speaks when an alarm rings",
                onClick = {
                    val cur = state.cfgString("avoice", "AI voice")
                    picker = SettingPicker(
                        "Alarm voice",
                        listOf("AI voice", "Phone voice", "Ring only").map { it to it },
                        cur
                    ) { setCfg("avoice", it) }
                },
                trailing = { valText(state.cfgString("avoice", "AI voice")) })
        }

                }
                "notes_and_tracking/" -> {
        SettingsGroup("Tracking and notes") {
            SettingRow("doc", "Where notes are written",
                "Cloud, or On my phone (needs about 6 GB RAM and a one-time 1.6 GB download)",
                onClick = { setCfg("eng", if (state.cfgString("eng", "cloud") == "local") "cloud" else "local") },
                trailing = { valText(if (state.cfgString("eng", "cloud") == "local") "On my phone" else "Cloud") })
            SettingRow("doc", "Daily summary PDF", "Saved to Downloads/LearnVault",
                onClick = { toggle("pdf", state.cfgBool("pdf", true)) },
                trailing = { LvSwitch(on = state.cfgBool("pdf", true), onChange = { setCfg("pdf", it) }) })
            SettingRow("doc", "Save each day’s notes as PDF", "Automatic, in Downloads/LearnVault",
                onClick = { toggle("autoOff", state.cfgBool("autoOff", false)) },
                trailing = { LvSwitch(on = !state.cfgBool("autoOff", false), onChange = { setCfg("autoOff", !it) }) })
            SettingRow("clock", "PDF time", "When the daily PDF is made",
                onClick = {
                    val cur = state.cfgString("pdfT", "10 PM")
                    picker = SettingPicker(
                        "PDF time",
                        listOf("8 PM", "9 PM", "10 PM", "11 PM").map { it to it },
                        cur
                    ) { setCfg("pdfT", it) }
                },
                trailing = { valText(state.cfgString("pdfT", "10 PM")) })
            SettingRow("wifi", "Summaries on Wi-Fi only", "Saves mobile data",
                onClick = { toggle("wifi", state.cfgBool("wifi", false)) },
                trailing = { LvSwitch(on = state.cfgBool("wifi", false), onChange = { setCfg("wifi", it) }) })
            SettingRow("doc", "Notes format", "Used when you export notes",
                onClick = {
                    val cur = state.cfgString("fmt", "PDF")
                    picker = SettingPicker(
                        "Notes format",
                        listOf("PDF", "Article", "Markdown", "Plain text").map { it to it },
                        cur
                    ) { setCfg("fmt", it) }
                },
                trailing = { valText(state.cfgString("fmt", "PDF")) })
            SettingRow("doc", "File for each new note", "Made by itself in your notes format when a note is ready",
                onClick = { toggle("autoNote", state.cfgBool("autoNote", true)) },
                trailing = { LvSwitch(on = state.cfgBool("autoNote", true), onChange = { setCfg("autoNote", it) }) })
            SettingRow("doc", "Page background", "Soft colour behind the PDF page",
                onClick = { toggle("pdfbg", state.cfgBool("pdfbg", false)) },
                trailing = { LvSwitch(on = state.cfgBool("pdfbg", false), onChange = { setCfg("pdfbg", it) }) })
            SettingRow("doc", "“Outside the video” note", "A soft box for what the video did not say",
                onClick = { toggle("pdfnote", state.cfgBool("pdfnote", true)) },
                trailing = { LvSwitch(on = state.cfgBool("pdfnote", true), onChange = { setCfg("pdfnote", it) }) })
            BasicText(
                "PDF style",
                style = LvType.small.copy(fontSize = 12.sp, color = c.grey),
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 18.dp, bottom = 8.dp)
            )
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("orange" to "Orange", "classic" to "Classic").forEach { (key, label) ->
                    val on = state.cfgString("pdfstyle", "orange") == key
                    val cardShape = RoundedCornerShape(16.dp)
                    Column(
                        Modifier.weight(1f)
                            .clip(cardShape)
                            .background(c.chip, cardShape)
                            .border(2.dp, if (on) c.ink else c.line, cardShape)
                            .lvClick { setCfg("pdfstyle", key) }
                            .padding(8.dp)
                    ) {
                        val pvShape = RoundedCornerShape(8.dp)
                        Column(
                            Modifier.fillMaxWidth().height(96.dp)
                                .clip(pvShape)
                                .background(Color.White, pvShape)
                                .border(1.dp, Color(0xFFDDDDDD), pvShape)
                        ) {
                            if (key == "orange") {
                                Box(Modifier.fillMaxWidth().height(5.dp).background(Color(0xFFE7772D)))
                            }
                            Column(Modifier.padding(horizontal = 8.dp, vertical = if (key == "orange") 8.dp else 12.dp)) {
                                Box(
                                    Modifier.fillMaxWidth(if (key == "orange") 0.72f else 0.66f)
                                        .height(if (key == "orange") 7.dp else 6.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (key == "orange") Color(0xFF1C1B19) else Color(0xFF4A4A4A))
                                )
                                Spacer(Modifier.height(if (key == "orange") 7.dp else 9.dp))
                                Box(
                                    Modifier.fillMaxWidth(if (key == "orange") 0.34f else 0.30f)
                                        .height(if (key == "orange") 4.dp else 5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (key == "orange") Color(0xFFB05F2A) else Color(0xFF777777))
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(Modifier.fillMaxWidth().height(1.dp).background(if (key == "orange") Color(0xFFDCD9D3) else Color(0xFFDADDE3)))
                                Spacer(Modifier.height(4.dp))
                                repeat(4) {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 1.5.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFD3D3D3)))
                                }
                            }
                        }
                        BasicText(
                            label,
                            style = LvType.strong.copy(fontSize = 14.sp, color = c.ink),
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
            SettingRow("mic", "Offline speech model", "Ready, size and delete", onClick = {
                toast(ctx, if (Models.ready(ctx, store.speechLang)) "Speech model is ready" else "Open Home to download the model")
            }, trailing = { valText(if (Models.ready(ctx, store.speechLang)) "Ready" else "Download") })
            SettingRow("shield", "Floating panel", "Small panel on the screen edge while tracking",
                onClick = { toggle("float", state.cfgBool("float", true)) },
                trailing = { valText(if (state.cfgBool("float", true)) "On" else "Off") })
            SettingRow("doc", "Send with Enter", "Auto: on with a keyboard, off on the phone keyboard (Ctrl+Enter always sends)",
                onClick = {
                    val cur = state.cfgString("enterSend", "On")
                    picker = SettingPicker(
                        "Send with Enter",
                        listOf("On", "Off").map { it to it },
                        cur
                    ) { setCfg("enterSend", it) }
                },
                trailing = { valText(state.cfgString("enterSend", "On")) })
            SettingRow("doc", "Skill maker", "Show “Make a skill” on notes",
                onClick = {
                    val cur = state.cfgString("skill", "Auto")
                    picker = SettingPicker(
                        "Skill maker",
                        listOf("Auto", "On", "Off").map { it to it },
                        cur
                    ) { setCfg("skill", it) }
                },
                trailing = { valText(state.cfgString("skill", "Auto")) })
        }

                }
                "notifications_and_alarms/" -> {
        SettingsGroup("Notifications") {
            SettingRow("bell", "Tracking status", "Show tracking status in the notification bar",
                onClick = { toggle("notif", state.cfgBool("notif", true)) },
                trailing = { LvSwitch(on = state.cfgBool("notif", true), onChange = { setCfg("notif", it) }) })
            SettingRow("bell", "Revision reminder", "A daily nudge when quiz questions are ready",
                onClick = {
                    picker = SettingPicker(
                        "Revision reminder",
                        listOf("Off", "8 AM", "1 PM", "6 PM", "9 PM").map { it to it },
                        store.rtime
                    ) { store.rtime = it }
                },
                trailing = { valText(store.rtime) })
            SettingRow("spark", "Daily summary", "An evening summary of your day", onClick = { onPage("dsum") })
            SettingRow("spark", "Alarm quiz", "Right answers from your own notes needed to stop an alarm",
                onClick = {
                    val cur = state.cfgString("aquiz", "15")
                    picker = SettingPicker(
                        "Alarm quiz",
                        listOf("Off", "5", "10", "15", "20").map { it to it },
                        cur
                    ) { setCfg("aquiz", it) }
                },
                trailing = { valText(state.cfgString("aquiz", "15")) })
            SettingRow("shield", "Permissions", "Alarms, accessibility, overlay, microphone", onClick = { onPage("alarmperm") })
            SettingRow("help", "Notifications come late?", "The usual reasons, and a button to the phone setting", onClick = { onPage("help") })
        }

                }
                "privacy_and_backup/" -> {
        SettingsGroup("Privacy and data") {
            SettingRow("doc", "Export all chats", "All saved chats in one .txt file", onClick = { onPage("help") })
            SettingRow("doc", "Backup my data", "Save notes, chats, memory and settings in one file", onClick = { onPage("p8settings") })
            SettingRow("doc", "Restore from a backup", "Bring everything back on a new phone", onClick = { onPage("p8settings") })
            SettingRow("shield", "Anonymous crash reports",
                if (state.cfgBool("monitor", false)) "On. Only error type and timing. No text, no notes, no ID."
                else "Off by default. Only error type and timing. No text, no notes, no ID.",
                onClick = { toggle("monitor", state.cfgBool("monitor", false)) },
                trailing = { valText(if (state.cfgBool("monitor", false)) "On" else "Off") })
            SettingRow("shield", "Privacy Policy", "", onClick = { onPage("privacy") })
            SettingRow("doc", "Terms and Conditions", "", onClick = { onPage("terms") })
            SettingRow("trash", "Delete all my data", "Notes, chats, memory, goal, profile and PDFs", onClick = { onPage("help") })
        }

                }
                "support_and_bugs/" -> {
        SettingsGroup("Help") {
            SettingRow("help", "Help and FAQ", "", onClick = { onPage("help") })
            SettingRow("mail", "Support & Complaints", SUPPORT_EMAIL, onClick = { openSupportEmail(ctx, SUPPORT_EMAIL, "LearnVault Support / Complaint (v${appVersionName(ctx)})") })
            SettingRow("shield", "Report a Bug / Issue", BUG_EMAIL, onClick = { openSupportEmail(ctx, BUG_EMAIL, "LearnVault Bug Report (v${appVersionName(ctx)})") })
            SettingRow("star", "Rate LearnVault", "", onClick = { openUrl(ctx, "https://play.google.com/store/apps/details?id=app.learnvault") })
            SettingRow("share", "Share with friends", "", onClick = {
                try {
                    val i = android.content.Intent(android.content.Intent.ACTION_SEND)
                    i.type = "text/plain"
                    i.putExtra(android.content.Intent.EXTRA_TEXT, "Count what you watch and save the notes on your phone. LearnVault: https://learnvault.app")
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    ctx.startActivity(android.content.Intent.createChooser(i, "Share LearnVault"))
                } catch (e: Exception) { toast(ctx, "Sharing is not available") }
            })
            SettingRow("info", "About LearnVault", "Version ${appVersionName(ctx)}", onClick = { onPage("about") })
        }

                }
            }
        }
        SignOutButton {
            try { store.session = "" } catch (e: Exception) { }
            Repo.update { st -> st.copy(auth = false) }
            toast(ctx, "Signed out")
        }
        val via = state.profString("via")
        if (via == "Google") {
            Spacer(Modifier.height(10.dp))
            SignOutButton("Delete my account") {
                toast(ctx, "Open Community → Profile → Delete account")
            }
        }
        Spacer(Modifier.height(20.dp))
    }
    picker?.let { pk -> SettingPickerSheet(pk) { picker = null } }
}

@Composable
private fun SignOutButton(text: String = "Sign out", onClick: () -> Unit) {
    val c = LvTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp).height(46.dp)
            .clip(RoundedCornerShape(999.dp)).background(c.chip)
            .border(1.dp, c.line, RoundedCornerShape(999.dp))
            .lvClick(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LvIcon("logout", size = 18.dp, tint = Color(0xFFE5484D))
        Spacer(Modifier.width(8.dp))
        BasicText(text, style = LvType.label.copy(fontSize = 15.sp, color = Color(0xFFE5484D)))
    }
}

@Composable
private fun Avatar(name: String, size: androidx.compose.ui.unit.Dp) {
    val letter = (name.trim().firstOrNull()?.uppercaseChar() ?: '?').toString()
    val cols = listOf(
        Color(0xFFFF9A62) to Color(0xFFFF6F2C),
        Color(0xFF7EB6E8) to Color(0xFF4F7FD8),
        Color(0xFF7FD1A8) to Color(0xFF3FA97A),
        Color(0xFFD69BE8) to Color(0xFFA45BC8),
        Color(0xFFE8C46A) to Color(0xFFC99A2E)
    )
    val pair = cols[((name.firstOrNull()?.code ?: 0) % 5 + 5) % 5]
    Box(
        Modifier.size(size).clip(CircleShape).background(Brush.linearGradient(listOf(pair.first, pair.second))),
        contentAlignment = Alignment.Center
    ) {
        BasicText(letter, style = LvType.strong.copy(fontSize = (size.value * 0.42f).sp, color = Color.White))
    }
}

private fun langLabel(v: String): String = when (v) {
    "hi" -> "Hindi"
    "hg" -> "Hinglish"
    "en" -> "English"
    "Auto" -> "Auto"
    else -> v
}

private val PROFILE_MODES = listOf("Auto", "Student", "Developer", "Editor", "Research", "General")
private val PROFILE_COMM = listOf("UPSC Aspirants", "Coders", "Video Editors", "English Learners", "Stock Market", "NEET / JEE", "College Students")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    var name by remember { mutableStateOf(state.profString("name")) }
    var user by remember { mutableStateOf(state.profString("user")) }
    var bio by remember { mutableStateOf(state.profString("bio")) }
    var city by remember { mutableStateOf(state.profString("city")) }
    var goal by remember { mutableStateOf(state.goal) }
    var commInput by remember { mutableStateOf("") }

    val commArr = state.prof.optJSONArray("comm") ?: JSONArray()
    val chosenComm = (0 until commArr.length()).map { commArr.optString(it) }.filter { it.isNotBlank() }
    val allComm = (PROFILE_COMM + chosenComm).distinct()
    val showInComm = state.prof.optBoolean("show", true)
    val email = state.profString("email").ifBlank { "Guest account" }
    val via = state.profString("via")

    fun toggleComm(tag: String) {
        val next = chosenComm.toMutableList()
        if (tag in next) next.remove(tag) else next.add(tag)
        Repo.update { st ->
            val arr = JSONArray()
            next.forEach { arr.put(it) }
            st.copy(prof = JSONObject(st.prof.toString()).put("comm", arr))
        }
    }

    LvScreen {
        LvTopBar(title = "Profile", onBack = onBack, serif = true, titleSize = 28)

        Column(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(104.dp)) {
                Avatar(name = name.ifBlank { state.displayName }, size = 104.dp)
                Box(
                    Modifier.align(Alignment.BottomEnd)
                        .size(36.dp)
                        .shadow(4.dp, CircleShape, ambientColor = Color(0x1F000000), spotColor = Color(0x1F000000))
                        .clip(CircleShape)
                        .background(c.chip)
                        .border(1.dp, c.line, CircleShape)
                        .lvClick { toast(ctx, "Photo picker opens in the Android app") },
                    contentAlignment = Alignment.Center
                ) { LvIcon("camera", size = 18.dp, tint = c.orange) }
            }
            BasicText("Add a photo", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 10.dp))
        }

        BasicText("Name", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
        LvInput(name, { name = it.take(40) }, placeholder = "Your name")

        BasicText("Username", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
        LvInput(user, { user = it.take(20) }, placeholder = "@username")

        BasicText("About you", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
        LvInput(bio, { bio = it.take(140) }, placeholder = "Short bio", singleLine = false, maxLines = 4, minHeight = 82.dp)

        BasicText("City", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
        LvInput(city, { city = it.take(40) }, placeholder = "Your city")

        BasicText("Learning goal", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
        LvInput(goal, { goal = it.take(500) }, placeholder = "What are you trying to learn?")
        LvPill("Save goal", {
            Repo.update { st -> st.copy(goal = goal.trim().take(500)) }
            toast(ctx, "Goal saved")
        }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))

        BasicText("Profile mode", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 4.dp))
        BasicText("Changes how notes, ratings and quizzes are written", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, bottom = 10.dp))
        val curMode = state.cfgString("mode", "Auto")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PROFILE_MODES.forEach { m ->
                LvChip(m, on = curMode == m, onClick = {
                    Repo.update { st -> st.copy(cfg = JSONObject(st.cfg.toString()).put("mode", m)) }
                })
            }
        }

        BasicText("Your communities", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            allComm.forEach { item ->
                LvChip(item, on = item in chosenComm, onClick = { toggleComm(item) })
            }
        }
        Spacer(Modifier.height(12.dp))
        LvInput(commInput, { commInput = it.take(30) }, placeholder = "Search or add your own community")
        if (commInput.trim().isNotBlank() && commInput.trim() !in allComm) {
            Spacer(Modifier.height(8.dp))
            LvChip("+ Add “${commInput.trim()}”", on = true, onClick = {
                toggleComm(commInput.trim())
                commInput = ""
            })
        }

        Spacer(Modifier.height(16.dp))
        SettingsGroup("") {
            SettingRow(
                "layers",
                "Show me in Community",
                "Others can see your name and photo",
                onClick = {
                    Repo.update { st -> st.copy(prof = JSONObject(st.prof.toString()).put("show", !showInComm)) }
                },
                trailing = {
                    LvSwitch(on = showInComm, onChange = { v ->
                        Repo.update { st -> st.copy(prof = JSONObject(st.prof.toString()).put("show", v)) }
                    })
                }
            )
        }

        SettingsGroup("Notes from other apps") {
            SettingRow("layers", "Choose the apps to take notes from", "Any app on your phone, not only YouTube", onClick = { onPage("srcapps") })
        }

        SettingsGroup("Study tools") {
            SettingRow("spark", "One task timer, cost calculator, 90-day plan", "Ideas from the app-ideas note", onClick = { onPage("tools") })
        }

        SettingsGroup("Account") {
            SettingRow("mail", email, if (via.isNotBlank()) "Signed in with $via" else "Not signed in")
            SettingRow("crown", if (state.prem) "Premium" else "Free plan", "", onClick = { onPage("premium") })
        }

        Spacer(Modifier.height(22.dp))
        LvPill("Save profile", {
            Repo.update { st ->
                val prof = JSONObject(st.prof.toString())
                    .put("name", name.trim().take(40))
                    .put("user", user.trim().take(20))
                    .put("bio", bio.trim().take(140))
                    .put("city", city.trim().take(40))
                st.copy(prof = prof, goal = goal.trim().take(500))
            }
            toast(ctx, "Profile saved")
        }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun LegalScreen(kind: String, onBack: () -> Unit) {
    val c = LvTheme.colors
    val isTerms = kind == "terms"
    val title = if (isTerms) "Terms and Conditions" else "Privacy Policy"
    val sections = if (isTerms) listOf(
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
    ) else listOf(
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
    )
    LvScreen {
        LvTopBar(title = title, onBack = onBack, serif = true, titleSize = 28)
        BasicText("Last updated: 17 December 2026", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(bottom = 14.dp))
        sections.forEachIndexed { i, (h, body) ->
            BasicText("${i + 1}. $h", style = LvType.strong.copy(fontSize = 15.sp, color = c.ink), modifier = Modifier.padding(top = 12.dp))
            BasicText(body, style = LvType.body.copy(fontSize = 13.5.sp, color = c.grey, lineHeight = 20.sp), modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
fun SrcAppsScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val apps = listOf(
        "YouTube" to "com.google.android.youtube",
        "Instagram" to "com.instagram.android",
        "Facebook" to "com.facebook.katana",
        "Chrome" to "com.android.chrome",
        "Brave" to "com.brave.browser",
        "Firefox" to "org.mozilla.firefox",
        "Telegram" to "org.telegram.messenger",
        "VLC" to "org.videolan.vlc",
        "MX Player" to "com.mxtech.videoplayer.ad",
        "Spotify" to "com.spotify.music"
    )
    LvScreen {
        LvTopBar(title = "Source apps", subtitle = "Where sound tracking listens", onBack = onBack)
        BasicText(
            "Tracking is off until you start it. Only apps whose sound is playing can become a note; nothing else is recorded.",
            style = LvType.body.copy(color = c.grey)
        )
        LvSectionTitle("Known apps")
        LvCard(padding = 6.dp) {
            apps.forEach { (name, pkg) ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(name, style = LvType.label.copy(color = c.ink))
                        BasicText(pkg, style = LvType.small.copy(color = c.grey))
                    }
                    LvChip(if (isInstalled(ctx, pkg)) "Installed" else "Not installed")
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        BasicText("All media sound can be tracked from the tracking sheet on Home.", style = LvType.small.copy(color = c.grey))
    }
}

private fun isInstalled(ctx: android.content.Context, pkg: String): Boolean = try {
    ctx.packageManager.getPackageInfo(pkg, 0); true
} catch (e: Exception) { false }

@Composable
fun ExtraScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    val rlimits = listOf("Off", "20", "30", "40", "50", "100")
    val curLimit = state.cfgString("rlimit", "40")
    var picker by remember { mutableStateOf<SettingPicker?>(null) }

    LvScreen {
        LvTopBar(title = "Extra features", onBack = onBack, serif = true, titleSize = 28)
        SettingsGroup("Phone and focus") {
            SettingRow(
                "doc",
                "Reel limit per day",
                "A gentle notification when you pass this many reels or shorts in a day",
                onClick = {
                    picker = SettingPicker(
                        "Reel limit per day",
                        rlimits.map { it to it },
                        curLimit
                    ) { v -> Repo.update { st -> st.copy(cfg = JSONObject(st.cfg.toString()).put("rlimit", v)) } }
                },
                trailing = { BasicText(curLimit, style = LvType.small.copy(fontSize = 13.5.sp, color = c.grey), maxLines = 1) }
            )
            SettingRow(
                "lock",
                "Phone lock",
                "Lock the phone again and again until you sit down to what you chose to do",
                onClick = { onPage("lock") }
            )
            SettingRow(
                "clock",
                "My routine and alarms",
                "See them, stop them. Set your day by talking to your helper",
                onClick = { onPage("plan") }
            )
        }
        SettingsGroup("Learn") {
            SettingRow(
                "ask",
                "Chat with Saathi",
                "Ask anything. Uses your notes when they help, and answers from general knowledge when they do not",
                onClick = { onPage("ask") }
            )
            SettingRow(
                "doc",
                "Open a PDF",
                "Read any PDF here and ask Saathi about it",
                onClick = { onPage("pdf") }
            )
            SettingRow(
                "img",
                "Photo → note",
                "Page, slide or board to a note",
                onClick = { toast(ctx, "Open Ask Saathi and attach a photo") }
            )
        }
        SettingsGroup("Checks") {
            SettingRow(
                "doc",
                "Reel counter check",
                "See what the reel counter read, if a reel is wrong",
                onClick = { onPage("rlog") }
            )
        }
        Spacer(Modifier.height(16.dp))
    }
    picker?.let { pk -> SettingPickerSheet(pk) { picker = null } }
}

/** Shown once to people who agreed to the older policy. "Not now" keeps the app, with the new features off. */
@Composable
fun PolicyChangedScreen(onAgree: () -> Unit, onLater: () -> Unit) {
    val c = LvTheme.colors
    LvScreen {
        BasicText("Privacy Policy updated", style = LvType.strong.copy(fontSize = 24.sp, color = c.ink), modifier = Modifier.padding(top = 24.dp))
        BasicText(app.learnvault.LvPolicy.WHAT, style = LvType.body.copy(fontSize = 14.sp, color = c.grey, lineHeight = 21.sp), modifier = Modifier.padding(top = 14.dp))
        BasicText("I agree", style = LvType.strong.copy(fontSize = 17.sp, color = c.orange), modifier = Modifier.lvClick(onClick = onAgree).padding(vertical = 18.dp))
        BasicText("Not now", style = LvType.body.copy(fontSize = 14.sp, color = c.grey), modifier = Modifier.lvClick(onClick = onLater).padding(vertical = 10.dp))
    }
}
