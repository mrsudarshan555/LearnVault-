package app.learnvault.ui.screens

import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.learnvault.Ai
import app.learnvault.Store
import app.learnvault.data.Chats
import app.learnvault.ui.ScreenState
import app.learnvault.ui.components.LvChip
import app.learnvault.ui.components.LvCircleButton
import app.learnvault.ui.components.LvInput
import app.learnvault.ui.components.LvPill
import app.learnvault.ui.components.LvSheet
import app.learnvault.ui.components.LvTopBar
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.LvType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun AskScreen(onBack: () -> Unit, onPage: (String) -> Unit) {
    val c = LvTheme.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store(ctx) }
    var chatId by remember { mutableStateOf("") }
    var msgs by remember { mutableStateOf<List<Chats.Msg>>(emptyList()) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var history by remember { mutableStateOf(false) }
    var attachments by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var attachmentNames by remember { mutableStateOf<List<String>>(emptyList()) }
    val listState = rememberLazyListState()

    fun open(id: String) { chatId = id; msgs = Chats.msgs(ctx, id) }

    LaunchedEffect(Unit) {
        val first = Chats.all(ctx).firstOrNull()?.optString("id").orEmpty()
        open(if (first.isBlank()) Chats.create(ctx) else first)
        if (ScreenState.askDraft.isNotBlank()) {
            text = ScreenState.askDraft
            ScreenState.askDraft = ""
        }
    }
    LaunchedEffect(msgs.size) {
        if (msgs.isNotEmpty()) listState.animateScrollToItem(msgs.size - 1)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val files = ArrayList<Pair<String, String>>()
        val names = ArrayList<String>()
        for (u in uris.take(3)) {
            try {
                val mime = ctx.contentResolver.getType(u) ?: "application/octet-stream"
                val bytes = ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: continue
                if (bytes.size > 7_000_000) continue
                files.add(mime to Base64.encodeToString(bytes, Base64.NO_WRAP))
                names.add(u.lastPathSegment?.substringAfterLast('/') ?: "file")
            } catch (e: Exception) { }
        }
        attachments = files; attachmentNames = names
    }

    fun send() {
        val q = text.trim()
        if (q.isEmpty() && attachments.isEmpty()) return
        if (busy) return
        if (store.key.isBlank()) {
            msgs = msgs + Chats.Msg("m", "Add your Gemini key in Settings > AI to start chatting.")
            return
        }
        val id = chatId.ifBlank { Chats.create(ctx).also { chatId = it } }
        val attached = if (attachments.isEmpty()) "" else "\n\n[Attached ${attachments.size} file(s)]"
        val shown = q.ifEmpty { "See the attached file" } + attached
        Chats.add(ctx, id, "u", shown)
        msgs = Chats.msgs(ctx, id)
        val files = attachments
        text = ""; attachments = emptyList(); attachmentNames = emptyList(); busy = true
        val historyText = Chats.msgs(ctx, id).dropLast(1).takeLast(12)
            .joinToString("\n") { (if (it.role == "u") "Learner: " else "Saathi: ") + it.text }
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                Ai.ask(store.key, store.goal, store.mode, q, "", historyText, store.memCard, if (files.isEmpty()) null else files)
            }
            val answer = r.data?.optString("answer")?.ifBlank { null }
            val err = r.error
            val out = answer ?: when (err) {
                "key" -> "That Gemini key was refused. Add it again in Settings > AI."
                "rate" -> "The free daily limit is over. Try again later or add another key."
                "network", "wifi" -> "No internet right now. Check the connection and ask again."
                else -> "The answer could not be made right now. Try once more."
            }
            Chats.add(ctx, id, "m", out)
            msgs = Chats.msgs(ctx, id)
            busy = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        LvTopBar(
            title = "Saathi", serif = true, onBack = onBack,
            actions = {
                LvCircleButton("history", { history = true }, size = 40.dp, description = "Chats")
                LvCircleButton("plus", {
                    chatId = Chats.create(ctx); msgs = emptyList()
                }, size = 40.dp, description = "New chat")
            }
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            LvChip("Ask notes", onClick = { onPage("allnotes") })
            LvChip("Tools", onClick = { onPage("p5tools") })
            LvChip("Connectors", onClick = { onPage("p5conn") })
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (msgs.isEmpty()) item("hello") {
                Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
                    BasicText("What do you want to understand today?", style = LvType.title.copy(fontSize = 24.sp, color = c.ink))
                    Spacer(Modifier.height(6.dp))
                    BasicText("Ask about a note, paste a doubt, or attach a photo, PDF or audio file.", style = LvType.body.copy(color = c.grey))
                    Spacer(Modifier.height(18.dp))
                    val ideas = listOf("Explain this simply", "Make a quiz from my notes", "Summarise the attached PDF")
                    ideas.forEach { idea ->
                        LvChip(idea, onClick = { text = idea; send() }, modifier = Modifier.padding(bottom = 8.dp))
                    }
                }
            }
            items(msgs.size, key = { it }) { i ->
                val m = msgs[i]
                val user = m.role == "u"
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (user) Arrangement.End else Arrangement.Start) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (user) 0.86f else 0.94f)
                            .background(if (user) c.ink else c.card, RoundedCornerShape(18.dp))
                            .padding(horizontal = 14.dp, vertical = 11.dp)
                    ) {
                        BasicText(
                            m.text,
                            style = LvType.body.copy(fontSize = 14.5.sp, color = if (user) c.base else c.ink)
                        )
                    }
                }
            }
            if (busy) item("thinking") {
                BasicText("Saathi is thinking...", style = LvType.small.copy(color = c.grey))
            }
            item("space") { Spacer(Modifier.height(8.dp)) }
        }
        if (attachmentNames.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                attachmentNames.take(2).forEach { n ->
                    BasicText(n, style = LvType.small.copy(color = c.grey), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                BasicText("${attachmentNames.size} file(s)", style = LvType.small.copy(color = c.orange))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LvCircleButton("plus", { picker.launch("*/*") }, size = 46.dp, description = "Attach a file")
            LvInput(
                value = text, onValueChange = { text = it }, placeholder = "Message Saathi…",
                singleLine = false, maxLines = 5, minHeight = 46.dp,
                modifier = Modifier.weight(1f)
            )
            LvCircleButton(
                "send", { send() }, size = 46.dp,
                tint = c.pillText, bg = if (busy) c.soft else c.pill,
                description = "Send"
            )
        }
    }

    if (history) {
        LvSheet(onDismiss = { history = false }) {
            BasicText("Saved chats", style = LvType.title.copy(fontSize = 23.sp, color = c.ink))
            Spacer(Modifier.height(8.dp))
            val chats = Chats.all(ctx).take(12)
            if (chats.isEmpty()) BasicText("No chats yet.", style = LvType.small.copy(color = c.grey))
            chats.forEach { o ->
                val id = o.optString("id")
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        BasicText(
                            o.optString("title", "Chat"), style = LvType.label.copy(color = c.ink),
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        BasicText("${Chats.msgs(ctx, id).size} messages", style = LvType.small.copy(color = c.grey))
                    }
                    LvChip("Open", onClick = { history = false; open(id) })
                }
            }
            Spacer(Modifier.height(8.dp))
            LvPill("New chat", {
                history = false; chatId = Chats.create(ctx); msgs = emptyList(); text = ""
            }, modifier = Modifier.fillMaxWidth())
        }
    }
}
