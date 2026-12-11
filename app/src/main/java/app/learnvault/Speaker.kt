package app.learnvault

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.speech.tts.TextToSpeech
import java.util.Locale

/** AI के जवाब को ज़ोर से पढ़ना (स्पीकर आइकन से). v4.109: पहले Gemini की चुनी हुई आवाज़ (Settings > Saathi voice); चाबी न हो या नेट न हो तो ही फ़ोन की अपनी आवाज़. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    @Volatile private var gen = 0
    @Volatile var onEnd: (() -> Unit)? = null
    @Volatile var onStart: (() -> Unit)? = null   // the first sound is about to play: the screen changes the button from "loading" to "playing"
    @Volatile var onFail: ((String) -> Unit)? = null
    @Volatile private var track: AudioTrack? = null

    fun speak(ctx: Context, text: String) {
        val t = text.replace(Regex("[*_#`>]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.isEmpty()) return
        val app = ctx.applicationContext
        val key = try { Store(app).key } catch (e: Throwable) { "" }
        if (key.isBlank()) { try { onFail?.invoke("key") } catch (x: Throwable) { }; return }
        val voice = try { Store(app).voice } catch (e: Throwable) { "Aoede" }
        val my = ++gen
        stopTrack()
        Thread {
            try {
                // the first piece is short so the voice starts quickly; later pieces are made while the earlier one plays
                val parts = ArrayList<String>()
                var i = 0
                while (i < t.length) {
                    val limit = if (i == 0) 120 else if (i < 400) 380 else 700
                    var end = minOf(t.length, i + limit)
                    if (end < t.length) { val c = t.lastIndexOfAny(charArrayOf('.', '?', '!', '।', ','), end); if (c > i + 40) end = c + 1 }
                    parts.add(t.substring(i, end).trim()); i = end
                }
                fun make(p: String): ByteArray? {
                    var r = Ai.tts(key, voice, p)
                    if ((r == null || r.size < 2000) && my == gen && Ai.ttsError != "key" && Ai.ttsError != "rate") r = Ai.tts(key, voice, p)   // one more try
                    return r
                }
                var next: java.util.concurrent.Future<ByteArray?>? = null
                val ex = java.util.concurrent.Executors.newSingleThreadExecutor()
                try {
                    var played = false
                    next = ex.submit(java.util.concurrent.Callable<ByteArray?> { make(parts[0]) })
                    for (idx in parts.indices) {
                        if (my != gen) return@Thread
                        val pcm = next!!.get()
                        if (my != gen) return@Thread
                        if (pcm == null || pcm.size < 2000) {
                            // the phone's own voice is never used: tell the screen why the Gemini voice did not speak
                            if (my == gen) { try { onFail?.invoke(Ai.ttsError) } catch (x: Throwable) { } }
                            return@Thread
                        }
                        if (!played) { played = true; try { onStart?.invoke() } catch (x: Throwable) { } }
                        if (idx + 1 < parts.size) { val nx = parts[idx + 1]; next = ex.submit(java.util.concurrent.Callable<ByteArray?> { make(nx) }) }
                        play(pcm, my)
                    }
                } finally { ex.shutdownNow() }
                if (my == gen) try { onEnd?.invoke() } catch (x: Throwable) { }
            } catch (e: Throwable) { if (my == gen) { try { onFail?.invoke("error") } catch (x: Throwable) { } } }
        }.start()
    }

    private fun play(pcm: ByteArray, my: Int) {
        val min = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val tr = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(min, 8192)).setTransferMode(AudioTrack.MODE_STREAM).build()
        track = tr
        try {
            tr.play()
            var o = 0
            while (o < pcm.size && my == gen) { val n = tr.write(pcm, o, minOf(4096, pcm.size - o)); if (n <= 0) break; o += n }
            if (my == gen) Thread.sleep(250)
        } finally { try { tr.stop() } catch (x: Throwable) { }; try { tr.release() } catch (x: Throwable) { }; if (track === tr) track = null }
    }

    private fun stopTrack() { try { track?.pause(); track?.flush() } catch (x: Throwable) { } }

    private fun phone(ctx: Context, t: String) {
        val app = ctx.applicationContext
        if (tts == null) {
            pending = t
            tts = TextToSpeech(app) { st ->
                ready = st == TextToSpeech.SUCCESS
                val p = pending; pending = null
                if (ready && p != null) say(p)
            }
        } else if (ready) say(t)
    }

    private fun say(t: String) {
        val e = tts ?: return
        try {
            val hindi = t.any { it in 'ऀ'..'ॿ' }
            e.language = if (hindi) Locale("hi", "IN") else Locale.getDefault()
            e.stop()
            var i = 0
            var first = true
            val max = (TextToSpeech.getMaxSpeechInputLength() - 100).coerceAtLeast(500)
            while (i < t.length) {
                val end = minOf(t.length, i + max)
                e.speak(t.substring(i, end), if (first) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "lv$i")
                first = false
                i = end
            }
        } catch (x: Throwable) { }
    }

    fun stop() { gen++; stopTrack(); try { tts?.stop() } catch (x: Throwable) { } }
}
