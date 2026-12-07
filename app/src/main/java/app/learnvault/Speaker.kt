package app.learnvault

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** AI के जवाब को ज़ोर से पढ़ना (जवाब के नीचे के स्पीकर आइकन से). फ़ोन की अपनी आवाज़ चलती है; हिंदी लिखा हो तो हिंदी. */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun speak(ctx: Context, text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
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

    fun stop() { try { tts?.stop() } catch (x: Throwable) { } }
}
