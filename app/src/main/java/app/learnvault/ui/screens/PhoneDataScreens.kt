package app.learnvault.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Store
import app.learnvault.data.Backup
import app.learnvault.data.P8Store
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import app.learnvault.ui.theme.ThemeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.rememberCoroutineScope

/*
 * The old "Study tools" hub (p8hub) with its two extra groups "Chat powers" and "Phone", and the "Phone & data" page (p8settings).
 * The switches are stored in the P8 data (bio, amoled, large, wifiOnly, autoBackup, mode, toolGroup), as the old page did.
 */

private fun flag(ctx: Context, k: String): Boolean = try { P8Store.read(ctx).optBoolean(k) } catch (e: Throwable) { false }
private fun setFlag(ctx: Context, k: String, v: Boolean) { try { val o = P8Store.read(ctx); o.put(k, v); P8Store.write(ctx, o) } catch (e: Throwable) { } }

private data class HubCard(val route: String, val title: String, val sub: String, val icon: String)

private val HUB_CARDS: List<HubCard> = listOf(
    HubCard("p8heat", "Heatmap", "A year of studying, one square a day", "doc"),
    HubCard("p8timeline", "Timeline", "Everything you did, day by day", "doc"),
    HubCard("p8cards", "Flashcards", "Decks, swipe and your own cards", "layers"),
    HubCard("p8mind", "Mind map", "A note as circles and lines", "doc"),
    HubCard("p8gloss", "Glossary", "All “Words to know” in one place", "book"),
    HubCard("p8exam", "Exam & mock", "Countdown, timer and score", "clock"),
    HubCard("p8habits", "Habits", "Small daily ticks", "shield"),
    HubCard("p8high", "Highlights", "Lines worth keeping", "bm"),
    HubCard("p8doubts", "Doubts", "What still needs an answer", "doc"),
    HubCard("p8insight", "Insights", "Your best hour, day and weak spot", "spark"),
    HubCard("p8ach", "Achievements", "Only real study badges", "star"),
    HubCard("p8lib", "Library", "Notes, files and links", "notes"),
    HubCard("p8prompts", "My shortcuts", "Your own chat prompts", "doc"),
    HubCard("p8settings", "Phone & data", "Lock, dark mode, data and backup", "doc")
)

@Composable
fun StudyHubScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val t = tick
    val bio = flag(ctx, "bio"); val amoled = flag(ctx, "amoled"); val large = flag(ctx, "large"); val wifi = flag(ctx, "wifiOnly"); val backup = flag(ctx, "autoBackup")
    val mode = try { P8Store.read(ctx).optString("mode", "Normal").ifBlank { "Normal" } } catch (e: Throwable) { "Normal" }

    val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    val bioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) { setFlag(ctx, "bio", true); toast(ctx, "App lock on") } else toast(ctx, "App lock was not turned on")
        tick++
    }

    @Composable
    fun valText(v: String) = BasicText(v, style = LvType.small.copy(fontSize = 12.sp, color = c.grey), maxLines = 1)

    LvScreen {
        LvTopBar(title = "Study tools", onBack = onBack, serif = true)
        HUB_CARDS.chunked(2).forEachIndexed { i, row ->
            Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { h ->
                    val shape = RoundedCornerShape(20.dp)
                    Column(
                        modifier = Modifier.weight(1f).heightIn(min = 112.dp)
                            .shadow(10.dp, shape, ambientColor = Color(0x0F000000), spotColor = Color(0x0F000000))
                            .background(c.card, shape).border(1.dp, c.line, shape).lvClick(onClick = { onPage(h.route) }).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(Modifier.size(36.dp).background(c.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { LvIcon(h.icon, size = 20.dp, tint = c.orange) }
                        BasicText(h.title, style = LvType.strong.copy(fontSize = 14.sp, color = c.ink))
                        BasicText(h.sub, style = LvType.small.copy(fontSize = 11.sp, lineHeight = 15.4.sp, color = c.grey))
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        SettingsGroup("Chat powers") {
            SettingRow("spark", "Tutor modes", "ELI5, Feynman, Socratic, Debate, Exam", trailing = { valText(mode) })
            SettingRow("doc", "My shortcuts", "Prompts you can use in any chat", onClick = { onPage("p8prompts") })
            SettingRow("ask", "Find in chat", "Star messages and search inside a chat", onClick = { onPage("p8chatsearch") })
            SettingRow("doc", "Ask with a note", "Type @ to pick a note, /quiz, /note, /pdf or /remember", onClick = { onPage("p8at") })
        }
        SettingsGroup("Phone") {
            SettingRow("lock", "App lock", if (bio) "Fingerprint or phone PIN is on" else "Ask for fingerprint or PIN when LearnVault opens",
                onClick = {
                    if (bio) { setFlag(ctx, "bio", false); toast(ctx, "App lock off"); tick++ }
                    else {
                        val i = if (km != null && km.isDeviceSecure) km.createConfirmDeviceCredentialIntent("LearnVault", "Confirm to turn on app lock") else null
                        if (i != null) bioLauncher.launch(i) else toast(ctx, "Set a phone PIN or fingerprint first")
                    }
                }, trailing = { valText(if (bio) "On" else "Off") })
            SettingRow("moon", "AMOLED black", "Pure black in dark mode", onClick = {
                setFlag(ctx, "amoled", !amoled); ThemeState.setFlags(!amoled, large); tick++
            }, trailing = { valText(if (amoled) "On" else "Off") })
            SettingRow("doc", "Large text", "Bigger chat and note text", onClick = {
                setFlag(ctx, "large", !large); ThemeState.setFlags(amoled, !large); tick++
            }, trailing = { valText(if (large) "On" else "Off") })
            SettingRow("wifi", "Heavy work on Wi-Fi only", "PDF and video work waits for Wi-Fi", onClick = {
                setFlag(ctx, "wifiOnly", !wifi); try { Store(ctx).wifiOnly = !wifi } catch (e: Throwable) { }; tick++
            }, trailing = { valText(if (wifi) "On" else "Off") })
            SettingRow("doc", "Weekly backup", "One backup file automatically each week", onClick = {
                setFlag(ctx, "autoBackup", !backup)
                if (!backup) try { val o = P8Store.read(ctx); o.put("lastBackup", System.currentTimeMillis()); P8Store.write(ctx, o) } catch (e: Throwable) { }
                toast(ctx, if (!backup) "Weekly backup on" else "Weekly backup off"); tick++
            }, trailing = { valText(if (backup) "On" else "Off") })
        }
    }
}

/** p8settings: "Phone & data" */
@Composable
fun P8SettingsScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var group by remember { mutableStateOf(try { P8Store.read(ctx).optString("toolGroup", "Auto").ifBlank { "Auto" } } catch (e: Throwable) { "Auto" }) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) { toast(ctx, "No file chosen"); return@rememberLauncherForActivityResult }
        scope.launch { val msg = withContext(Dispatchers.IO) { Backup.restore(ctx, uri) }; toast(ctx, msg) }
    }
    LvScreen {
        LvTopBar(title = "Phone & data", onBack = onBack, serif = true)
        LvCard(padding = 14.dp) {
            BasicText("Lock and comfort", style = LvType.title.copy(fontSize = 20.sp, color = c.ink))
            BasicText(
                "Use the switch on the Study tools page. App lock asks Android for your fingerprint, face or phone PIN; LearnVault never sees the fingerprint. AMOLED black only changes colours. Large text increases the chat and note reading size.",
                style = LvType.body.copy(fontSize = 13.sp, lineHeight = 19.5.sp, color = c.grey), modifier = Modifier.padding(top = 6.dp)
            )
        }
        BasicText("Data", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp))
        LvCard(padding = 14.dp) {
            BasicText(
                "Heavy AI work (PDF, long video notes) can wait for Wi-Fi. Backups are written to a file you choose in the share sheet; LearnVault does not upload your notes anywhere.",
                style = LvType.body.copy(fontSize = 14.sp, color = c.ink)
            )
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val pill = RoundedCornerShape(percent = 50)
                Box(
                    Modifier.lvClick(onClick = {
                        scope.launch { val ok = withContext(Dispatchers.IO) { Backup.backupNow(ctx) }; if (!ok) toast(ctx, "Backup failed") }
                    }).shadow(8.dp, pill, ambientColor = Color(0x2E000000), spotColor = Color(0x2E000000)).background(c.pill, pill).padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { BasicText("Backup now", style = LvType.label.copy(fontSize = 16.sp, color = c.pillText)) }
                Box(
                    Modifier.lvClick(onClick = { try { picker.launch("*/*") } catch (e: Exception) { toast(ctx, "No file picker found") } })
                        .background(c.chip, pill).border(1.dp, c.line, pill).padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { BasicText("Restore", style = LvType.label.copy(fontSize = 16.sp, color = c.ink)) }
            }
        }
        BasicText("Tool groups", style = LvType.small.copy(fontSize = 13.sp, color = c.grey), modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 24.dp, bottom = 8.dp))
        LvCard(padding = 14.dp) {
            BasicText(
                "AI gets only the tool groups it needs. Auto is best for most learners. Phone group includes calls, SMS and Do Not Disturb, and every risky action still asks you first.",
                style = LvType.body.copy(fontSize = 13.sp, lineHeight = 19.5.sp, color = c.grey)
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Auto", "Notes", "Study", "Phone", "All").forEach { g ->
                    LvChip(g, on = group == g, onClick = { group = g; try { val o = P8Store.read(ctx); o.put("toolGroup", g); P8Store.write(ctx, o) } catch (e: Throwable) { } })
                }
            }
            Spacer(Modifier.height(12.dp))
            LvPill("Use this group", onClick = { toast(ctx, "Tool group: $group") }, modifier = Modifier.fillMaxWidth())
        }
    }
}
