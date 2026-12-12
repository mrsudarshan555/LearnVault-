package app.learnvault.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Connectors
import app.learnvault.Store
import app.learnvault.data.CustomConnectors
import app.learnvault.ui.components.LvCard
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvScreen
import app.learnvault.ui.components.LvSectionTitle
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvSwitch
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun ConnectorsScreen(mode: String, onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }
    var connected by remember { mutableStateOf(Connectors.claudeConnected(ctx)) }
    var showKey by remember { mutableStateOf(false) }
    var keyText by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf(CustomConnectors.list(ctx)) }
    var iconsOnly by remember { mutableStateOf(CustomConnectors.iconsOnly(ctx)) }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var customOpen by remember { mutableStateOf(false) }

    LvScreen {
        LvTopBar(title = "Connectors", onBack = onBack, titleSize = 30,
            subtitle = if (mode == "p5browse") "Browse" else if (mode == "p5custom") "Your own" else null)
        BasicText(
            "Two connectors work fully: Claude and YouTube. Everything else is a native tool Saathi can use when switched on.",
            style = LvType.body.copy(color = c.grey)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            LvChip("All", on = mode == "p5conn", onClick = { onPage("p5conn") })
            LvChip("Browse", on = mode == "p5browse", onClick = { onPage("p5browse") })
            LvChip("Custom", on = mode == "p5custom", onClick = { onPage("p5custom") })
        }

        if (mode == "p5custom") {
            LvSectionTitle("Add a connector")
            LvCard(padding = 14.dp) {
                LvInput(name, { name = it }, placeholder = "Name")
                Spacer(Modifier.height(8.dp))
                LvInput(url, { url = it }, placeholder = "https://…")
                Spacer(Modifier.height(10.dp))
                LvPill("Save", {
                    if (name.isBlank() || !url.startsWith("https://")) toast(ctx, "A name and an https link are needed")
                    else {
                        CustomConnectors.add(ctx, name, url)
                        custom = CustomConnectors.list(ctx); name = ""; url = ""
                        toast(ctx, "Saved. Custom connectors start working in a coming update")
                    }
                }, modifier = Modifier.fillMaxWidth())
            }
            LvSectionTitle("Your connectors")
            if (custom.isEmpty()) BasicText("No custom connector yet.", style = LvType.small.copy(color = c.grey))
            custom.forEachIndexed { i, o ->
                LvCard(modifier = Modifier.padding(bottom = 8.dp), padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            BasicText(o.optString("n"), style = LvType.label.copy(color = c.ink))
                            BasicText(o.optString("u"), style = LvType.small.copy(color = c.grey), maxLines = 1)
                        }
                        LvCircleButton("trash", {
                            CustomConnectors.remove(ctx, i); custom = CustomConnectors.list(ctx)
                        }, size = 38.dp, description = "Remove")
                    }
                }
            }
            return@LvScreen
        }

        LvSectionTitle("Connected")
        LvCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Claude", style = LvType.strong.copy(fontSize = 17.sp, color = c.ink))
                    BasicText(
                        if (connected) "Your own Anthropic key. Used only for questions you send to Claude."
                        else "Add an Anthropic API key to ask a second AI.",
                        style = LvType.small.copy(color = c.grey)
                    )
                }
                LvSwitch(on = connected, onChange = { on ->
                    if (on) showKey = true else {
                        Connectors.setClaudeKey(ctx, ""); connected = false; toast(ctx, "Claude disconnected")
                    }
                })
            }
            if (connected) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LvChip("Connected", on = true)
                    LvChip("Change key", onClick = { showKey = true })
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LvCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("YouTube", style = LvType.strong.copy(fontSize = 17.sp, color = c.ink))
                    BasicText("Search and read public videos. No key needed.", style = LvType.small.copy(color = c.grey))
                }
                LvChip("On", on = true)
            }
        }

        LvSectionTitle("Tools")
        LvCard(padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    BasicText("Show icon-only connectors", style = LvType.body.copy(color = c.ink))
                    BasicText("Smaller cards in the AI settings.", style = LvType.small.copy(color = c.grey))
                }
                LvSwitch(on = iconsOnly, onChange = { on ->
                    iconsOnly = on; CustomConnectors.setIconsOnly(ctx, on)
                })
            }
            Spacer(Modifier.height(10.dp))
            LvChip("Open Tools", onClick = { onPage("p5tools") })
        }

        Spacer(Modifier.height(16.dp))
        BasicText(
            "The Claude key is kept only in this phone's private storage and sent only to api.anthropic.com.",
            style = LvType.small.copy(color = c.grey)
        )
    }

    if (showKey) {
        LvSheet(onDismiss = { if (!checking) showKey = false }) {
            BasicText("Connect Claude", style = LvType.title.copy(fontSize = 24.sp, color = c.ink))
            BasicText("Paste the Anthropic API key. It starts with sk-ant-", style = LvType.small.copy(color = c.grey))
            Spacer(Modifier.height(10.dp))
            LvInput(keyText, { keyText = it }, placeholder = "sk-ant-…")
            Spacer(Modifier.height(12.dp))
            LvPill(if (checking) "Checking…" else "Connect", {
                if (keyText.isBlank() || checking) return@LvPill
                checking = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) { Connectors.checkClaude(ctx, keyText.trim()) }
                    checking = false
                    if (result == "ok") {
                        connected = true; showKey = false; keyText = ""; toast(ctx, "Claude is connected")
                    } else toast(ctx, result.take(140))
                }
            }, enabled = !checking, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            LvPill("Cancel", { if (!checking) showKey = false }, secondary = true, modifier = Modifier.fillMaxWidth())
        }
    }
}
