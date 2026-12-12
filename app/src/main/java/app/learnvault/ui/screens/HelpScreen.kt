package app.learnvault.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.data.Repo
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.lvClick
import app.learnvault.ui.components.openUrl
import app.learnvault.ui.components.toast
import app.learnvault.ui.icons.LvIcon
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType

private val FAQ = listOf(
    "Is my audio saved or uploaded?" to "No. Sound is turned into text on your phone and thrown away straight after. Only the text and your goal are sent to the AI to write the summary.",
    "Why does it say about 14 videos?" to "Videos are counted from pauses in the sound, so the number is approximate. You can merge clips or mark one as “Not a video”.",
    "It says an app may be blocking audio capture" to "Some apps do not allow their sound to be captured. LearnVault will tell you instead of pretending it works. Try another app or player.",
    "Does it work in my language?" to "Yes. Transcripts and summaries follow the language of the video. You can also pick a summary language in Settings.",
    "Are phone calls captured?" to "Never. LearnVault only listens to media playback, not calls or your own voice.",
    "How do I delete everything?" to "Settings → Privacy and data → Delete all my data."
)

@Composable
fun HelpScreen(onBack: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    var open by remember { mutableStateOf<Int?>(null) }
    var feedback by remember { mutableStateOf("") }
    LvScreen {
        LvTopBar(title = "Help", onBack = onBack)
        FAQ.forEachIndexed { i, (q, a) ->
            Column(
                Modifier.fillMaxWidth().padding(vertical = 12.dp).lvClick {
                    open = if (open == i) null else i
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicText(q, style = LvType.label.copy(fontSize = 14.5.sp, color = c.ink), modifier = Modifier.weight(1f))
                    LvIcon("chev", size = 16.dp, tint = c.grey)
                }
                if (open == i) {
                    BasicText(
                        a,
                        style = LvType.body.copy(fontSize = 13.5.sp, color = c.grey, lineHeight = 20.sp),
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                Spacer(Modifier.height(1.dp))
            }
        }
        BasicText(
            "Send us feedback",
            style = LvType.small.copy(fontSize = 13.sp, color = c.grey),
            modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 8.dp)
        )
        LvInput(feedback, { feedback = it }, placeholder = "Tell us what to improve", singleLine = false, minHeight = 96.dp, maxLines = 5)
        Spacer(Modifier.height(12.dp))
        LvPill("Send feedback", {
            if (feedback.trim().isEmpty()) { toast(ctx, "Write something first"); return@LvPill }
            feedback = ""
            toast(ctx, "Thanks for your feedback!")
        }, modifier = Modifier.fillMaxWidth())
        BasicText(
            "support@learnvault.app",
            style = LvType.small.copy(fontSize = 13.sp, color = c.grey, textAlign = TextAlign.Center),
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp).lvClick {
                openUrl(ctx, "mailto:support@learnvault.app")
            }
        )
    }
}

@Composable
fun AboutScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val state by Repo.state.collectAsState()
    LvScreen {
        LvTopBar(title = "About", onBack = onBack)
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText("LearnVault", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 38.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Normal, color = c.ink))
            BasicText("Version 4.129", style = LvType.small.copy(fontSize = 12.sp, color = c.grey), modifier = Modifier.padding(top = 6.dp))
            BasicText(
                "Whatever we saw and learned, count it and save the notes on your phone.",
                style = LvType.body.copy(fontSize = 14.sp, color = c.grey, lineHeight = 21.sp, textAlign = TextAlign.Center),
                modifier = Modifier.padding(top = 16.dp, start = 12.dp, end = 12.dp)
            )
        }
        LvCard(padding = 6.dp) {
            Row(
                Modifier.fillMaxWidth().lvClick { onPage("terms") }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LvIcon("doc", size = 16.dp, tint = c.ink)
                BasicText("Terms and Conditions", style = LvType.label.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.weight(1f))
                LvIcon("chev", size = 18.dp, tint = c.grey)
            }
            Row(
                Modifier.fillMaxWidth().lvClick { onPage("privacy") }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LvIcon("shield", size = 16.dp, tint = c.ink)
                BasicText("Privacy Policy", style = LvType.label.copy(fontSize = 14.sp, color = c.ink), modifier = Modifier.weight(1f))
                LvIcon("chev", size = 18.dp, tint = c.grey)
            }
        }
        Spacer(Modifier.height(16.dp))
        BasicText(
            if (state.prem) "Premium plan: ${state.plan}" else "Free plan",
            style = LvType.small.copy(fontSize = 12.sp, color = c.grey)
        )
    }
}
