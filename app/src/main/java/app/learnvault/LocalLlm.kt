package app.learnvault

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Note writing on the phone itself (no server). Uses Google's MediaPipe LLM Inference with a small Qwen model.
 * The model is a big one-time download (about 1.6 GB), kept in the app's private folder. Only phones with enough memory are offered it.
 * IMPORTANT: check MODEL_URL still works before releasing (open it in a browser; it must start a download).
 */
object LocalLlm {
    const val MODEL_URL = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv1280.task"
    private const val MIN_BYTES = 800L * 1024 * 1024
    private const val MAX_BYTES = 2_500_000_000L         // a broken server must not fill the phone
    private const val MAX_INPUT_CHARS = 1800            // the model's window is small: a long transcript is cut

    @Volatile var progress = -1          // -1 = not downloading, 0..100 while downloading
    @Volatile var error = ""
    @Volatile private var running = false
    private var engine: Any? = null

    fun file(ctx: Context) = File(File(ctx.filesDir, "models").apply { mkdirs() }, "local-llm.task")
    private fun part(ctx: Context) = File(file(ctx).path + ".part")

    /** Real SHA-256 (hex) of the model file. Empty = not checked yet: fill it in, then a changed or broken file is refused. */
    const val MODEL_SHA256 = ""

    private fun sha256(f: File): String {
        val d = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val b = ByteArray(64 * 1024); while (true) { val n = i.read(b); if (n < 0) break; d.update(b, 0, n) } }
        return d.digest().joinToString("") { String.format(java.util.Locale.US, "%02x", it) }
    }

    /** Moves the finished part into place, after the checksum when one is set. */
    private fun install(ctx: Context, p: File) {
        if (MODEL_SHA256.isNotEmpty() && !sha256(p).equals(MODEL_SHA256, ignoreCase = true)) { p.delete(); error = "the model file did not match, download it again"; return }
        file(ctx).delete()
        if (p.renameTo(file(ctx))) progress = 100 else error = "could not save the model"
    }

    fun ramGb(ctx: Context): Double = try {
        val mi = ActivityManager.MemoryInfo()
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(mi)
        mi.totalMem / 1073741824.0
    } catch (e: Throwable) { 0.0 }

    fun supported(ctx: Context): Boolean = ramGb(ctx) >= 5.5 && Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
    fun ready(ctx: Context): Boolean = file(ctx).let { it.exists() && it.length() >= MIN_BYTES }

    fun info(ctx: Context): JSONObject = JSONObject()
        .put("supported", supported(ctx)).put("ram", Math.round(ramGb(ctx) * 10) / 10.0)
        .put("ready", ready(ctx)).put("progress", progress).put("error", error)

    /** Starts (or resumes) the download in the background. */
    fun download(ctx: Context) {
        if (running || ready(ctx)) return
        running = true; error = ""; progress = 0
        Thread {
            try {
                val p = part(ctx)
                var have = if (p.exists()) p.length() else 0L
                if (have > MAX_BYTES) { p.delete(); have = 0L }
                val c = URL(MODEL_URL).openConnection() as HttpURLConnection
                c.connectTimeout = 20000; c.readTimeout = 30000
                if (have > 0) c.setRequestProperty("Range", "bytes=$have-")
                c.connect()
                val code = c.responseCode
                if (code == 416) {   // the saved part is already the whole file (the app stopped just before the last step)
                    c.disconnect()
                    if (p.length() in MIN_BYTES..MAX_BYTES) install(ctx, p) else { p.delete(); error = "download restarted, try again" }
                    return@Thread
                }
                if (code != 200 && code != 206) { error = "download http $code"; return@Thread }
                if (code == 200) have = 0L
                if (code == 206 && c.getHeaderField("Content-Range") == null) have = 0L
                val total = have + c.contentLengthLong
                if (total > MAX_BYTES) { error = "download too large"; p.delete(); return@Thread }
                FileOutputStream(p, have > 0).use { out ->
                    c.inputStream.use { ins ->
                        val buf = ByteArray(64 * 1024); var got = have
                        while (true) {
                            val n = ins.read(buf); if (n < 0) break
                            got += n
                            if (got > MAX_BYTES) throw java.io.IOException("model download is too large")
                            out.write(buf, 0, n)
                            if (total > 0) progress = (got * 100 / total).toInt().coerceIn(0, 99)
                        }
                    }
                }
                if (p.length() >= MIN_BYTES && p.length() <= MAX_BYTES) install(ctx, p) else error = "download too small"
            } catch (e: Throwable) { error = "download stopped, it will continue next time" }
            finally { running = false; if (!ready(ctx)) progress = -1 }
        }.start()
    }

    fun remove(ctx: Context) { try { engine = null; file(ctx).delete(); part(ctx).delete(); progress = -1 } catch (e: Throwable) { } }

    /** Writes the note JSON on the phone. Null when anything fails (the caller then uses the cloud). */
    @Synchronized
    fun generate(ctx: Context, system: String, user: String): String? {
        if (!ready(ctx)) return null
        return try {
            val llm = (engine ?: run {
                val opts = com.google.mediapipe.tasks.genai.llminference.LlmInference.LlmInferenceOptions.builder()
                    .setModelPath(file(ctx).absolutePath).setMaxTokens(1280).build()
                com.google.mediapipe.tasks.genai.llminference.LlmInference.createFromOptions(ctx.applicationContext, opts).also { engine = it }
            }) as com.google.mediapipe.tasks.genai.llminference.LlmInference
            val cut = if (user.length > MAX_INPUT_CHARS + 400) user.take(MAX_INPUT_CHARS + 400) else user
            val prompt = "<|im_start|>system\n$system<|im_end|>\n<|im_start|>user\n$cut<|im_end|>\n<|im_start|>assistant\n"
            llm.generateResponse(prompt)
        } catch (e: Throwable) { null }
    }
}
