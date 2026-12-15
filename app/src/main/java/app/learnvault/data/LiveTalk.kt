package app.learnvault.data

import android.content.Context
import app.learnvault.Ai
import app.learnvault.Connectors
import app.learnvault.LiveSession
import app.learnvault.P8Tools
import app.learnvault.Store
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/**
 * Live voice talk inside the native app (the old page's "Ask Saathi" button). It wraps the existing LiveSession (Gemini Live over a
 * WebSocket, microphone, speaker) and turns its events into StateFlows for the chat page.
 *  state: off | connecting | live | error     lines: the spoken transcript so far ("u" = you, "m" = Saathi)
 * The words are saved into the chat by the page when the talk ends.
 */
object LiveTalk {
    val state = MutableStateFlow("off")
    val detail = MutableStateFlow("")
    val level = MutableStateFlow(0f)
    val speaking = MutableStateFlow(false)
    val lines = MutableStateFlow<List<Pair<String, String>>>(emptyList())
    val muted = MutableStateFlow(false)
    /** The live camera / screen share are on (the Ask sheet shows a small preview or chip with Stop). */
    val cam = MutableStateFlow(false)
    val screen = MutableStateFlow(false)

    private var session: LiveSession? = null
    private var appCtx: Context? = null
    private var turnOpenU = false
    private var turnOpenM = false
    private val io = java.util.concurrent.Executors.newCachedThreadPool()

    private fun addPiece(role: String, text: String, open: Boolean): Boolean {
        val cur = lines.value
        if (open && cur.isNotEmpty() && cur.last().first == role) {
            lines.value = cur.dropLast(1) + (role to (cur.last().second + text))
        } else {
            lines.value = cur + (role to text)
        }
        return true
    }

    private val events = object : LiveSession.Events {
        override fun onState(state: String, detail: String) {
            LiveTalk.state.value = if (state == "off") "off" else state
            LiveTalk.detail.value = detail
            if (state == "off" || state == "error") { level.value = 0f; speaking.value = false }
        }
        override fun onUser(text: String) { turnOpenU = addPiece("u", text, turnOpenU); turnOpenM = false }
        override fun onModel(text: String) { turnOpenM = addPiece("m", text, turnOpenM); turnOpenU = false }
        override fun onTurnEnd() { turnOpenU = false; turnOpenM = false }
        override fun onTool(id: String, name: String, args: JSONObject) {
            val c = appCtx ?: return
            val key = Store(c).key
            io.execute {
                val r: JSONObject = try {
                    when {
                        Connectors.handles(name) -> Connectors.run(c, name, args)
                        P8Tools.handles(name) -> P8Tools.run(c, key, name, args)
                        else -> JSONObject().put("error", "This tool is not available in the app yet")
                    }
                } catch (e: Throwable) { JSONObject().put("error", "The tool failed") }
                try { session?.sendToolResult(id, name, r) } catch (_: Exception) { }
            }
        }
        override fun onLevel(level: Float, speaking: Boolean) { LiveTalk.level.value = level; LiveTalk.speaking.value = speaking }
    }

    /** Returns "ok", "nokey". The caller has already checked the microphone permission. */
    fun start(ctx: Context): String {
        val app = ctx.applicationContext
        val st = Store(app)
        if (st.key.isBlank()) return "nokey"
        stop()
        appCtx = app
        lines.value = emptyList(); turnOpenU = false; turnOpenM = false; muted.value = false
        state.value = "connecting"; detail.value = ""
        val prompt = Ai.livePrompt(st.goal, "", "", st.lang, Ai.MEM)
        val s = LiveSession(app, st.key, prompt, st.voice, Connectors.tools(app), events, st.liveSearch)
        session = s
        s.start()
        return "ok"
    }

    fun setMuted(m: Boolean) { muted.value = m; session?.muted = m }

    fun interrupt() { session?.interruptSpeech() }

    /** One small JPEG of the camera or the screen (about one a second). Same format as the old page's Android.liveImage. */
    fun sendImage(jpeg: ByteArray) { try { session?.sendImage(jpeg) } catch (_: Exception) { } }

    fun sendText(t: String) { try { session?.sendText(t) } catch (_: Exception) { } }

    fun stop() {
        val s = session
        session = null
        try { s?.stop() } catch (_: Exception) { }
        cam.value = false
        if (screen.value) { try { appCtx?.let { app.learnvault.LiveShareService.stop(it) } } catch (_: Throwable) { } }
        state.value = "off"; level.value = 0f; speaking.value = false
    }
}
