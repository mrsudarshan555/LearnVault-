package app.learnvault

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import android.util.Base64
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * One live voice conversation with Gemini (BidiGenerateContent over WebSocket).
 * Same protocol as the MAYRA assistant: mic = 16 kHz PCM up, voice = 24 kHz PCM down, tools = function calls.
 * Everything the page needs (text lines, tool calls, state) comes back through [Events].
 */
class LiveSession(
    private val ctx: Context,
    private val key: String,
    private val prompt: String,
    private val voice: String,
    private val tools: JSONArray,
    private val ev: Events,
    /** v4.142: add Google Search to the setup (Settings > Voice > Web search in Live, default off). Dropped automatically if the connect does not work with it. */
    withSearch: Boolean = false
) {
    interface Events {
        fun onState(state: String, detail: String)       // connecting | live | off | error
        fun onUser(text: String)
        fun onModel(text: String)
        fun onTurnEnd()
        fun onTool(id: String, name: String, args: JSONObject)
        fun onLevel(level: Float, speaking: Boolean)
    }

    companion object {
        private const val WS = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        /**
         * Google shut down gemini-3.1-flash-live-preview on 17 Nov 2026. A shut-down model does not answer with an error,
         * it just stays silent, so the app sat on "Connecting" forever. gemini-3.8-live is the replacement.
         */
        val MODELS = listOf("models/gemini-3.8-live")
        /** v4.158: the longest the model's first speech is held back while we wait for its drawing tool call. */
        private const val HOLD_MS = 3500L
        private const val RENEW_MS = 9 * 60 * 1000L
        /**
         * If Google has not said "setupComplete" by then, that try is treated as failed instead of waiting forever.
         * Phase 2: was 7 s x 3 tries (over 20 s in the worst case). The first try now waits about 3.5 s; later tries
         * (slow network) wait 5 s. Worst case is about 14 s, and the layout that worked last time is tried first.
         */
        private const val FIRST_WAIT_MS = 9000L   // v4.123: 3.5 s cut off slow but healthy handshakes (3.8-live needs 4-7 s on mobile data), so every try failed
        private const val RETRY_WAIT_MS = 7000L
        private const val PREF_LAYOUT = "live_layout"
        private const val PREF_TIMES = "live_ms"
        private val http = OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .connectTimeout(8, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .build()

        /**
         * Phase 2: opens DNS + TLS to the server before the person taps Talk, so the real connection starts warm.
         * Safe to call any time; failures are ignored. Uses the same client, so the DNS answer and TLS session are reused.
         */
        fun warm(key: String) {
            try {
                val viaProxy = key.startsWith(Store.PROXY_TAG)
                val base = if (viaProxy) Store.PROXY else "https://generativelanguage.googleapis.com/"
                val req = Request.Builder().url(base).head().build()
                http.newCall(req).enqueue(object : Callback {
                    override fun onFailure(call: Call, e: IOException) { }
                    override fun onResponse(call: Call, response: Response) { try { response.close() } catch (e: Exception) { } }
                })
            } catch (e: Exception) { }
        }

        /** The last 10 connect times in ms (newest last), for the Developer page. */
        fun lastTimes(ctx: Context): String =
            ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE).getString(PREF_TIMES, "") ?: ""
    }

    @Volatile var muted = false
    @Volatile private var ws: WebSocket? = null
    @Volatile private var ready = false
    private val stopped = AtomicBoolean(false)
    private var modelIx = 0
    private var attempts = 0
    private var silentTries = 0
    @Volatile private var searchOn = withSearch    // false after a try that failed with the search tool attached: the next try goes without it
    @Volatile private var searchSent = false       // the setup message of the current try carried googleSearch
    private val sp = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)
    private var usedLayout = 0
    private var tStart = 0L

    // what was said, so a renewed connection can carry on the same conversation
    private val lines = ArrayList<String>()
    private val userBuf = StringBuilder()
    private val modelBuf = StringBuilder()

    // audio
    private var rec: AudioRecord? = null
    private var recThread: Thread? = null
    private var track: AudioTrack? = null
    private var playThread: Thread? = null
    private val queue = LinkedBlockingQueue<ByteArray>()
    @Volatile private var speaking = false
    @Volatile private var written = 0L
    @Volatile private var lastLevelAt = 0L
    private val running = AtomicBoolean(false)
    private val worker = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()

    fun start() {
        stopped.set(false)
        tStart = System.currentTimeMillis()
        open()
    }

    fun isLive(): Boolean = ready && !stopped.get()

    // ---------- connection ----------

    private fun open() {
        ready = false
        ev.onState("connecting", "server")   // the page shows "Connecting to the server…"
        val viaProxy = key.startsWith(Store.PROXY_TAG)
        val url = if (viaProxy) Store.PROXY.replaceFirst("https://", "wss://") + "/live" else "$WS?key=$key"
        // the install id travels in a header, not in the address, so it does not show up in server logs
        val rb = Request.Builder().url(url)
        if (viaProxy) rb.header("authorization", "Bearer " + Ai.SESSION_OF())
        val req = rb.build()
        ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (webSocket !== ws) return
                ev.onState("connecting", "setup")   // the page shows "Setting up…"
                webSocket.send(setupJson())
            }
            override fun onMessage(webSocket: WebSocket, text: String) {
                if (webSocket !== ws) return
                handle(text)
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                if (webSocket !== ws) return
                handle(bytes.utf8())
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (webSocket !== ws) return
                closed(code, reason)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (webSocket !== ws) return
                if (response?.code == 401) Ai.onSignInNeeded()
                failed(t, response?.code ?: 0)
            }
        })
        // watchdog: connected but Google never answered the setup message
        val me = ws
        worker.schedule(Runnable {
            if (stopped.get() || ready || ws !== me) return@Runnable
            silentTries++
            if (searchSent) searchOn = false   // v4.142: the setup with googleSearch got no answer, so the next try goes without it
            if (silentTries >= 3) {
                ws = null   // the cancelled socket's callbacks are then ignored, so they cannot hide the message below
                try { me?.cancel() } catch (e: Exception) { }
                fatal("Voice could not connect (the server did not answer). Tap to retry. If it keeps happening, open Admin > Assistant: it shows the Live voice check.")
            } else {
                try { me?.cancel() } catch (e: Exception) { }   // lands in onFailure, which retries once more
            }
        }, if (silentTries == 0) FIRST_WAIT_MS else RETRY_WAIT_MS, TimeUnit.MILLISECONDS)
    }

    private fun setupJson(): String {
        val recap = lines.takeLast(14).joinToString("\n")
        val sys = if (recap.isBlank()) prompt
        else prompt + "\n\nThe connection was just renewed. This is what was said so far, carry on naturally without greeting again:\n" + recap
        // Google stays silent (no error, no close) when it does not like the setup. So each silent try uses a different layout:
        //   0 = the API reference layout (everything under generationConfig, camelCase)
        //   1 = the flat layout from the gemini-3.8-live guide (responseModalities straight under setup)
        //   2 = the smallest possible setup (no transcription, no tools): proves the connection itself works
        // Phase 2: start with the layout that worked last time (it was always layout 0 before), then try the others.
        // layout 2 has no tools (no drawing, no alarms): it is only a connection test, so never start from it
        val layout = (sp.getInt(PREF_LAYOUT, 0).let { if (it == 2) 0 else it } + silentTries) % 3
        usedLayout = layout
        val modal = JSONArray().put("AUDIO")
        val setup = JSONObject()
            .put("model", MODELS[modelIx])
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
        when (layout) {
            0 -> {
                val speech = JSONObject().put(
                    "voiceConfig",
                    JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))
                )
                setup.put("generationConfig", JSONObject().put("responseModalities", modal).put("speechConfig", speech))
                setup.put("inputAudioTranscription", JSONObject())
                setup.put("outputAudioTranscription", JSONObject())
            }
            1 -> {
                setup.put("responseModalities", modal)
                setup.put("inputAudioTranscription", JSONObject())
                setup.put("outputAudioTranscription", JSONObject())
            }
            else -> setup.put("generationConfig", JSONObject().put("responseModalities", modal))
        }
        searchSent = false
        if (layout < 2 && (tools.length() > 0 || searchOn)) {
            val arr = JSONArray()
            if (tools.length() > 0) arr.put(JSONObject().put("functionDeclarations", tools))
            if (searchOn && silentTries == 0) { arr.put(JSONObject().put("googleSearch", JSONObject())); searchSent = true }
            if (arr.length() > 0) setup.put("tools", arr)
        }
        return JSONObject().put("setup", setup).toString()
    }

    private fun closed(code: Int, reason: String) {
        val wasReady = ready
        ready = false
        if (stopped.get()) { ev.onState("off", ""); return }
        val r = reason.lowercase()
        if (r.contains("api key") || r.contains("api_key")) {
            fatal("Talk could not start. Try again in a moment.")
            return
        }
        // v4.142: Google refused the setup that carried googleSearch (1007 / 1008): try again without it instead of giving up
        if (!wasReady && searchSent && searchOn) { searchOn = false; retry(300); return }
        if (code == 1008 && (r.contains("not found") || r.contains("not supported") || r.contains("bidigenerate"))) {
            if (modelIx + 1 < MODELS.size) { modelIx++; retry(300); return }
            fatal("Talk is not available for this key yet: $reason")
            return
        }
        if (code == 1008 || code == 1007) { fatal("Talk was refused: $reason"); return }
        retry(700)
    }

    private fun failed(t: Throwable, code: Int) {
        val wasReady = ready
        ready = false
        if (stopped.get()) { ev.onState("off", ""); return }
        if (!wasReady && searchSent && searchOn && code == 0) searchOn = false   // v4.142: dropped before setupComplete with the search tool attached
        if (code == 401) { fatal("You are signed out. Open Settings > Account and sign in again."); return }
        if (code == 400 || code == 403) { fatal("Talk could not start. Try again in a moment."); return }
        if (code == 429) { fatal("Gemini is busy (free limit). Try again in a minute."); return }
        retry(900)
    }

    private fun retry(delayMs: Long) {
        if (stopped.get()) return
        attempts++
        if (attempts > 5) { fatal("Connection lost. Tap Talk to try again, or type in Chat."); return }
        ev.onState("connecting", "")
        worker.schedule(Runnable { if (!stopped.get()) open() }, delayMs, TimeUnit.MILLISECONDS)
    }

    private fun fatal(msg: String) {
        stopped.set(true)
        stopAudio()
        ev.onState("error", msg)
    }

    // ---------- incoming ----------

    private fun handle(text: String) {
        try {
            val j = JSONObject(text)
            if (j.has("error")) {
                val e = j.optJSONObject("error")
                val msg = e?.optString("message") ?: j.optString("error")
                val code = e?.optInt("code", 0) ?: 0
                if (code == 400 || code == 403 || msg.contains("API key", true)) fatal("Talk could not start. Try again in a moment.")
                else if (code == 429 || msg.contains("quota", true)) fatal("Gemini is busy (free limit). Try again in a minute.")
                else ev.onState("error", msg)
                return
            }
            if (j.has("setupComplete")) {
                if (!ready) {
                    ready = true
                    attempts = 0
                    silentTries = 0
                    val ms = System.currentTimeMillis() - tStart
                    try {
                        val old = (sp.getString(PREF_TIMES, "") ?: "").split(",").filter { it.isNotBlank() }
                        sp.edit().putInt(PREF_LAYOUT, if (usedLayout == 2) 0 else usedLayout)
                            .putString(PREF_TIMES, (old + ms.toString()).takeLast(10).joinToString(","))
                            .apply()
                    } catch (e: Exception) { }
                    ev.onState("live", ms.toString())   // detail = how many ms the connect took
                    startAudio()
                    worker.schedule(Runnable { renew() }, RENEW_MS, TimeUnit.MILLISECONDS)
                }
                return
            }
            val tc = j.optJSONObject("toolCall")
            if (tc != null) {
                releaseHold()
                val calls = tc.optJSONArray("functionCalls")
                if (calls != null) {
                    for (i in 0 until calls.length()) {
                        val c = calls.getJSONObject(i)
                        val name = c.optString("name")
                        if (name.isNotEmpty()) ev.onTool(c.optString("id"), name, c.optJSONObject("args") ?: JSONObject())
                    }
                }
                return
            }
            val sc = j.optJSONObject("serverContent") ?: return
            sc.optJSONObject("inputTranscription")?.optString("text")?.let {
                if (it.isNotBlank()) {
                    if (modelBuf.isNotEmpty()) endTurn(false)
                    userBuf.append(it)
                    ev.onUser(it)
                }
            }
            sc.optJSONObject("outputTranscription")?.optString("text")?.let {
                if (it.isNotEmpty()) { modelBuf.append(it); ev.onModel(it) }
            }
            if (sc.optBoolean("interrupted", false)) flushAudio()
            val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val p = parts.getJSONObject(i)
                    val data = p.optJSONObject("inlineData")?.optString("data") ?: ""
                    if (data.length > 8 && System.currentTimeMillis() >= modelMuteUntil && !holding()) {
                        val pcm = Base64.decode(data, Base64.DEFAULT)
                        val n = pcm.size and 1.inv()
                        if (n >= 16) queue.offer(if (n == pcm.size) pcm else pcm.copyOf(n))
                    }
                }
            }
            if (sc.optBoolean("turnComplete", false) || sc.optBoolean("generationComplete", false)) endTurn(true)
        } catch (e: Exception) {
            // one bad message must never stop the conversation
        }
    }

    private fun endTurn(tellPage: Boolean) {
        releaseHold()
        if (userBuf.isNotBlank()) lines.add("Learner: " + userBuf.toString().trim())
        if (modelBuf.isNotBlank()) lines.add("You: " + modelBuf.toString().trim())
        userBuf.setLength(0)
        modelBuf.setLength(0)
        while (lines.size > 40) lines.removeAt(0)
        if (tellPage) ev.onTurnEnd()
    }

    /** Google ends one connection after a while: reconnect quietly and carry on. */
    private fun renew() {
        if (stopped.get() || !ready) return
        stopAudio()
        try { ws?.close(1000, "renew") } catch (e: Exception) { }
        ready = false
        tStart = System.currentTimeMillis()
        open()
    }

    // ---------- outgoing ----------

    fun sendText(text: String) {
        val w = ws
        if (!ready || w == null || text.isBlank()) return
        val msg = JSONObject().put("realtimeInput", JSONObject().put("text", text))
        w.send(msg.toString())
    }

    /** One photo / screenshot / page. Gemini sees it and the learner can talk about it. */
    fun sendImage(jpeg: ByteArray) {
        val w = ws
        if (!ready || w == null || jpeg.isEmpty()) return
        val b64 = Base64.encodeToString(jpeg, Base64.NO_WRAP)
        w.send("{\"realtimeInput\":{\"video\":{\"mimeType\":\"image/jpeg\",\"data\":\"$b64\"}}}")
    }

    fun sendToolResult(id: String, name: String, result: JSONObject) {
        val w = ws ?: return
        val msg = JSONObject().put(
            "toolResponse", JSONObject().put(
                "functionResponses", JSONArray().put(
                    JSONObject().put("id", id).put("name", name).put("response", result)
                )
            )
        )
        w.send(msg.toString())
    }

    private fun sendAudio(pcm: ByteArray, n: Int) {
        val w = ws ?: return
        val b64 = Base64.encodeToString(pcm, 0, n, Base64.NO_WRAP)
        w.send("{\"realtimeInput\":{\"audio\":{\"mimeType\":\"audio/pcm;rate=16000\",\"data\":\"$b64\"}}}")
    }

    // ---------- audio ----------

    private fun headsetOn(): Boolean {
        return try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
        } catch (e: Exception) { false }
    }

    private fun rms(b: ByteArray, n: Int): Float {
        var sum = 0.0
        var c = 0
        var i = 0
        while (i + 1 < n) {
            val s = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xFF)).toShort().toInt()
            sum += s.toDouble() * s.toDouble()
            c++
            i += 2
        }
        if (c == 0) return 0f
        return Math.min(1.0, Math.sqrt(sum / c) / 6000.0).toFloat()
    }

    private fun level(v: Float, sp: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastLevelAt < 90) return
        lastLevelAt = now
        ev.onLevel(v, sp)
        try { if (speaking) ScreenExplain.voiceTick((track?.playbackHeadPosition ?: 0).toLong() / 24000.0, true) } catch (_: Throwable) { }
    }

    @SuppressLint("MissingPermission")
    private fun startAudio() {
        if (running.getAndSet(true)) return
        // speaker
        try {
            val minOut = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                .setBufferSizeInBytes(Math.max(minOut * 4, 96000))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            track = t
            t.play()
        } catch (e: Exception) {
            fatal("Could not start the speaker.")
            return
        }
        written = 0
        playThread = Thread {
            try { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (e: Exception) { }
            var idleSince = 0L
            while (running.get()) {
                try {
                    val c = queue.poll(40, TimeUnit.MILLISECONDS)
                    val t = track ?: break
                    if (c != null) {
                        speaking = true
                        idleSince = 0
                        level(rms(c, c.size), true)
                        t.write(c, 0, c.size)
                        written += (c.size / 2).toLong()
                    } else if (speaking) {
                        val played = t.playbackHeadPosition.toLong()
                        if (played >= written - 200) {
                            if (idleSince == 0L) idleSince = System.currentTimeMillis()
                            if (System.currentTimeMillis() - idleSince > 250) { speaking = false; level(0f, false) }
                        }
                    }
                } catch (e: InterruptedException) { break } catch (e: Exception) { }
            }
        }.also { it.start() }

        // microphone
        try {
            val minIn = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val r = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(minIn * 4, 32000))
            if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); fatal("Could not open the microphone."); return }
            val sid = r.audioSessionId
            try { if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(sid)?.enabled = true } catch (e: Exception) { }
            try { if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(sid)?.enabled = true } catch (e: Exception) { }
            try { if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(sid)?.enabled = true } catch (e: Exception) { }
            r.startRecording()
            rec = r
            val duplex = headsetOn()
            recThread = Thread {
                try { Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO) } catch (e: Exception) { }
                val buf = ByteArray(1280)   // 40 ms
                while (running.get()) {
                    val n = try { r.read(buf, 0, buf.size) } catch (e: Exception) { -1 }
                    if (n <= 0) { try { Thread.sleep(20) } catch (e: Exception) { }; continue }
                    if (muted) continue
                    // on the phone speaker the mic would hear Gemini's own voice, so listen only while it is quiet
                    if (speaking && !duplex) continue
                    level(rms(buf, n), false)
                    sendAudio(buf, n)
                }
            }.also { it.start() }
        } catch (e: Exception) {
            fatal("Could not open the microphone.")
        }
    }

    /** Stop the voice that is playing right now (learner taps the orb or starts talking). */
    fun interruptSpeech() = flushAudio()

    // v4.158: "act first, talk after". For a show/explain request the model tends to chatter before it calls the drawing tool.
    // While armed, the model's FIRST speech is not played (up to HOLD_MS) so the drawing starts without the chatter; the moment its
    // tool call arrives the hold is released and it speaks the narrate lines normally. Nothing is held for longer than HOLD_MS.
    @Volatile private var holdArmed = false
    @Volatile private var holdStart = 0L
    fun holdSpeechUntilTool() { holdArmed = true; holdStart = 0L }

    // v4.159: the APP speaks its own scene (SceneDirector). While it does, the voice model's audio is muted so the two voices never mix.
    @Volatile private var modelMuteUntil = 0L
    fun muteModelFor(ms: Long) { modelMuteUntil = maxOf(modelMuteUntil, System.currentTimeMillis() + ms) }
    fun clearMute() { modelMuteUntil = 0L }
    /** 24 kHz, 16-bit, mono sound made by the app (Ai.tts), played through the same speaker as the voice model. */
    fun playPcm(pcm: ByteArray) {
        val n = pcm.size and 1.inv()
        if (n >= 16) queue.offer(if (n == pcm.size) pcm else pcm.copyOf(n))
    }
    private fun releaseHold() { holdArmed = false; holdStart = 0L }
    private fun holding(): Boolean {
        if (!holdArmed) return false
        val now = System.currentTimeMillis()
        if (holdStart == 0L) holdStart = now
        if (now - holdStart > HOLD_MS) { releaseHold(); return false }
        return true
    }

    private fun flushAudio() {
        queue.clear()
        try {
            track?.let { it.pause(); it.flush(); it.play() }
        } catch (e: Exception) { }
        written = 0
        speaking = false
    }

    private fun stopAudio() {
        running.set(false)
        try { recThread?.join(200) } catch (e: Exception) { }
        try { rec?.stop() } catch (e: Exception) { }
        try { rec?.release() } catch (e: Exception) { }
        rec = null
        try { playThread?.interrupt() } catch (e: Exception) { }
        try { track?.stop() } catch (e: Exception) { }
        try { track?.release() } catch (e: Exception) { }
        track = null
        queue.clear()
        speaking = false
    }

    fun stop() {
        if (stopped.getAndSet(true)) return
        ready = false
        stopAudio()
        try { ws?.close(1000, "bye") } catch (e: Exception) { }
        ws = null
        try { worker.shutdownNow() } catch (e: Exception) { }
        ev.onState("off", "")
    }
}
