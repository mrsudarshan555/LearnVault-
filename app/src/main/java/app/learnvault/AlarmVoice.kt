package app.learnvault

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * What an alarm says. Three ways, tried in this order (see AlarmService):
 *  1. a sentence Gemini already spoke and we saved as a WAV file (made when the alarm / routine is saved, so no internet is needed at ring time),
 *  2. the phone's own TextToSpeech,
 *  3. the phone's normal alarm ringtone.
 * Only the sentence (name + subject + today's topic) is ever sent to Gemini.
 */
object AlarmVoice {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    /** "ai" (Gemini voice, saved), "phone" (the phone's voice) or "ring" (only the ringtone). */
    fun mode(ctx: Context): String = sp(ctx).getString("alarm_voice", "ai") ?: "ai"
    fun userName(ctx: Context): String = sp(ctx).getString("alarm_user", "") ?: ""

    /** From the page: "AI voice" / "Phone voice" / "Ring only" and the learner's name. Returns true when something changed. */
    fun setCfg(ctx: Context, label: String, name: String): Boolean {
        val m = when (label) { "Phone voice" -> "phone"; "Ring only" -> "ring"; else -> "ai" }
        val n = name.trim().take(40)
        val changed = m != mode(ctx) || n != userName(ctx)
        if (changed) sp(ctx).edit().putString("alarm_voice", m).putString("alarm_user", n).apply()
        return changed
    }

    // ---------- words, in the chosen language ----------
    class Words(val alarm: String, val stop: String, val snooze: String, val missed: String, val ringing: String, val quizHead: String, val quizCount: String, val quizWrong: String)

    private fun label(ctx: Context): String {
        val l = try { Store(ctx).lang } catch (e: Throwable) { "Auto" }
        if (l == "Auto" || l.isBlank()) return when (Locale.getDefault().language) { "hi" -> "Hindi"; "mr" -> "Marathi"; "bn" -> "Bengali"; "ta" -> "Tamil"; "te" -> "Telugu"; "gu" -> "Gujarati"; else -> "English" }
        return l
    }

    fun words(ctx: Context): Words = when (label(ctx)) {
        "Hindi" -> Words("अलार्म", "बंद करें", "5 मिनट बाद", "छूटा हुआ अलार्म", "अलार्म बज रहा है", "अलार्म बंद करने के लिए %d सवाल सही करो", "सही: %d / %d", "गलत। सही जवाब हरे में है")
        "Hinglish" -> Words("Alarm", "Band karo", "5 minute baad", "Chhoota hua alarm", "Alarm baj raha hai", "Alarm band karne ke liye %d sawaal sahi karo", "Sahi: %d / %d", "Galat. Sahi jawab hare mein hai")
        else -> Words("Alarm", "Stop", "Snooze 5 min", "Missed alarm", "Alarm is ringing", "Get %d answers right to stop the alarm", "Correct: %d / %d", "Wrong. The right answer is in green")
    }

    /** A short sentence for an alarm or a routine session. [subject] may be blank, [topic] is today's topic (may be blank). */
    fun sentence(ctx: Context, subject: String, topic: String): String {
        val n = userName(ctx).let { if (it.isBlank()) "" else "$it, " }
        val s = subject.trim(); val t = topic.trim()
        return when (label(ctx)) {
            "Hindi" -> n + (if (s.isBlank()) "समय हो गया है।" else "$s का समय हो गया है।") + (if (t.isBlank()) "" else " आज: $t।")
            "Hinglish" -> n + (if (s.isBlank()) "Time ho gaya hai." else "$s ka time ho gaya hai.") + (if (t.isBlank()) "" else " Aaj: $t.")
            "Marathi" -> n + (if (s.isBlank()) "वेळ झाली आहे." else "$s ची वेळ झाली आहे.") + (if (t.isBlank()) "" else " आज: $t.")
            "Bengali" -> n + (if (s.isBlank()) "সময় হয়েছে।" else "$s এর সময় হয়েছে।") + (if (t.isBlank()) "" else " আজ: $t।")
            "Tamil" -> n + (if (s.isBlank()) "நேரம் ஆகிவிட்டது." else "$s நேரம் ஆகிவிட்டது.") + (if (t.isBlank()) "" else " இன்று: $t.")
            "Telugu" -> n + (if (s.isBlank()) "సమయం అయింది." else "$s సమయం అయింది.") + (if (t.isBlank()) "" else " ఈ రోజు: $t.")
            "Gujarati" -> n + (if (s.isBlank()) "સમય થઈ ગયો છે." else "$s નો સમય થઈ ગયો છે.") + (if (t.isBlank()) "" else " આજે: $t.")
            else -> n + (if (s.isBlank()) "It is time." else "It is time for $s.") + (if (t.isBlank()) "" else " Today: $t.")
        }
    }

    /** The phone voice's language for the chosen app language (Hinglish is Hindi in Roman letters, so English-India reads it best). */
    fun locale(ctx: Context): Locale = when (label(ctx)) {
        "Hindi" -> Locale("hi", "IN"); "Hinglish" -> Locale("en", "IN"); "English" -> Locale("en", "IN")
        "Marathi" -> Locale("mr", "IN"); "Bengali" -> Locale("bn", "IN"); "Tamil" -> Locale("ta", "IN"); "Telugu" -> Locale("te", "IN"); "Gujarati" -> Locale("gu", "IN")
        else -> Locale.getDefault()
    }

    // ---------- the saved Gemini sound files ----------
    private fun dir(ctx: Context) = File(ctx.filesDir, "alarm_audio").also { it.mkdirs() }

    private fun hash(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { String.format(java.util.Locale.US, "%02x", it) }.take(20)

    fun fileFor(ctx: Context, sentence: String): File {
        val voice = try { Store(ctx).voice } catch (e: Throwable) { "Aoede" }
        return File(dir(ctx), hash("$voice|$sentence") + ".wav")
    }

    /** A usable saved file for this sentence, or null. */
    fun readyFile(ctx: Context, sentence: String): File? = fileFor(ctx, sentence).takeIf { it.isFile && it.length() > 2000 }

    /** 24 kHz, mono, 16-bit sound (what Ai.tts returns) with a WAV header so MediaPlayer can play it. */
    fun wav(pcm: ByteArray, rate: Int = 24000): ByteArray {
        val n = pcm.size; val h = ByteArray(44)
        fun i32(o: Int, v: Int) { h[o] = v.toByte(); h[o + 1] = (v shr 8).toByte(); h[o + 2] = (v shr 16).toByte(); h[o + 3] = (v shr 24).toByte() }
        fun i16(o: Int, v: Int) { h[o] = v.toByte(); h[o + 1] = (v shr 8).toByte() }
        "RIFF".toByteArray().copyInto(h, 0); i32(4, 36 + n); "WAVEfmt ".toByteArray().copyInto(h, 8)
        i32(16, 16); i16(20, 1); i16(22, 1); i32(24, rate); i32(28, rate * 2); i16(32, 2); i16(34, 16)
        "data".toByteArray().copyInto(h, 36); i32(40, n)
        return h + pcm
    }

    /** Makes the sound file for one sentence (said twice). True when the file is there afterwards. */
    private fun prepareOne(ctx: Context, sentence: String): Boolean {
        if (readyFile(ctx, sentence) != null) return true
        val key = try { Store(ctx).key } catch (e: Throwable) { "" }
        if (key.isBlank()) return false
        val voice = try { Store(ctx).voice } catch (e: Throwable) { "Aoede" }
        val pcm = Ai.tts(key, voice, sentence + "\n" + sentence)
        if (pcm == null || pcm.size < 4000) return false
        val f = fileFor(ctx, sentence); val tmp = File(f.path + ".tmp")
        return try { tmp.writeBytes(wav(pcm)); tmp.renameTo(f) } catch (e: Exception) { false }
    }

    /** Every sentence that may be needed in the next 7 days: single alarms and routine sessions. */
    private fun wanted(ctx: Context): List<String> {
        val out = LinkedHashSet<String>()
        val a = Alarms.all(ctx)
        for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            out.add(x.optString("speak").ifBlank { sentence(ctx, x.optString("label"), "") })
        }
        val plan = StudyPlan.get(ctx)
        val ss = plan?.optJSONArray("sessions")
        if (plan != null && ss != null) {
            val start = try { plan.optString("start").split("-").let { Calendar.getInstance().apply { clear(); set(it[0].toInt(), it[1].toInt() - 1, it[2].toInt(), 0, 0, 0) } } } catch (e: Exception) { null }
            if (start != null) {
                val today = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
                val d0 = Math.round((today.timeInMillis - start.timeInMillis) / 86_400_000.0).toInt()
                for (d in maxOf(d0, 0)..(d0 + 7)) {
                    if (d >= plan.optInt("days", 0)) break
                    for (i in 0 until ss.length()) out.add(planSentence(ctx, ss.getJSONObject(i), d))
                }
            }
        }
        return out.toList()
    }

    fun planSentence(ctx: Context, session: JSONObject, day: Int): String =
        session.optString("speak").ifBlank { sentence(ctx, session.optString("subject"), session.optJSONArray("items")?.optString(day).orEmpty()) }

    private val busy = AtomicBoolean(false)
    @Volatile private var again = false

    /** Makes the sound files for the next 7 days in the background (needs internet and the Gemini key; does nothing in "phone" / "ring" mode). */
    fun prepareAsync(ctx: Context) {
        val app = ctx.applicationContext
        if (mode(app) != "ai") return
        if (!busy.compareAndSet(false, true)) { again = true; return }
        Thread {
            try {
                do {
                    again = false
                    val list = wanted(app)
                    val keepNames = HashSet<String>()
                    for (s in list) { keepNames.add(fileFor(app, s).name); try { prepareOne(app, s) } catch (e: Throwable) { } }
                    dir(app).listFiles()?.forEach { if (it.name !in keepNames) it.delete() }       // old sentences go, so the folder stays small
                } while (again)
            } catch (e: Throwable) { } finally { busy.set(false) }
        }.start()
    }
}
