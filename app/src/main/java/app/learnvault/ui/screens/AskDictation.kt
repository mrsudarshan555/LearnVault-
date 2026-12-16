package app.learnvault.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Voice typing for the Ask box (the HTML "micdict" button): the words you say are typed into the box. It is NOT the live call.
 * [bars] / [tick] feed the waveform of the recording bar (cancel, waveform, stop, send).
 */
class AskDictation(
    private val ctx: Context,
    private val lang: () -> String,
    private val onResult: (text: String, send: Boolean) -> Unit,
    private val onEnd: (why: String) -> Unit
) {
    val bars = FloatArray(34)
    var tick by mutableStateOf(0)
    private var rec: SpeechRecognizer? = null
    private var partial = ""
    private var sendAfter = false
    private var done = true
    private var lastLevel = 0L
    private val main = Handler(Looper.getMainLooper())

    private fun tagOf(l: String): String? {
        val s = l.lowercase()
        return when {
            s.contains("hindi") || s == "hi" -> "hi-IN"
            s.contains("english") || s == "en" -> "en-IN"
            else -> null
        }
    }

    fun start() {
        killRec(); main.removeCallbacksAndMessages(null)
        partial = ""; sendAfter = false; done = false; bars.fill(0f); tick += 1
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) { done = true; onEnd("na"); return }
        try {
            val r = if (
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx)
            ) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
            } else SpeechRecognizer.createSpeechRecognizer(ctx)
            rec = r
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: android.os.Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {
                    val n = SystemClock.uptimeMillis()
                    if (n - lastLevel < 70) return
                    lastLevel = n
                    System.arraycopy(bars, 1, bars, 0, bars.size - 1)
                    bars[bars.size - 1] = ((v + 2f) / 12f).coerceIn(0f, 1f)
                    tick += 1
                }
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(e: Int) {
                    if ((e == SpeechRecognizer.ERROR_NO_MATCH || e == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) && partial.isBlank()) finish("none")
                    else if (partial.isNotBlank()) deliver(partial)
                    else finish(if (e == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) "perm" else "err")
                }
                override fun onResults(b: android.os.Bundle?) {
                    val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    deliver(t.ifBlank { partial })
                }
                override fun onPartialResults(b: android.os.Bundle?) {
                    val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (t.isNotBlank()) partial = t
                }
                override fun onEvent(t: Int, b: android.os.Bundle?) {}
            })
            val it = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            tagOf(lang())?.let { tag -> it.putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag) }
            r.startListening(it)
        } catch (e: Exception) { finish("na") }
    }

    /** Stop listening and type what was heard (and send it when [send]). */
    fun stop(send: Boolean) {
        if (done) return
        sendAfter = send
        try { rec?.stopListening() } catch (_: Exception) { }
        main.postDelayed({ if (!done) deliver(partial) }, 2500)
    }

    /** Throw the recording away. */
    fun cancel() { done = true; main.removeCallbacksAndMessages(null); killRec() }

    fun destroy() { cancel() }

    private fun deliver(text: String) {
        if (done) return
        done = true; main.removeCallbacksAndMessages(null); killRec()
        if (text.isBlank()) onEnd("none") else onResult(text.trim(), sendAfter)
    }

    private fun finish(why: String) {
        if (done) return
        done = true; main.removeCallbacksAndMessages(null); killRec()
        onEnd(why)
    }

    private fun killRec() { try { rec?.destroy() } catch (_: Exception) { }; rec = null }
}
