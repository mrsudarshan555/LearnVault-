package com.learnvault.app

import android.content.Context
import android.media.*
import android.util.Base64
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Gemini Live WebSocket client. Protocol and field names are taken from your working Mayra code (GeminiLiveWebSocket.kt). */
class GeminiLive(private val key: String, private val model: String, private val voice: String, private val system: String, private val l: Listener) {
    interface Listener {
        fun state(s: String); fun audio(pcm: ByteArray); fun userText(t: String); fun aiText(t: String)
        fun interrupted(); fun turnDone(); fun error(m: String); fun tool(id: String, name: String, args: JSONObject)
    }
    companion object {
        const val URL = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        private val client = OkHttpClient.Builder().readTimeout(0, TimeUnit.MILLISECONDS).connectTimeout(8, TimeUnit.SECONDS).pingInterval(30, TimeUnit.SECONDS).build()
    }
    private var ws: WebSocket? = null
    @Volatile var ready = false

    fun connect() {
        l.state("CONNECTING…")
        ws = client.newWebSocket(Request.Builder().url("$URL?key=$key").build(), object : WebSocketListener() {
            override fun onOpen(w: WebSocket, r: Response) { l.state("CONFIGURING…"); w.send(setup().toString()) }
            override fun onMessage(w: WebSocket, text: String) = handle(text)
            override fun onMessage(w: WebSocket, bytes: okio.ByteString) = handle(bytes.utf8())
            override fun onClosing(w: WebSocket, code: Int, reason: String) { w.close(1000, null) }
            override fun onClosed(w: WebSocket, code: Int, reason: String) {
                ready = false; l.state("OFFLINE")
                if (code != 1000) l.error("Gemini closed the session ($code): $reason")
            }
            override fun onFailure(w: WebSocket, t: Throwable, r: Response?) {
                ready = false; val c = r?.code ?: 0
                l.error(if (c == 400 || c == 401 || c == 403) "Gemini rejected the key (HTTP $c). Check it in Settings." else "Connection problem: ${t.message}")
                l.state("OFFLINE")
            }
        })
    }

    private fun setup() = JSONObject().put("setup", JSONObject().apply {
        put("model", model)
        put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        put("generation_config", JSONObject().apply {
            put("response_modalities", JSONArray().put("AUDIO"))
            put("speech_config", JSONObject().put("voice_config", JSONObject().put("prebuilt_voice_config", JSONObject().put("voice_name", voice))))
            put("temperature", 0.6)
        })
        put("input_audio_transcription", JSONObject()); put("output_audio_transcription", JSONObject())   // so notes can be written from the talk
        put("tools", JSONArray().put(JSONObject().put("functionDeclarations", JSONArray().put(JSONObject().apply {
            put("name", "save_note")
            put("description", "Saves a short study note for the user when they ask to save, note down or remember something.")
            put("parameters", JSONObject().apply {
                put("type", "OBJECT")
                put("properties", JSONObject().apply {
                    put("title", JSONObject().put("type", "STRING").put("description", "Short title, 2-6 words"))
                    put("body", JSONObject().put("type", "STRING").put("description", "The note text, in the user's language"))
                })
                put("required", JSONArray().put("title").put("body"))
            })
        }))))
    })

    private fun handle(txt: String) {
        try {
            val j = JSONObject(txt)
            j.optJSONObject("error")?.let { l.error("Gemini error: " + it.optString("message")); return }
            if (j.has("setupComplete")) { ready = true; l.state("LIVE"); return }
            j.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { a ->
                for (i in 0 until a.length()) { val c = a.getJSONObject(i); l.tool(c.optString("id"), c.optString("name"), c.optJSONObject("args") ?: JSONObject()) }
                return
            }
            val sc = j.optJSONObject("serverContent") ?: return
            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotBlank() }?.let { l.userText(it) }
            val outT = sc.optJSONObject("outputTranscription")?.optString("text").orEmpty()
            if (outT.isNotEmpty()) l.aiText(outT)
            if (sc.optBoolean("interrupted")) l.interrupted()
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i); if (p.optBoolean("thought")) continue
                    p.optJSONObject("inlineData")?.optString("data")?.takeIf { it.length > 8 }?.let {
                        val b = Base64.decode(it, Base64.DEFAULT); l.audio(b.copyOf(b.size and 1.inv()))
                    }
                }
            }
            if (sc.optBoolean("turnComplete") || sc.optBoolean("generationComplete")) l.turnDone()
        } catch (e: Exception) { l.error("Bad message from Gemini") }
    }

    fun sendAudio(pcm16k: ByteArray) {
        if (!ready || pcm16k.isEmpty()) return
        ws?.send("{\"realtimeInput\":{\"audio\":{\"mimeType\":\"audio/pcm;rate=16000\",\"data\":\"" + Base64.encodeToString(pcm16k, Base64.NO_WRAP) + "\"}}}")
    }
    fun toolResponse(id: String, name: String, result: JSONObject) {
        ws?.send(JSONObject().put("tool_response", JSONObject().put("function_responses", JSONArray().put(JSONObject().put("id", id).put("name", name).put("response", result)))).toString())
    }
    fun close() { ready = false; try { ws?.close(1000, "bye") } catch (_: Exception) {}; ws = null }
}

/** One live voice session: mic (16 kHz) -> Gemini, Gemini audio (24 kHz) -> speaker.
 *  The speaker uses USAGE_VOICE_COMMUNICATION so LearnVault's own tracker never records the AI's voice. */
object Live : GeminiLive.Listener {
    val on = MutableStateFlow(false); val state = MutableStateFlow("OFFLINE"); val lines = MutableStateFlow<List<String>>(emptyList())
    private var g: GeminiLive? = null; private var rec: AudioRecord? = null; private var track: AudioTrack? = null
    private var scope: CoroutineScope? = null; private lateinit var app: Context
    private val out = Channel<ByteArray>(64); private var last = ""

    fun start(c: Context) {
        if (on.value) return
        app = c.applicationContext
        val key = Keys.gemini(app)
        if (key.isBlank()) { state.value = "Add your Gemini key in Settings > Test keys"; return }
        on.value = true; lines.value = emptyList(); last = ""
        val sc = CoroutineScope(SupervisorJob() + Dispatchers.IO); scope = sc
        sc.launch {
            val prompt = systemPrompt()
            g = GeminiLive(key, Keys.GEMINI_MODEL, "Aoede", prompt, this@Live).also { it.connect() }
            startPlayer(sc); startMic(sc)
        }
    }

    private suspend fun systemPrompt(): String {
        val db = Db.get(app); val since = Calendar0.todayStart()
        val clips = db.dao().since(since).filter { it.status == "DONE" }.joinToString("\n") { "- ${it.topic} (${it.tag}): ${it.summary.replace('\n', ' ')}" }
        return "You are LearnVault's voice study buddy. Speak the user's language (Hindi, English or Hinglish), short and warm, like a friend. " +
            "The user's learning goal: '${Prefs.goal(app).ifBlank { "general learning" }}'. Here is what they watched today:\n${clips.ifBlank { "(nothing summarised yet)" }}\n" +
            "Help them recall and revise it. If they ask you to save or note something, call save_note. Never invent facts that are not in the list."
    }

    private fun startMic(sc: CoroutineScope) = sc.launch {
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = try { AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400)) } catch (e: SecurityException) { error("Microphone permission missing"); return@launch }
        rec = r; r.startRecording(); val buf = ShortArray(1600)
        while (isActive) {
            val n = r.read(buf, 0, buf.size); if (n <= 0) continue
            val b = ByteArray(n * 2); for (i in 0 until n) { b[i * 2] = (buf[i].toInt() and 0xFF).toByte(); b[i * 2 + 1] = (buf[i].toInt() shr 8).toByte() }
            g?.sendAudio(b)
        }
    }

    private fun startPlayer(sc: CoroutineScope) {
        val min = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(min, 48000)).setTransferMode(AudioTrack.MODE_STREAM).build()
        track = t; t.play()
        sc.launch { for (b in out) t.write(b, 0, b.size) }
    }

    fun stop() {
        on.value = false; state.value = "OFFLINE"
        g?.close(); g = null
        try { rec?.stop() } catch (_: Exception) {}; rec?.release(); rec = null
        try { track?.stop() } catch (_: Exception) {}; track?.release(); track = null
        scope?.cancel(); scope = null
    }

    private fun add(who: String, t: String) {
        val cur = lines.value
        lines.value = if (last == who && cur.isNotEmpty()) cur.dropLast(1) + (cur.last() + t) else cur + "$who: ${t.trimStart()}"
        last = who
    }
    override fun state(s: String) { state.value = s }
    override fun audio(pcm: ByteArray) { out.trySend(pcm) }
    override fun userText(t: String) = add("You", t)
    override fun aiText(t: String) = add("AI", t)
    override fun interrupted() { while (out.tryReceive().isSuccess) {}; track?.let { it.pause(); it.flush(); it.play() } }
    override fun turnDone() { last = "" }
    override fun error(m: String) { state.value = m; if (m.contains("rejected") || m.contains("closed")) stop().also { state.value = m } }
    override fun tool(id: String, name: String, args: JSONObject) {
        scope?.launch {
            if (name == "save_note") {
                Db.get(app).notes().insert(Note(title = args.optString("title", "Voice note").ifBlank { "Voice note" }, body = args.optString("body")))
                g?.toolResponse(id, name, JSONObject().put("saved", true))
            } else g?.toolResponse(id, name, JSONObject().put("error", "unknown tool"))
        }
    }
}

object Calendar0 { fun todayStart() = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis }
