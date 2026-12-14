package app.learnvault.ui.screens

// "Remind me" sheet for a note or video note (HTML remindAsk, index.html 2319). Not compiled here.

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.NoteRemind
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.toast
import app.learnvault.ui.theme.LvFonts
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import java.util.Calendar

@Composable
fun RemindSheet(id: String, title: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    fun at(h: Int, d: Int): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, d); set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val now = System.currentTimeMillis()
    val evening = if (at(19, 0) < now) at(19, 1) else at(19, 0)
    val options = listOf(
        "In 1 hour" to now + 3_600_000L,
        "This evening \u00B7 7 PM" to evening,
        "Tomorrow \u00B7 8 AM" to at(8, 1),
        "In 3 days \u00B7 8 AM" to at(8, 3),
        "Next week \u00B7 8 AM" to at(8, 7)
    )
    LvSheet(onDismiss) {
        BasicText("Remind me", style = LvType.strong.copy(fontFamily = LvFonts.serif, fontSize = 24.sp, color = LvTheme.colors.ink))
        Column(Modifier.padding(top = 14.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (label, t) ->
                LvPill(label, {
                    NoteRemind.set(ctx, id, title.ifBlank { "Your note" }, t)
                    toast(ctx, "I will remind you")
                    onDismiss()
                }, modifier = Modifier.fillMaxWidth(), secondary = true)
            }
        }
        LvPill("Cancel", onDismiss, modifier = Modifier.fillMaxWidth(), secondary = true)
    }
}
