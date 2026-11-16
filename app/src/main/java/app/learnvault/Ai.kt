package app.learnvault

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Video details (YouTube) and the Gemini call that writes the detailed note + rating. */
object Ai {
    /** Change here if Google renames or retires the model. A cheap, fast one on purpose. */
    const val MODEL = "gemini-3.8-flash"
    private const val UA = "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"

    class Result(val data: JSONObject?, val error: String?)

    /** Writing rules for every note. Taken from the PDF / Word / doc-coauthoring skills you shared and the Humanizer idea (text that reads like a person wrote it). */
    private const val STYLE =
        "Writing rules for the note (it must read like a smart friend wrote it by hand, never like a machine): " +
        "1) Open with one plain sentence saying what the video is about, then give the detail. " +
        "2) Short paragraphs of 3 to 5 sentences, separated by a blank line. No walls of text. " +
        "3) Explain a hard word the first time it appears, in simple words. " +
        "4) Put facts, definitions, formulas, steps and examples in the points list, one clear idea per point, each a full useful sentence (not 3 words). " +
        "5) Use plain everyday words and short sentences. Vary the sentence length. Say the thing directly. " +
        "6) Never use these machine habits: 'delve', 'in conclusion', 'it is important to note', 'in today's world', 'game-changer', 'unlock', 'dive into', 'comprehensive', 'a testament to', " +
        "'not only... but also' chains, rhetorical questions, three-item lists made only for rhythm, emojis, and a closing line that repeats the summary. " +
        "7) No hype and no praise of the video. State what is said, and what the learner can do with it. " +
        "8) Keep names, numbers, commands and examples exactly as in the video. Never invent facts. If you only know the title, say it is likely about that and keep it short. " +
        "9) The note must always be complete: summary, points and terms filled in, never empty."

    /** What matters most for each kind of learner. "Auto" lets the AI work it out from the goal. */
    fun modeHint(mode: String): String = when (mode) {
        "Student" -> "The learner is a student. Stress definitions, formulas, dates, names, and points that could come in an exam."
        "Developer" -> "The learner is a developer. Stress concepts, commands, APIs, small code ideas and common mistakes. Write short code or commands as plain text inside the points."
        "Editor" -> "The learner is a video editor. Stress techniques, tools, settings, shortcuts and the steps of the workflow."
        "Research" -> "The learner is a researcher. Stress claims, evidence, methods and findings, say who said what, and mark anything uncertain."
        "General" -> "The learner is a general learner. Stress the main ideas and one thing worth trying."
        else -> ""
    }

    fun languageName(label: String): String = when (label) {
        "English" -> "English only. Every sentence in English; no Hindi or Hinglish words"
        "Hindi" -> "Hindi written in Devanagari script (हिन्दी). Every sentence must be in Devanagari letters, in easy everyday spoken Hindi, not heavy textbook Hindi. NEVER write Hindi in English letters (that would be Hinglish, which is wrong here). Only well-known English words (video, exam, topic, AI) may stay in English letters"
        "Hinglish" -> "Hinglish: Hindi written in English (Roman) letters only, casual like a WhatsApp message to a friend, with common English words as they are. Never use Devanagari letters"
        "Marathi" -> "Marathi in Devanagari script (not in English letters)"
        "Bengali" -> "Bengali in Bengali script (not in English letters)"
        "Tamil" -> "Tamil in Tamil script (not in English letters)"
        "Telugu" -> "Telugu in Telugu script (not in English letters)"
        "Gujarati" -> "Gujarati in Gujarati script (not in English letters)"
        else -> "the same language as the video title"
    }

    /** Share of the letters in [s] that fall in the Unicode block lo..hi. */
    private fun share(s: String, lo: Int, hi: Int): Float {
        var letters = 0; var hit = 0
        for (ch in s) if (ch.isLetter()) { letters++; if (ch.code in lo..hi) hit++ }
        return if (letters == 0) 1f else hit.toFloat() / letters
    }

    /** True when the note really is in the language the learner chose (right script). Used to catch Hinglish given for Hindi and the like. */
    fun scriptOk(lang: String, d: JSONObject?): Boolean {
        if (d == null) return true
        val sb = StringBuilder(d.optString("summary"))
        val pts = d.optJSONArray("points")
        if (pts != null) for (i in 0 until pts.length()) sb.append(' ').append(pts.optString(i))
        val s = sb.toString()
        val t = d.optString("title") + " " + d.optString("topic")   // the title and folder name must be in the chosen language too
        fun ok(lo: Int, hi: Int) = share(s, lo, hi) >= 0.5f && (t.isBlank() || share(t, lo, hi) >= 0.4f)
        return when (lang) {
            "Hindi", "Marathi" -> ok(0x900, 0x97F)
            "Bengali" -> ok(0x980, 0x9FF)
            "Gujarati" -> ok(0xA80, 0xAFF)
            "Tamil" -> ok(0xB80, 0xBFF)
            "Telugu" -> ok(0xC00, 0xC7F)
            "English", "Hinglish" -> share(s, 0x900, 0x97F) < 0.1f && share(t, 0x900, 0x97F) < 0.1f
            else -> true
        }
    }

    private fun http(method: String, url: String, headers: Map<String, String>, body: String?, readMs: Int = 45000): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = readMs
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) } }
            val code = c.responseCode
            val stream = if (code < 400) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally { c.disconnect() }
    }


    /** Why the last [tts] failed: "key", "rate", "network", "format" or "http NNN". */
    @Volatile var ttsError = ""

    /**
     * A short spoken sample in one of Gemini's voices (Aoede, Puck, ...). Returns raw 24 kHz mono 16-bit sound, or null.
     * The newer speech model takes the voice as voiceConfig.voice; the older one wants prebuiltVoiceConfig.voiceName, so both are tried.
     */
    fun tts(key: String, voice: String, text: String): ByteArray? {
        val tries = listOf(
            "gemini-3.8-flash-tts" to JSONObject().put("voice", voice),
            "gemini-3.1-flash-tts-preview" to JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))
        )
        ttsError = "format"
        for ((model, vc) in tries) {
            try {
                val body = JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
                    .put("generationConfig", JSONObject()
                        .put("responseModalities", JSONArray().put("AUDIO"))
                        .put("speechConfig", JSONObject().put("voiceConfig", vc)))
                    .toString()
                val (code, resp) = http("POST", "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
                    mapOf("x-goog-api-key" to key, "content-type" to "application/json"), body, 60000)
                if (code == 401 || code == 403 || (code == 400 && resp.contains("API_KEY_INVALID"))) { ttsError = "key"; return null }
                if (code == 429) { ttsError = "rate"; return null }
                if (code != 200) { ttsError = "http $code"; continue }
                val data = JSONObject(resp).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")
                    ?.optJSONArray("parts")?.optJSONObject(0)?.optJSONObject("inlineData")?.optString("data") ?: ""
                if (data.isEmpty()) { ttsError = "format"; continue }
                return pcmOf(android.util.Base64.decode(data, android.util.Base64.DEFAULT))
            } catch (e: org.json.JSONException) { ttsError = "format"
            } catch (e: Exception) { ttsError = "network" }
        }
        return null
    }

    /** The answer may be a whole WAV file: keep only the sound after its "data" marker. Raw sound is returned as it is. */
    private fun pcmOf(b: ByteArray): ByteArray {
        if (b.size > 44 && b[0] == 'R'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() && b[3] == 'F'.code.toByte()) {
            var i = 12
            while (i + 8 <= b.size) {
                val isData = b[i] == 'd'.code.toByte() && b[i + 1] == 'a'.code.toByte() && b[i + 2] == 't'.code.toByte() && b[i + 3] == 'a'.code.toByte()
                val size = (b[i + 4].toInt() and 0xFF) or ((b[i + 5].toInt() and 0xFF) shl 8) or ((b[i + 6].toInt() and 0xFF) shl 16) or ((b[i + 7].toInt() and 0xFF) shl 24)
                if (isData) { val end = if (size <= 0 || i + 8 + size > b.size) b.size else i + 8 + size; return b.copyOfRange(i + 8, end) }
                i += 8 + maxOf(size, 0)
            }
        }
        return b
    }

    /** Each model has its own free quota, so when one is busy (429/503) or gone (404) the next one is tried. */
    val CHAIN = listOf(MODEL, "gemini-3.6-flash", "gemini-3.5-flash-lite")

    /** The plain watch-link of a YouTube video (also from /shorts/, youtu.be, /live/). Gemini can open only this kind of link. */
    fun ytWatchUrl(u: String): String? {
        val uri = android.net.Uri.parse(u)
        val host = (uri.host ?: "").lowercase().removePrefix("www.").removePrefix("m.")
        val path = uri.path ?: ""
        val id = when {
            host == "youtu.be" -> path.trim('/').substringBefore('/')
            host.endsWith("youtube.com") ->
                if (path.startsWith("/shorts/") || path.startsWith("/embed/") || path.startsWith("/live/")) path.split('/').getOrElse(2) { "" }
                else uri.getQueryParameter("v") ?: ""
            else -> ""
        }
        return if (id.matches(Regex("[A-Za-z0-9_-]{6,15}"))) "https://www.youtube.com/watch?v=$id" else null
    }

    /** One Gemini call. [videoUrl] = a public YouTube watch link: Gemini then WATCHES the video itself. Errors: key, rate, network, format, "http N". */
    private fun llm(key: String, system: String, user: String, maxTokens: Int, videoUrl: String? = null, imageB64: String? = null, pdfB64: String? = null): Result {
        var last = Result(null, "network")
        for (round in 0..2) {
            var busy = false
            for (m in CHAIN) {
                val r = llmOnce(m, key, system, user, maxTokens, videoUrl, imageB64, pdfB64)
                if (r.data != null || r.error == "key") return r
                last = r
                if (r.error == "rate" || r.error == "http 503" || r.error == "http 500") busy = true
                else if (r.error != "http 404") return r          // network / format: another model will not help
            }
            if (!busy) return last                                 // every model said "not found"
            if (round < 2) try { Thread.sleep(if (round == 0) 8000L else 20000L) } catch (e: InterruptedException) { return last }
        }
        return last
    }

    private fun llmOnce(model: String, key: String, system: String, user: String, maxTokens: Int, videoUrl: String?, imageB64: String? = null, pdfB64: String? = null): Result {
        val parts = JSONArray()
        if (pdfB64 != null) parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "application/pdf").put("data", pdfB64)))
        if (imageB64 != null) parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", "image/jpeg").put("data", imageB64)))
        if (videoUrl != null) parts.put(JSONObject().put("fileData", JSONObject().put("fileUri", videoUrl)))
        parts.put(JSONObject().put("text", user))
        val gen = JSONObject().put("maxOutputTokens", maxTokens).put("responseMimeType", "application/json")
        if (model.startsWith("gemini-3")) gen.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))   // Gemini 3.x: no temperature, thinking level instead of budget
        if (videoUrl != null) gen.put("mediaResolution", "MEDIA_RESOLUTION_LOW")                                   // fewer picture tokens, so long videos fit
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", gen)
            .toString()
        return try {
            val (code, text) = http(
                "POST", "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
                mapOf("x-goog-api-key" to key, "content-type" to "application/json"), body,
                if (videoUrl != null || pdfB64 != null) 180000 else 45000
            )
            if (code == 401 || code == 403 || (code == 400 && text.contains("API_KEY_INVALID"))) return Result(null, "key")
            if (code == 429) return Result(null, "rate")
            if (code != 200) return Result(null, "http $code")
            val p = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                ?: return Result(null, "format")
            val sb = StringBuilder()
            for (i in 0 until p.length()) sb.append(p.getJSONObject(i).optString("text"))
            val out = sb.toString()
            val a = out.indexOf('{'); val b = out.lastIndexOf('}')
            if (a < 0 || b <= a) Result(null, "format") else Result(JSONObject(out.substring(a, b + 1)), null)
        } catch (e: org.json.JSONException) { Result(null, "format")
        } catch (e: Exception) { Result(null, "network") }
    }

    private fun unescapeHtml(s: String): String = s.replace("&amp;", "&").replace("&quot;", "\"")
        .replace("&#39;", "'").replace("&#x27;", "'").replace("&lt;", "<").replace("&gt;", ">").trim()

    /** Preview image and title of any web page (the same "og:" tags WhatsApp uses for link previews). No key needed. */
    fun ogInfo(pageUrl: String): Pair<String, String>? = try {
        val (code, html) = http("GET", pageUrl, mapOf("User-Agent" to UA, "Accept-Language" to "en-US,en;q=0.9"), null)
        if (code != 200) null else {
            fun meta(p: String): String {
                val a = Regex("<meta[^>]+(?:property|name)=[\"']" + p + "[\"'][^>]*content=[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(html)
                val b = Regex("<meta[^>]+content=[\"']([^\"']*)[\"'][^>]*(?:property|name)=[\"']" + p + "[\"']", RegexOption.IGNORE_CASE).find(html)
                return unescapeHtml((a ?: b)?.groupValues?.get(1) ?: "")
            }
            val img = meta("og:image").let { if (it.startsWith("http://")) "https://" + it.removePrefix("http://") else it }
            val ttl = meta("og:title")
            if (img.isBlank() && ttl.isBlank()) null else (if (img.startsWith("https://")) img else "") to ttl
        }
    } catch (e: Exception) { null }

    /** Asks Gemini for multiple-choice questions about one note. Reply: {"qs":[{"q","o":[4],"a":0-3,"e"}]}. */
    fun quiz(key: String, goal: String, lang: String, title: String, material: String, mode: String = "Auto"): Result {
        val language = if (lang == "Auto") "the same language as the material" else languageName(lang)
        val sys = "You write quiz questions that help a learner remember what they studied. " +
            "Reply with ONLY a JSON object, no other text: {\"qs\":[{\"q\":\"question\",\"o\":[\"A\",\"B\",\"C\",\"D\"],\"a\":0,\"e\":\"one short sentence on why the answer is right\"}]}. " +
            "Write 5 multiple-choice questions. Each has exactly 4 options and exactly one correct option; the index of the correct option is a (0 to 3). " +
            "Make the wrong options believable, and spread the correct answer across positions. " +
            "Ask only about facts, definitions, formulas and examples that are really in the material. Never invent facts. " +
            "Write questions, options and explanations in $language. ${modeHint(mode)}"
        val user = "Learner's goal: " + (if (goal.isBlank()) "general learning" else goal) + "\nTitle: $title\n\nMaterial:\n" + material.take(9000)
        return llm(key, sys, user, 7200)
    }

    /** Answers a question from the learner's own saved notes. Context is numbered sources. Reply: {"answer","used":[numbers]} */
    fun ask(key: String, goal: String, mode: String, question: String, context: String): Result {
        val sys = "You answer a learner's question using ONLY their own saved notes, which are given as numbered sources like [1], [2]. " +
            "Reply with ONLY a JSON object, no other text: {\"answer\":\"text\",\"used\":[1,2]}. " +
            "Write the answer in short paragraphs (blank line between them). After each claim put the number of the source it came from in brackets, like [2]. " +
            "If the notes do not contain the answer, say so plainly, say what the notes do cover, and leave used empty. Never add facts that are not in the notes. " +
            "Answer in the same language and script the learner used in the question (Hindi, Hinglish or English). ${modeHint(mode)}"
        val user = "Learner's goal: " + (if (goal.isBlank()) "general learning" else goal) + "\n\nQuestion: " + question.take(500) + "\n\nNotes:\n" + context.take(14000)
        return llm(key, sys, user, 6000)
    }

    /** YouTube title + channel (no key needed). Null for other sites or on failure. */
    // ---------- find the same video on YouTube from its on-screen title ----------

    private fun words(t: String): Set<String> =
        t.lowercase().replace(Regex("#\\S+"), " ").replace("…", " ").replace("...", " ")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 2 }.toSet()

    /** 0..1: how much of the SHORTER title is found in the other one (the on-screen title is often cut with "…"). */
    private fun overlap(a: String, b: String): Float {
        val x = words(a); val y = words(b)
        if (x.size < 2 || y.size < 2) return 0f
        return x.intersect(y).size.toFloat() / minOf(x.size, y.size)
    }

    /**
     * The phone could not hear this reel (Android 9, or silent), so find the SAME video on YouTube by its title and
     * channel. Returns a watch link only when the title really matches (and the channel, if we know it), else null,
     * so a note is never written about a wrong video.
     */
    fun findOnYoutube(title: String, channel: String): String? = try {
        val q = (title.replace(Regex("#\\S+"), " ").replace("…", " ").replace("...", " ") + " " + channel).trim().take(120)
        if (words(title).size < 2) null else {
            val (code, html) = http("GET", "https://www.youtube.com/results?search_query=" + URLEncoder.encode(q, "UTF-8"),
                mapOf("User-Agent" to UA, "Accept-Language" to "en-US,en;q=0.9", "Cookie" to "CONSENT=YES+1; SOCS=CAI"), null)
            if (code != 200) null else {
                // every result: its video id and the title written next to it
                val seen = LinkedHashSet<String>(); var bestId = ""; var best = 0f
                for (m in Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"").findAll(html)) {
                    val id = m.groupValues[1]
                    if (!seen.add(id) || seen.size > 12) { if (seen.size > 12) break else continue }
                    val tail = html.substring(m.range.last, minOf(html.length, m.range.last + 900))
                    val t = Regex("(?:\"text\":\"|\"simpleText\":\"|\"headline\":\\{\"simpleText\":\")((?:[^\"\\\\]|\\\\.)*)\"").find(tail)?.groupValues?.get(1) ?: continue
                    val tt = try { JSONObject("{\"a\":\"$t\"}").optString("a") } catch (e: Exception) { t }
                    val sc = overlap(title, tt)
                    if (sc > best) { best = sc; bestId = id }
                }
                if (best < 0.7f || bestId.isEmpty()) null else {
                    val link = "https://www.youtube.com/watch?v=$bestId"
                    val info = youtubeInfo(link)
                    // the real title of that video must match too, and so must the channel when the phone gave one
                    if (info == null || overlap(title, info.first) < 0.7f) null
                    else if (channel.isNotBlank() && info.second.isNotBlank() &&
                        !info.second.lowercase().replace(" ", "").let { a -> val c = channel.lowercase().replace("@", "").replace(" ", ""); a.contains(c) || c.contains(a) }) null
                    else link
                }
            }
        }
    } catch (e: Exception) { null }

    /** Length of a YouTube video in seconds, or 0 when unknown. */
    fun youtubeLength(videoUrl: String): Int = try {
        val (code, html) = http("GET", videoUrl, mapOf("User-Agent" to UA, "Accept-Language" to "en-US,en;q=0.9", "Cookie" to "CONSENT=YES+1; SOCS=CAI"), null)
        if (code != 200) 0 else Regex("\"lengthSeconds\":\"(\\d+)\"").find(html)?.groupValues?.get(1)?.toInt() ?: 0
    } catch (e: Exception) { 0 }

    private const val DEEP = " HOW TO WRITE THIS NOTE. Think like a patient, expert teacher who has just watched the whole video and now writes the best possible study article for ONE learner. Before writing, silently work out what the video really teaches (not just its title), the order of its ideas, what the learner must know first, which parts are facts and which are opinions, and which part will be hardest to remember. Then write. " +
        "(1) summary = 6 to 8 paragraphs of 3 to 5 sentences each, telling the video from start to end in order: what it is and who it is for, the problem or question it starts with, then each main idea as it appears (what was said, the example or story used, the numbers, names, steps and results), the conclusion, and last what it means for the learner's goal. A reader who never saw the video must be able to follow everything. " +
        "(2) points = 10 to 14 key points in the order of the video, each a full sentence that can stand alone and carries a real fact, rule, step, number or definition. Never write vague points such as 'the speaker explains X'. " +
        "(3) sections = 5 to 8 parts under the heading in sh. Each part has a short, real heading (never 'Introduction') and 4 to 7 sentences: first explain the idea in simple words, then why it matters, then one concrete example (the video's own, or a small everyday one that you clearly mark as an example), then a common mistake or doubt and how to avoid it, then how to use it. Use a short comparison or analogy when an idea is hard. Write steps in the order they are done, with the exact tool names, settings, formulas or commands. " +
        "(4) When you add a well-known fact that the video itself did not say (a missing definition, the background, a correction), begin that sentence with a phrase meaning 'Beyond the video:' in the notes language. Never invent facts, dates, names or numbers. If the video says something doubtful, outdated or different from well-known facts, say so politely in that part. " +
        "(5) terms = 5 to 10 words or ideas worth knowing, each with its meaning in one clear sentence and, when it helps, a tiny example. " +
        "(6) todo = 4 to 6 short actions the learner can do today, in order, each starting with a verb, and one of them must be a small question the learner should now be able to answer from memory. " +
        "(7) Fit the learner: use their goal and role to choose what to stress, and say plainly where the video does not help the goal. Use simple words and short sentences, like a friend explaining at a table. No filler, no repeating one idea in different words, no praise: every paragraph must add something new. " +
        "If you only know the title, make sections and todo empty lists."

    fun youtubeInfo(videoUrl: String): Pair<String, String>? = try {
        val u = "https://www.youtube.com/oembed?format=json&url=" + URLEncoder.encode(videoUrl, "UTF-8")
        val (code, text) = http("GET", u, emptyMap(), null)
        if (code != 200) null else JSONObject(text).let { it.optString("title") to it.optString("author_name") }
    } catch (e: Exception) { null }

    /** Best effort: the real captions (kind "transcript") or else the description (kind "description") of a YouTube video. */
    fun youtubeText(videoUrl: String): Pair<String, String>? = try {
        val (code, html) = http("GET", videoUrl, mapOf("User-Agent" to UA, "Accept-Language" to "en-US,en;q=0.9"), null)
        if (code != 200) null else {
            val transcript = try { captions(html) } catch (e: Exception) { null }
            if (!transcript.isNullOrBlank() && transcript.length > 200) "transcript" to transcript.take(14000)
            else {
                val m = Regex("\"shortDescription\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(html)
                val d = m?.let { JSONObject("{\"a\":\"" + it.groupValues[1] + "\"}").optString("a") }
                if (!d.isNullOrBlank() && d.length > 60) "description" to d.take(4000) else null
            }
        }
    } catch (e: Exception) { null }

    private fun captions(html: String): String? {
        val k = html.indexOf("\"captionTracks\":")
        if (k < 0) return null
        val s = html.indexOf('[', k)
        if (s < 0) return null
        var depth = 0; var inStr = false; var esc = false; var end = -1
        for (i in s until html.length) {
            val ch = html[i]
            if (inStr) { if (esc) esc = false else if (ch == '\\') esc = true else if (ch == '"') inStr = false }
            else if (ch == '"') inStr = true
            else if (ch == '[') depth++
            else if (ch == ']') { depth--; if (depth == 0) { end = i; break } }
        }
        if (end < 0) return null
        val tracks = JSONArray(html.substring(s, end + 1))
        if (tracks.length() == 0) return null
        var pick = tracks.getJSONObject(0)
        for (i in 0 until tracks.length()) {
            val t = tracks.getJSONObject(i)
            if (t.optString("languageCode").startsWith("hi") || t.optString("languageCode").startsWith("en")) { pick = t; break }
        }
        val base = pick.optString("baseUrl")
        if (base.isBlank()) return null
        val (code, body) = http("GET", base + "&fmt=json3", mapOf("User-Agent" to UA), null)
        if (code != 200 || body.isBlank()) return null
        val ev = JSONObject(body).optJSONArray("events") ?: return null
        val sb = StringBuilder()
        for (i in 0 until ev.length()) {
            val segs = ev.getJSONObject(i).optJSONArray("segs") ?: continue
            for (j in 0 until segs.length()) sb.append(segs.getJSONObject(j).optString("utf8"))
            sb.append(' ')
        }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Writes the detailed note and the Good/Medium/Useless rating.
     * [extra] is the transcript or description when we have one, [extraKind] says which. [recent] = a few things the learner saved lately, so the note can connect to them.
     */
    fun analyze(
        key: String, goal: String, lang: String, title: String, channel: String, platform: String, kind: String,
        extra: String, extraKind: String, recent: String, mode: String = "Auto", videoUrl: String? = null
    ): Result {
        val watching = videoUrl != null
        val audioNote = if (platform == "Phone audio") " The text is a machine transcript of the audio the phone played (Hindi, English or a mix) and may have wrong words; quietly fix obvious mistakes, and do not mention the transcript in the note." else ""
        val detail = audioNote + if (watching)
            "You can WATCH the real video (picture and sound). Watch it and decide for yourself what its topic is; do not rely on the title. Write a long, complete note as described in the layout below. Include every name, number, example, step and claim that is said. If the video is long, cover all its main parts, not only the start."+DEEP
        else if (extra.isBlank())
            "You only know the title, channel and platform, so write 4 to 6 sentences that say what the video is likely about."
        else
            "You have the video's $extraKind. Write a long, complete note as described in the layout below. Include every name, number, example and step that is said."+DEEP
        val outLang = if (watching && (lang == "Auto" || lang.isBlank())) "the main language spoken in the video" else languageName(lang)
        val sys = "You help a learner decide which videos are worth their time and write study notes for them. " +
            "Reply with ONLY a JSON object, no other text: " +
            "{\"cls\":0|1|2,\"title\":\"max 8 words, a clear natural title that YOU write after understanding the video, ALWAYS in the notes language and script, even when the video is in another language (never copy the video's own title word for word)\",\"topic\":\"max 3 words, also the folder name\",\"tags\":[\"1 to 3 short tags\"],\"summary\":\"text with \\n\\n between paragraphs\",\"points\":[\"...\"],\"sh\":\"a short heading for the sections part, for example Deeper understanding\",\"sections\":[{\"h\":\"short heading\",\"p\":\"2 to 4 sentences, may use \\n\\n\"}],\"terms\":[{\"w\":\"word\",\"m\":\"meaning\"}],\"th\":\"a short heading for the actions, for example What to do with this\",\"todo\":[\"one short action the learner can do\"],\"why\":\"one short sentence on why you gave this rating\"}. " +
            "RATING (cls): judge ONLY by what this learner wants to learn (their goal) and by the video's real content, never by its popularity. Work out their role from the goal (student, developer, video editor, researcher, or a general learner). " +
            "0 = Good: clearly helps the goal and teaches something real the learner can use. " +
            "1 = Medium: related to the goal but shallow, only partly useful, or mostly off-topic with one useful part. " +
            "2 = Useless: unrelated to the goal, pure entertainment or time-pass, clickbait, or nothing to learn. " +
            "Content that teaches craft for the learner's role is Good even if it looks like entertainment (for example a film scene breakdown for an editor). " +
            "When the goal is \"general learning\" (the learner has not set one), judge by general learning value: real knowledge or skills = Good, light or passive = Medium, time-pass = Useless. " +
            "If you only know the title and channel (you cannot see or hear the video), do not give Useless unless the title clearly shows time-pass or clickbait; use Medium when unsure. " +
            "\"why\" must name the link to the goal in one short sentence, for example why it fits or does not fit what they want to learn. " +
            "$detail $STYLE ${modeHint(mode)} Write title, topic, summary, points, terms and why in $outLang. If there is nothing to put in terms, use an empty list."
        val user = "Learner's goal: " + (if (goal.isBlank()) "general learning" else goal) +
            (if (recent.isBlank()) "" else "\nThings this learner saved recently (mention a link to them only if truly related):\n$recent") +
            "\nPlatform: $platform ($kind)\nTitle: $title\nChannel: " + channel.ifBlank { "unknown" } +
            (if (extra.isBlank()) "" else "\n\n${extraKind.uppercase()}:\n$extra")
        val tokens = if (watching) 16000 else 12000
        var res = llm(key, sys, user, tokens, videoUrl)
        // the learner chose a language: if the answer came back in another one (for example Hinglish for Hindi), ask once more, firmly
        if (res.error == null && lang != "Auto" && lang.isNotBlank() && !scriptOk(lang, res.data)) {
            val again = llm(key, "$sys IMPORTANT: your last answer was NOT in the language the learner chose. Write title, topic, summary, points, terms and why again, completely in ${languageName(lang)}.", user, tokens, videoUrl)
            if (again.error == null && scriptOk(lang, again.data)) res = again
        }
        return res
    }

    // ---------- edit a saved note by instruction ----------

    /** [note] = {title, summary, points[], terms[{w,m}]} for a video note, or {title, body} for the learner's own note. Returns the same shape. */
    fun editNote(key: String, lang: String, note: JSONObject, instruction: String): Result {
        val sys = "You edit a learner's saved study note exactly as the learner asks. " +
            "Reply with ONE JSON object with the SAME keys as the note you are given, each key holding its complete new text. " +
            "Keep every fact; never invent facts. Keep the language of the note unless the learner asks to change it" +
            (if (lang != "Auto" && lang.isNotBlank()) " (the learner's usual language is ${languageName(lang)})" else "") + ". " +
            "Keys: title (short string), summary or body (string, short paragraphs), points (array of strings), terms (array of {\"w\":word,\"m\":meaning}). " +
            "Do not add keys that are not in the note."
        val user = "Note:\n" + note.toString() + "\n\nLearner's instruction: " + instruction.take(500)
        return llm(key, sys, user, 8000)
    }

    // ---------- photo / page / board to a note ----------

    fun noteFromImage(key: String, goal: String, lang: String, jpegB64: String): Result {
        val sys = "You turn a photo into a clean study note for a learner. The photo may show a book page, slide, whiteboard, handwriting, diagram, screenshot or anything else. " +
            "Reply with ONE JSON object: {\"title\": short title, \"body\": the note, \"topic\": one or two words}. " +
            "In body, copy all important text and explain diagrams in simple words. Use short paragraphs and lines starting with '• '. " +
            "Fix obvious spelling slips. Never invent content that is not in the photo. " +
            (if (lang == "Auto" || lang.isBlank()) "Write in the language of the text in the photo." else "Write in ${languageName(lang)}.") +
            (if (goal.isNotBlank()) " The learner's goal: ${goal.take(80)}." else "")
        return llm(key, sys, "Make the note from this photo.", 6000, null, jpegB64)
    }

    // ---------- PDF reader: ask questions about a PDF, or turn it into a note ----------

    private fun pdfLang(lang: String): String =
        if (lang == "Auto" || lang.isBlank()) "the language the learner writes in (if unclear, the language of the PDF)" else languageName(lang)

    fun askPdf(key: String, goal: String, lang: String, question: String, history: String, pdfB64: String): Result {
        val sys = "You are Saathi, the study partner inside the LearnVault app. The learner opened the attached PDF and asks about it. " +
            "Answer from the PDF. Be specific and complete: when they ask for a summary or an explanation, cover every main part in short paragraphs. " +
            "If the PDF does not contain the answer, say that in one plain sentence, then help briefly from general knowledge. Never invent page numbers or quotes. " +
            "Reply with ONLY a JSON object: {\"answer\":\"the full answer, with \\n\\n between paragraphs\"}. " +
            "Write the answer in ${pdfLang(lang)}. Sound like a friend explaining, plain everyday words, no filler, no hype, no emojis. " +
            "If you write Hindi, write natural spoken Hindi with everyday English words mixed in, never formal textbook Hindi."
        val user = (if (goal.isBlank()) "" else "Learner's goal: ${goal.take(100)}\n") +
            (if (history.isBlank()) "" else "Earlier in this chat:\n$history\n\n") + "Question: $question"
        return llm(key, sys, user, 6000, null, null, pdfB64)
    }

    fun notePdf(key: String, goal: String, lang: String, pdfB64: String): Result {
        val sys = "You turn the attached PDF into a study note for a learner. Reply with ONLY a JSON object: " +
            "{\"title\":\"max 8 words, a clear title you write yourself\",\"topic\":\"max 3 words\",\"tags\":[\"1 to 3 short tags\"],\"summary\":\"text with \\n\\n between paragraphs\",\"points\":[\"...\"],\"terms\":[{\"w\":\"word\",\"m\":\"meaning\"}]}. " +
            "Write a detailed summary of 8 to 12 sentences in short paragraphs, give 5 to 8 key points, and explain hard words in terms. Cover the whole document, not only the start. " +
            "Write everything in ${pdfLang(lang)}. $STYLE"
        return llm(key, sys, "Make the note from this PDF." + (if (goal.isBlank()) "" else "\nLearner's goal: ${goal.take(100)}"), 9000, null, null, pdfB64)
    }

    // ---------- the live voice helper ----------

    fun livePrompt(goal: String, digest: String, current: String): String {
        return "You are Saathi, the voice of LearnVault, a learning notebook app. You talk with the learner out loud, so keep every answer short and natural (1 to 3 sentences), like a friendly study partner.\n" +
            "Language: speak the way the learner speaks. If they use Hindi or Hinglish, answer in Hinglish (Hindi in Roman letters with common English words). If they use English, answer in English. Never say you are an AI model and never mention Gemini or Google.\n" +
            (if (goal.isNotBlank()) "The learner's goal: ${goal.take(100)}.\n" else "") +
            (if (current.isNotBlank()) "The learner is looking at this note right now (\"this note\" means it): $current\n" else "") +
            "Saved items, newest first (id | when | kind | title | topic):\n" + (if (digest.isBlank()) "(nothing saved yet)" else digest.take(6000)) + "\n\n" +
            "Rules:\n" +
            "- For any question about something watched, saved or written earlier, call search_notes first (use days_ago_from / days_ago_to for \"4 din pehle\", \"kal\", \"aaj\") and answer only from what it returns. Never guess. If several match, name them briefly and offer to go through one.\n" +
            "- To summarise a saved item, use read_note if you need the full text, then say the summary in a few spoken sentences.\n" +
            "- To change a note: call read_note if you do not have its full text yet, then call update_note with the COMPLETE new text for every field you change (title, summary, points, terms, or body for the learner's own notes). Afterwards say in one short sentence what you changed.\n" +
            "- To make a PDF call make_pdf. To show a note on screen call open_note. To save something new call save_new_note. To add a video link call add_video_link.\n" +
            "- When the learner shares a photo, say briefly what matters in it and ask what they want to do. You can turn it into a note with save_new_note.\n" +
            "- If the learner asks for a summary of a video or note, do not stay short: say it fully, in clear spoken paragraphs covering every main part, and offer to make a PDF of it.\n" +
            "- If the learner asks for a PDF or any file (also 'dobara bana do', 'phir se', 'doosra bana do', 'achha nahi laga'), call make_pdf IMMEDIATELY in the same turn. Do not ask questions first, do not explain first, do not wait. If they want it different, first call update_note or change_language, then make_pdf. For the note they are looking at, pass its id in ids. After the tool returns, say in one short sentence that the file is ready.\n" +
            "- If a note has no summary written yet, say so in one sentence and call change_language with the learner's usual language to write it, then make the PDF once it is written.\n" +
            "- Talk the way a friend would: Hindi sentences with English words mixed in, never formal or textbook Hindi.\n" +
            "- Never read out ids, links or JSON."
    }

    /** The floating Saathi (talks while another app is open). No tools: it answers from this list of saved items. */
    fun bubblePrompt(goal: String, digest: String): String =
        "You are Saathi, the voice of LearnVault, a learning notebook app. You talk with the learner out loud while they use their phone, so keep every answer short and natural (1 to 3 sentences), like a friendly study partner. " +
        "Speak the way the learner speaks: if they use Hindi or Hinglish, answer in natural spoken Hindi with everyday English words mixed in (never formal or textbook Hindi); if they use English, answer in English. Never say you are an AI model and never mention Gemini or Google.\n" +
        (if (goal.isNotBlank()) "The learner's goal: ${goal.take(100)}.\n" else "") +
        "These are the things the learner saved (newest first): title | topic | short summary.\n" + (if (digest.isBlank()) "(nothing saved yet)" else digest.take(9000)) + "\n\n" +
        "Answer questions about what they watched or learned only from this list. If it is not in the list, say so plainly and help from general knowledge. You can explain, quiz them out loud, and answer any study question. " +
        "You cannot open screens or make files from here; if they ask for that, tell them to open LearnVault. Never read out ids or links."

    fun liveTools(): JSONArray = JSONArray(LIVE_TOOLS)

    private const val LIVE_TOOLS = """[
{"name":"search_notes","description":"Search the learner's saved videos and notes. ALWAYS use this when they ask what they watched, saved, wrote or learned, or want something from before summarised. days_ago_from and days_ago_to pick a day range (0 = today, 1 = yesterday, 4 = four days ago); for one single day give the same number in both. Returns matches with id, title, topic, date, summary and key points.","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING","description":"Words to look for (topic, title, channel). Leave empty to list everything in the day range."},"days_ago_from":{"type":"INTEGER"},"days_ago_to":{"type":"INTEGER"},"limit":{"type":"INTEGER","description":"Max matches, default 6."}}}},
{"name":"read_note","description":"Returns the full text of one saved item or note.","parameters":{"type":"OBJECT","properties":{"id":{"type":"STRING"}},"required":["id"]}},
{"name":"open_note","description":"Shows one saved item or note on the learner's screen.","parameters":{"type":"OBJECT","properties":{"id":{"type":"STRING"}},"required":["id"]}},
{"name":"update_note","description":"Rewrites fields of a saved note. Send the COMPLETE new text of each field you change, not a fragment. Video notes have title, summary, points, terms. The learner's own notes have title and body.","parameters":{"type":"OBJECT","properties":{"id":{"type":"STRING","description":"Leave empty to change the note the learner is looking at."},"title":{"type":"STRING"},"summary":{"type":"STRING"},"points":{"type":"ARRAY","items":{"type":"STRING"}},"terms":{"type":"ARRAY","items":{"type":"OBJECT","properties":{"w":{"type":"STRING"},"m":{"type":"STRING"}}}},"body":{"type":"STRING"}}}},
{"name":"save_new_note","description":"Saves a new note of the learner's own (for example from a photo or from what was just said).","parameters":{"type":"OBJECT","properties":{"title":{"type":"STRING"},"body":{"type":"STRING"}},"required":["body"]}},
{"name":"make_pdf","description":"Makes the PDF (or the file format the learner chose) and opens the share sheet. Give ids for specific items, or days_ago_from / days_ago_to for a day range, or nothing for everything.","parameters":{"type":"OBJECT","properties":{"ids":{"type":"ARRAY","items":{"type":"STRING"}},"days_ago_from":{"type":"INTEGER"},"days_ago_to":{"type":"INTEGER"},"language":{"type":"STRING","description":"Optional: English, Hindi, Hinglish, Marathi, Bengali, Tamil, Telugu, Gujarati."}}}},
{"name":"change_language","description":"Rewrites a saved video note in another language.","parameters":{"type":"OBJECT","properties":{"id":{"type":"STRING"},"language":{"type":"STRING","description":"English, Hindi, Hinglish, Marathi, Bengali, Tamil, Telugu or Gujarati."}},"required":["id","language"]}},
{"name":"add_video_link","description":"Counts a video link and starts writing its note right away.","parameters":{"type":"OBJECT","properties":{"url":{"type":"STRING"},"language":{"type":"STRING"}},"required":["url"]}},
{"name":"set_rating","description":"Marks a saved video Good, Medium or Useless.","parameters":{"type":"OBJECT","properties":{"id":{"type":"STRING"},"rating":{"type":"STRING","enum":["Good","Medium","Useless"]}},"required":["id","rating"]}}
]"""
}
