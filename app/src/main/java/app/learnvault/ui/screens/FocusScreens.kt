package app.learnvault.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Alarms
import app.learnvault.AppLock
import app.learnvault.Bedtime
import app.learnvault.FocusGuard
import app.learnvault.Store
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import app.learnvault.ui.theme.LvFonts
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FocusScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var minutes by remember { mutableStateOf(25) }
    var strict by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0L) }
    var status by remember { mutableStateOf(FocusGuard.status(ctx)) }
    val running = status.optBoolean("on")
    val remaining = Math.max(0L, status.optLong("until") - System.currentTimeMillis())

    LaunchedEffect(running) {
        while (FocusGuard.status(ctx).optBoolean("on")) {
            tick = System.currentTimeMillis()
            status = FocusGuard.status(ctx)
            kotlinx.coroutines.delay(1000)
        }
        status = FocusGuard.status(ctx)
    }

    LvScreen {
        LvTopBar(title = "Focus", subtitle = "One thing at a time", onBack = onBack, serif = true, titleSize = 32)
        if (running) {
            LvCard(padding = 20.dp) {
                BasicText(
                    "%02d:%02d".format((remaining / 60000).toInt(), ((remaining / 1000) % 60).toInt()),
                    style = LvType.title.copy(fontSize = 52.sp, color = c.ink)
                )
                BasicText(if (status.optBoolean("paused")) "On a break" else "Focus is running", style = LvType.small.copy(color = c.grey))
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LvChip(if (status.optBoolean("paused")) "Resume" else "Break", onClick = {
                        val paused = !status.optBoolean("paused")
                        FocusGuard.setPaused(ctx, paused, 0L)
                        status = FocusGuard.status(ctx)
                    })
                    LvChip("End session", onClick = {
                        val r = FocusGuard.requestStop(ctx)
                        if (r == "locked") toast(ctx, "You chose a strict session. Finish it or pass its quiz.")
                        else FocusGuard.stop(ctx)
                        status = FocusGuard.status(ctx)
                    })
                }
                if (status.optBoolean("strict")) {
                    Spacer(Modifier.height(8.dp))
                    BasicText("Strict mode: the phone keeps the rules until the timer really ends.", style = LvType.small.copy(color = c.grey))
                }
            }
        } else {
            BasicText("Choose a block. During it the phone can hide the feed, quiet notifications and keep your chosen apps closed.",
                style = LvType.body.copy(color = c.grey))
            LvSectionTitle("Length")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(15, 25, 50, 90).forEach { m ->
                    LvChip("$m min", on = minutes == m, onClick = { minutes = m })
                }
            }
            Spacer(Modifier.height(12.dp))
            LvCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText("Strict session", style = LvType.label.copy(color = c.ink))
                        BasicText("Cannot be stopped early without passing a quiz.", style = LvType.small.copy(color = c.grey))
                    }
                    LvSwitch(on = strict, onChange = { strict = it })
                }
            }
            Spacer(Modifier.height(14.dp))
            LvPill("Start $minutes minutes", {
                val until = System.currentTimeMillis() + minutes * 60_000L
                val json = JSONObject().put("until", until).put("strict", strict)
                    .put("notif", true).put("yt", true).put("social", true).put("yhome", true).put("fc", true)
                val err = FocusGuard.start(ctx, json.toString())
                if (err != null) toast(ctx, err.take(160))
                status = FocusGuard.status(ctx)
            }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            BasicText("YouTube and social feeds are hidden while focus runs. You can change this in Settings.",
                style = LvType.small.copy(color = c.grey))
        }
    }
}

@Composable
fun AlarmsScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(Alarms.describe(ctx)) }
    var time by remember { mutableStateOf("06:00") }
    var label by remember { mutableStateOf("Wake up") }
    var adding by remember { mutableStateOf(false) }

    LvScreen {
        LvTopBar(title = "Alarms", onBack = onBack,
            actions = { LvCircleButton("plus", { adding = !adding }, description = "Add alarm") })
        BasicText("A ringing alarm can ask revision questions before it stops. Set that in Revision.",
            style = LvType.body.copy(color = c.grey))
        if (adding) {
            LvSectionTitle("New alarm")
            LvInput(time, { time = it }, placeholder = "06:00")
            Spacer(Modifier.height(8.dp))
            LvInput(label, { label = it }, placeholder = "Label")
            Spacer(Modifier.height(10.dp))
            LvPill("Save alarm", {
                val r = Alarms.set(ctx, JSONObject().put("time", time.trim()).put("label", label.trim()))
                if (r.optBoolean("ok")) { adding = false; list = Alarms.describe(ctx); toast(ctx, "Alarm saved") }
                else toast(ctx, r.optString("error", "Could not save"))
            }, modifier = Modifier.fillMaxWidth())
        }
        LvSectionTitle("Your alarms")
        if (list.length() == 0) BasicText("No alarms yet.", style = LvType.small.copy(color = c.grey))
        for (i in 0 until list.length()) {
            val a = list.optJSONObject(i) ?: continue
            LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        BasicText(a.optString("time", "--:--"), style = LvType.title.copy(fontSize = 30.sp, color = c.ink))
                        BasicText(
                            a.optString("label").ifBlank { if (a.optString("kind") == "repeating") "Repeating" else "One time" } +
                                " · next " + a.optString("next"),
                            style = LvType.small.copy(color = c.grey)
                        )
                    }
                    LvCircleButton("trash", {
                        Alarms.cancel(ctx, a.optString("id")); list = Alarms.describe(ctx)
                    }, size = 38.dp, description = "Delete")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LvCard(onClick = { onPage("alarmperm") }, padding = 14.dp) {
            BasicText("Alarm permissions", style = LvType.label.copy(color = c.ink))
            BasicText(if (Alarms.canExact(ctx)) "Exact alarms are allowed" else "Allow exact alarms so they ring on time",
                style = LvType.small.copy(color = c.grey))
        }
    }
}

@Composable
fun AlarmPermScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    LvScreen {
        LvTopBar(title = "Alarm permissions", onBack = onBack)
        BasicText("Android may delay alarms to save battery. These two switches keep LearnVault alarms on time.",
            style = LvType.body.copy(color = c.grey))
        LvSectionTitle("Exact alarms")
        BasicText(if (Alarms.canExact(ctx)) "Allowed on this phone." else "Not allowed yet.",
            style = LvType.body.copy(color = c.ink))
        Spacer(Modifier.height(10.dp))
        LvPill("Open alarm settings", {
            try {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { toast(ctx, "Open Settings > Apps > LearnVault > Alarms") }
        }, modifier = Modifier.fillMaxWidth())
        LvSectionTitle("Notifications")
        BasicText("Allow LearnVault notifications so reminders can appear.", style = LvType.body.copy(color = c.ink))
        Spacer(Modifier.height(10.dp))
        LvPill("Open notification settings", {
            try {
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) { toast(ctx, "Open Settings > Apps > LearnVault > Notifications") }
        }, secondary = true, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun BedtimeScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var status by remember { mutableStateOf(Bedtime.status(ctx)) }
    var on by remember { mutableStateOf(status.optBoolean("on")) }
    var bed by remember { mutableStateOf(status.optString("bed", "23:00")) }
    var wake by remember { mutableStateOf(status.optString("wake", "06:30")) }
    var lock by remember { mutableStateOf(status.optBoolean("lock", true)) }
    var alarm by remember { mutableStateOf(status.optBoolean("alarm", false)) }

    LvScreen {
        LvTopBar(title = "Bedtime", onBack = onBack, serif = true, titleSize = 32)
        BasicText("A gentle reminder before bed, a quiet phone at night and a short morning summary.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Bedtime is on", style = LvType.label.copy(color = c.ink))
                    BasicText("Reminder, lock and summary follow these times.", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = on, onChange = { on = it })
            }
        }
        LvSectionTitle("Sleep and wake")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                BasicText("Bed", style = LvType.small.copy(color = c.grey))
                LvInput(bed, { bed = it }, placeholder = "23:00")
            }
            Column(Modifier.weight(1f)) {
                BasicText("Wake", style = LvType.small.copy(color = c.grey))
                LvInput(wake, { wake = it }, placeholder = "06:30")
            }
        }
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Lock chosen apps at night", style = LvType.label.copy(color = c.ink))
                    BasicText("Uses App lock. You can change the apps there.", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = lock, onChange = { lock = it })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Wake-up alarm", style = LvType.label.copy(color = c.ink))
                    BasicText("Rings at the wake time.", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = alarm, onChange = { alarm = it })
            }
        }
        Spacer(Modifier.height(14.dp))
        LvPill("Save", {
            val err = Bedtime.save(ctx, JSONObject().put("on", on).put("bed", bed).put("wake", wake)
                .put("remind", 30).put("lock", lock).put("alarm", alarm).toString())
            if (err != null) toast(ctx, err.take(160)) else { status = Bedtime.status(ctx); toast(ctx, "Bedtime saved") }
        }, modifier = Modifier.fillMaxWidth())
        if (status.optBoolean("on")) {
            Spacer(Modifier.height(8.dp))
            LvPill("Skip tonight", {
                val err = Bedtime.skipTonight(ctx)
                if (err != null) toast(ctx, err.take(160)) else { status = Bedtime.status(ctx); toast(ctx, "Skipped for tonight") }
            }, secondary = true, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(10.dp))
        LvCard(onClick = { onPage("applock") }, padding = 14.dp) {
            BasicText("Choose the apps", style = LvType.label.copy(color = c.ink))
            BasicText("${status.optInt("apps")} apps are chosen for app lock.", style = LvType.small.copy(color = c.grey))
        }
    }
}

@Composable
fun AppLockScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(AppLock.chosen(ctx)) }
    var on by remember { mutableStateOf(AppLock.status(ctx).optBoolean("on")) }
    var installing by remember { mutableStateOf(AppLock.installed(ctx)) }

    LvScreen {
        LvTopBar(title = "App lock", onBack = onBack)
        BasicText("Chosen apps ask for a slow, deliberate unlock. LearnVault can also close them during focus and bedtime.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("App lock is on", style = LvType.label.copy(color = c.ink))
                    BasicText("${chosen.size} apps chosen", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = on, onChange = { on = it })
            }
        }
        LvSectionTitle("Apps")
        if (installing.length() == 0) BasicText("No launchable apps were found.", style = LvType.small.copy(color = c.grey))
        for (i in 0 until installing.length()) {
            val a = installing.optJSONObject(i) ?: continue
            val pkg = a.optString("p")
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                BasicText(a.optString("n", pkg), modifier = Modifier.weight(1f), style = LvType.body.copy(color = c.ink))
                LvSwitch(on = pkg in chosen, onChange = { yes ->
                    chosen = if (yes) chosen + pkg else chosen - pkg
                })
            }
        }
        Spacer(Modifier.height(12.dp))
        LvPill("Save app lock", {
            val a = JSONArray(); chosen.sorted().forEach { a.put(it) }
            val err = AppLock.save(ctx, JSONObject().put("on", on && chosen.isNotEmpty()).put("pkgs", a).put("mins", 0).toString())
            if (err != null) toast(ctx, err.take(160)) else toast(ctx, "App lock saved")
        }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
fun ReelCounterScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val store = remember { Store(ctx) }
    var videos by remember { mutableStateOf(store.trkVideos) }
    var reels by remember { mutableStateOf(store.trkReels) }
    var limit by remember { mutableStateOf(store.reelLimit) }
    var lang by remember { mutableStateOf(store.speechLang) }

    LvScreen {
        LvTopBar(title = "Reel counter", onBack = onBack)
        BasicText("Counts what you watch so the day's number is honest. Nothing is recorded when this is off.",
            style = LvType.body.copy(color = c.grey))
        LvCard(modifier = Modifier.padding(top = 12.dp), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Count videos", style = LvType.label.copy(color = c.ink))
                    BasicText("YouTube and long videos", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = videos, onChange = { videos = it; store.trkVideos = it })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Count reels and shorts", style = LvType.label.copy(color = c.ink))
                    BasicText("The quick ones", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = reels, onChange = { reels = it; store.trkReels = it })
            }
        }
        LvSectionTitle("Daily nudge")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(20, 40, 60, 0).forEach { n ->
                LvChip(if (n == 0) "Off" else "$n reels", on = limit == n, onClick = { limit = n; store.reelLimit = n })
            }
        }
        LvSectionTitle("Speech language")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LvChip("Hindi / Hinglish", on = lang == "hi", onClick = { lang = "hi"; store.speechLang = "hi" })
            LvChip("Indian English", on = lang == "en", onClick = { lang = "en"; store.speechLang = "en" })
        }
        Spacer(Modifier.height(16.dp))
        BasicText("The number appears on Home and in the daily summary.", style = LvType.small.copy(color = c.grey))
    }
}
