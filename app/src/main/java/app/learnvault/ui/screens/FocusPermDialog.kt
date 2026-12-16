package app.learnvault.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.learnvault.FocusPerm
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType

/** Shown by Start when the chosen rules need a phone permission that is still off. Each row opens its own settings screen. */
@Composable
fun FocusPermDialog(needs: List<FocusPerm.Need>, onStartAnyway: () -> Unit, onClose: () -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    Dialog(onDismissRequest = onClose) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(c.base).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            BasicText("Turn these on first", style = LvType.strong.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = c.ink))
            BasicText(
                "Without them the rules you chose will not block anything. Turn one on, come back, and tap Start again.",
                style = LvType.small.copy(fontSize = 12.5.sp, color = c.grey)
            )
            for (n in needs) {
                Spacer(Modifier.height(2.dp))
                BasicText(n.title, style = LvType.label.copy(fontSize = 14.sp, color = c.ink))
                BasicText(n.why, style = LvType.small.copy(fontSize = 12.sp, color = c.grey))
                LvPill("Open " + n.title, {
                    try { ctx.startActivity(FocusPerm.intentFor(ctx, n.id)) }
                    catch (e: Throwable) {
                        try { ctx.startActivity(FocusPerm.fallback(ctx)) } catch (x: Throwable) { toast(ctx, "Open Settings and turn on " + n.title) }
                    }
                }, modifier = Modifier.fillMaxWidth(), secondary = true)
            }
            Spacer(Modifier.height(4.dp))
            LvPill("Start anyway", onStartAnyway, modifier = Modifier.fillMaxWidth(), secondary = true)
            LvPill("Cancel", onClose, modifier = Modifier.fillMaxWidth())
        }
    }
}
