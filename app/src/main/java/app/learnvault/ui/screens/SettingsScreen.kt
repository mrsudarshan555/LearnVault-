package app.learnvault.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import app.learnvault.ui.theme.ThemeState
import org.json.JSONObject

@Composable
private fun SettingRow(
    icon: String,
    title: String,
    sub: String = "",
    onClick: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null
) {
    val c = LvTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.lvClick(onClick = onClick) else Modifier)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(34.dp).background(c.chip, CircleShape),
            contentAlignment = Alignment.Center
        ) { LvIcon(icon, size = 17.dp, tint = c.ink) }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            BasicText(title, style = LvType.label.copy(color = c.ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotBlank()) BasicText(sub, style = LvType.small.copy(color = c.grey), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) trailing() else if (onClick != null) LvIcon("chev", size = 15.dp, tint = c.grey)
    }
}

@Composable
fun SettingsScreen(onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    var showAbout by remember { mutableStateOf(false) }
    val name = state.displayName.ifBlank { "Learner" }
    val lang = state.lang

    LvScreen {
        LvTopBar(title = "Settings", titleSize = 32)
        LvCard(onClick = { onPage("profile") }, padding = 16.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(54.dp).background(c.ink, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        name.take(1).uppercase(),
                        style = LvType.title.copy(fontSize = 26.sp, color = c.base)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    BasicText(name, style = LvType.strong.copy(fontSize = 19.sp, color = c.ink))
                    BasicText(
                        state.goal.ifBlank { "Set your goal to make notes fit you" },
                        style = LvType.small.copy(color = c.grey), maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                LvIcon("chev", size = 16.dp, tint = c.grey)
            }
        }

        LvSectionTitle("Account")
        LvCard(padding = 6.dp) {
            SettingRow("ask", "Profile", "Name, bio and what you are learning", onClick = { onPage("profile") })
            SettingRow("spark", "LearnVault Premium", if (state.prem) "Active on this phone" else "Plans and features", onClick = { onPage("premium") })
        }

        LvSectionTitle("Learning")
        LvCard(padding = 6.dp) {
            SettingRow("chart", "Daily summary", "Evening recap and focus target", onClick = { onPage("dsum") })
            SettingRow("clock", "Study plan", "Sessions that ring on time", onClick = { onPage("plan") })
            SettingRow("cards", "Flashcards", "Decks and revision", onClick = { onPage("p8cards") })
            SettingRow("notes", "All notes", "Search and read saved notes", onClick = { onPage("allnotes") })
            SettingRow("check", "Revision", "Spaced questions", onClick = { onPage("rev") })
        }

        LvSectionTitle("Assistant")
        LvCard(padding = 6.dp) {
            SettingRow("ask", "Saathi", "Chat, attach files and learn", onClick = { onPage("ask") })
            SettingRow("layers", "Tools", "Choose what the AI may do", onClick = { onPage("p5tools") })
            SettingRow("globe", "Connectors", "Claude, YouTube and custom links", onClick = { onPage("p5conn") })
            SettingRow("spark", "AI settings", "Language, mode and memory", onClick = { onPage("p8settings") })
        }

        LvSectionTitle("Focus and phone")
        LvCard(padding = 6.dp) {
            SettingRow("clock", "Focus", "Timer, strict session and breaks", onClick = { onPage("focus") })
            SettingRow("stop", "Alarms", "Wake up and session alarms", onClick = { onPage("alarmform") })
            SettingRow("check", "Bedtime", "Sleep reminder and morning summary", onClick = { onPage("bedtime") })
            SettingRow("lock", "App lock", "Limit chosen apps", onClick = { onPage("applock") })
            SettingRow("reel", "Reel counter", "Count reels and shorts", onClick = { onPage("lock") })
            SettingRow("chart", "Progress", "Focus, notes and quiz history", onClick = { onPage("prog") })
        }

        LvSectionTitle("Appearance")
        LvCard(padding = 6.dp) {
            SettingRow("set", "Theme", when (ThemeState.mode) {
                "dark" -> "Dark"; "light" -> "Light"; else -> "Follow the phone"
            }, onClick = {
                ThemeState.set(ctx, when (ThemeState.mode) {
                    "system" -> "light"; "light" -> "dark"; else -> "system"
                })
            })
            SettingRow("globe", "Notes language", langLabel(lang), onClick = {
                val order = listOf("Auto", "English", "Hindi", "Hinglish")
                val next = order[(order.indexOf(lang).coerceAtLeast(0) + 1) % order.size]
                Repo.update { st ->
                    val cfg = JSONObject(st.cfg.toString()).put("lang", next)
                    st.copy(cfg = cfg)
                }
            })
            SettingRow("clock", "Notifications", if (state.cfgBool("notif", true)) "On" else "Off", trailing = {
                LvSwitch(on = state.cfgBool("notif", true), onChange = { on ->
                    Repo.update { st -> st.copy(cfg = JSONObject(st.cfg.toString()).put("notif", on)) }
                })
            })
        }

        LvSectionTitle("More")
        LvCard(padding = 6.dp) {
            SettingRow("globe", "Source apps", "Apps whose sound can become notes", onClick = { onPage("srcapps") })
            SettingRow("doc", "Privacy", "What stays on this phone", onClick = { onPage("privacy") })
            SettingRow("doc", "Terms", "Simple terms of use", onClick = { onPage("terms") })
            SettingRow("spark", "About LearnVault", "Version 4.126", onClick = { showAbout = !showAbout })
        }
        if (showAbout) {
            Spacer(Modifier.height(8.dp))
            BasicText(
                "LearnVault turns the videos, notes and doubts in your day into things you remember. " +
                    "Built with a native Android interface; your notes and chats stay in the app's private storage.",
                style = LvType.small.copy(color = c.grey)
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun langLabel(v: String): String = when (v) {
    "hi" -> "Hindi"
    "hg" -> "Hinglish"
    "en" -> "English"
    "Auto" -> "Auto"
    else -> v
}

@Composable
fun ProfileScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    var name by remember { mutableStateOf(state.profString("name")) }
    var bio by remember { mutableStateOf(state.profString("bio")) }
    var goal by remember { mutableStateOf(state.goal) }

    LvScreen {
        LvTopBar(title = "Profile", onBack = onBack)
        BasicText("Your name and goal are used to make notes and answers fit you.", style = LvType.body.copy(color = c.grey))
        LvSectionTitle("About you")
        LvInput(name, { name = it }, placeholder = "Name")
        Spacer(Modifier.height(8.dp))
        LvInput(bio, { bio = it }, placeholder = "One line about you", singleLine = false, maxLines = 4, minHeight = 74.dp)
        Spacer(Modifier.height(8.dp))
        LvInput(goal, { goal = it }, placeholder = "What are you learning? e.g. UPSC, Android, video editing", singleLine = false, maxLines = 4, minHeight = 74.dp)
        Spacer(Modifier.height(14.dp))
        LvPill("Save profile", {
            Repo.update { st ->
                val prof = JSONObject(st.prof.toString()).put("name", name.trim().take(60)).put("bio", bio.trim().take(280))
                st.copy(prof = prof, goal = goal.trim().take(500))
            }
            toast(ctx, "Profile saved")
        }, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(14.dp))
        LvCard(onClick = { onPage("p8settings") }, padding = 15.dp) {
            BasicText("Memory and personalisation", style = LvType.label.copy(color = c.ink))
            BasicText("See and edit what Saathi remembers about you.", style = LvType.small.copy(color = c.grey))
        }
        LvCard(onClick = { onPage("premium") }, padding = 15.dp) {
            BasicText(if (state.prem) "Premium is active" else "LearnVault Premium", style = LvType.label.copy(color = c.ink))
            BasicText("Plans, offline models and more.", style = LvType.small.copy(color = c.grey))
        }
    }
}

@Composable
fun PremiumScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val state by Repo.state.collectAsState()
    LvScreen {
        LvTopBar(title = "Premium", onBack = onBack, serif = true, titleSize = 32)
        BasicText("Everything in LearnVault is free on this phone. Premium adds extras for heavy learners.", style = LvType.body.copy(color = c.grey))
        LvSectionTitle("What Premium adds")
        listOf(
            "Priority AI answers when the free daily limit is busy" to "spark",
            "Longer PDFs and bigger note exports" to "doc",
            "On-phone AI models for offline notes" to "chart",
            "Early access to new study tools" to "layers"
        ).forEach { (text, icon) ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                LvIcon(icon, size = 19.dp, tint = c.orange)
                Spacer(Modifier.width(10.dp))
                BasicText(text, style = LvType.body.copy(color = c.ink))
            }
        }
        Spacer(Modifier.height(16.dp))
        if (state.prem) {
            LvCard { BasicText("Premium is active on this phone.", style = LvType.strong.copy(color = c.ink)) }
        } else {
            LvPill("Restore a purchase", { toast(ctx, "No purchase found on this phone") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            BasicText("Purchases are checked by the store. No card details are kept in LearnVault.", style = LvType.small.copy(color = c.grey))
        }
    }
}

@Composable
fun LegalScreen(kind: String, onBack: () -> Unit) {
    val c = LvTheme.colors
    val title = if (kind == "terms") "Terms" else "Privacy"
    val paragraphs = if (kind == "terms") listOf(
        "LearnVault helps you save notes from videos you choose and revise them later. Use it for your own learning.",
        "You are responsible for the links and files you add. Do not use the app to copy someone else's paid course or to harm another person.",
        "AI answers can be wrong. Check important facts before you rely on them.",
        "The app may change as it improves. These terms are kept short on purpose."
    ) else listOf(
        "Your notes, chats, profile and study data are stored in this app's private storage on this phone.",
        "When you ask Saathi a question, the question and the notes that match it are sent to the AI service. The floating assistant does the same.",
        "The Claude key, if you add one, is stored in private app storage and sent only to Anthropic.",
        "Video links are read from public pages. LearnVault does not upload your files to its own server.",
        "Clearing the app's data removes everything LearnVault saved on this phone."
    )
    LvScreen {
        LvTopBar(title = title, onBack = onBack)
        paragraphs.forEach { p ->
            BasicText(p, modifier = Modifier.padding(bottom = 12.dp), style = LvType.body.copy(color = c.ink, lineHeight = 22.sp))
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
