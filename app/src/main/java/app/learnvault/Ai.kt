package app.learnvault

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Phase 3: video details (YouTube) and the Claude call that writes the detailed note + rating. */
object Ai {
    const val MODEL = "claude-haiku-5-5"
    private const val UA = "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"

    class Result(val data: JSONObject?, val error: String?)

    /** Writing rules for every note. Taken from the PDF / Word / doc-coauthoring skills you shared and the Humanizer idea (text that reads like a person wrote it). */
    private const val STYLE =
        "Writing rules for the note: " +
        "1) Open with one plain sentence saying what the video is about, then give the detail. " +
        "2) Short paragraphs of 2 to 3 sentences, separated by a blank line. No walls of text. " +
        "3) Explain a hard word the first time it appears. " +
        "4) Put facts, definitions, formulas and examples in the points list, not buried in the summary. " +
        "5) Write like a careful friend, not a robot: no filler such as 'delve', 'in conclusion' or 'it is important to note', no hype. " +
        "6) Never invent facts. If you only know the title, say it is likely about that and keep the summary short."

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
        "English" -> "English"
        "Hindi" -> "Hindi (Devanagari script)"
        "Hinglish" -> "Hinglish (Hindi written in English letters, casual like WhatsApp)"
        "Marathi" -> "Marathi"
        "Bengali" -> "Bengali"
        "Tamil" -> "Tamil"
        "Telugu" -> "Telugu"
        "Gujarati" -> "Gujarati"
        else -> "the same language as the video title"
    }

    private fun http(method: String, url: String, headers: Map<String, String>, body: String?): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15000
            c.readTimeout = 45000
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) } }
            val code = c.responseCode
            val stream = if (code < 400) c.inputStream else c.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return code to text
        } finally { c.disconnect() }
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

    /** Asks Claude for multiple-choice questions about one note. Reply: {"qs":[{"q","o":[4],"a":0-3,"e"}]}. */
    fun quiz(key: String, goal: String, lang: String, title: String, material: String, mode: String = "Auto"): Result {
        val language = if (lang == "Auto") "the same language as the material" else languageName(lang)
        val sys = "You write quiz questions that help a learner remember what they studied. " +
            "Reply with ONLY a JSON object, no other text: {\"qs\":[{\"q\":\"question\",\"o\":[\"A\",\"B\",\"C\",\"D\"],\"a\":0,\"e\":\"one short sentence on why the answer is right\"}]}. " +
            "Write 5 multiple-choice questions. Each has exactly 4 options and exactly one correct option; the index of the correct option is a (0 to 3). " +
            "Make the wrong options believable, and spread the correct answer across positions. " +
            "Ask only about facts, definitions, formulas and examples that are really in the material. Never invent facts. " +
            "Write questions, options and explanations in $language. ${modeHint(mode)}"
        val user = "Learner's goal: " + (if (goal.isBlank()) "general learning" else goal) + "\nTitle: $title\n\nMaterial:\n" + material.take(9000)
        val body = JSONObject()
            .put("model", MODEL).put("max_tokens", 1800).put("system", sys)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))
            .toString()
        return try {
            val (code, text) = http(
                "POST", "https://api.anthropic.com/v1/messages",
                mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01", "content-type" to "application/json"), body
            )
            if (code == 401 || code == 403) return Result(null, "key")
            if (code != 200) return Result(null, "http $code")
            val out = JSONObject(text).getJSONArray("content").getJSONObject(0).getString("text")
            val a = out.indexOf('{'); val b = out.lastIndexOf('}')
            if (a < 0 || b <= a) Result(null, "format") else Result(JSONObject(out.substring(a, b + 1)), null)
        } catch (e: org.json.JSONException) { Result(null, "format")
        } catch (e: Exception) { Result(null, "network") }
    }

    /** Answers a question from the learner's own saved notes. Context is numbered sources. Reply: {"answer","used":[numbers]} */
    fun ask(key: String, goal: String, mode: String, question: String, context: String): Result {
        val sys = "You answer a learner's question using ONLY their own saved notes, which are given as numbered sources like [1], [2]. " +
            "Reply with ONLY a JSON object, no other text: {\"answer\":\"text\",\"used\":[1,2]}. " +
            "Write the answer in short paragraphs (blank line between them). After each claim put the number of the source it came from in brackets, like [2]. " +
            "If the notes do not contain the answer, say so plainly, say what the notes do cover, and leave used empty. Never add facts that are not in the notes. " +
            "Answer in the same language and script the learner used in the question (Hindi, Hinglish or English). ${modeHint(mode)}"
        val user = "Learner's goal: " + (if (goal.isBlank()) "general learning" else goal) + "\n\nQuestion: " + question.take(500) + "\n\nNotes:\n" + context.take(14000)
        val body = JSONObject()
            .put("model", MODEL).put("max_tokens", 1500).put("system", sys)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))
            .toString()
        return try {
            val (code, text) = http(
                "POST", "https://api.anthropic.com/v1/messages",
                mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01", "content-type" to "application/json"), body
            )
            if (code == 401 || code == 403) return Result(null, "key")
            if (code != 200) return Result(null, "http $code")
            val out = JSONObject(text).getJSONArray("content").getJSONObject(0).getString("text")
            val a = out.indexOf('{'); val b = out.lastIndexOf('}')
            if (a < 0 || b <= a) Result(null, "format") else Result(JSONObject(out.substring(a, b + 1)), null)
        } catch (e: org.json.JSONException) { Result(null, "format")
        } catch (e: Exception) { Result(null, "network") }
    }

    /** YouTube title + channel (no key needed). Null for other sites or on failure. */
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
        extra: String, extraKind: String, recent: String, mode: String = "Auto"
    ): Result {
        val detail = if (extra.isBlank())
            "You only know the title, channel and platform, so write 4 to 6 sentences that say what the video is likely about."
        else
            "You have the video's $extraKind. Write a detailed summary of 8 to 12 sentences in short paragraphs, and give 5 to 8 key points."
        val sys = "You help a learner decide which videos are worth their time and write study notes for them. " +
            "Reply with ONLY a JSON object, no other text: " +
            "{\"cls\":0|1|2,\"topic\":\"max 3 words\",\"summary\":\"text with \\n\\n between paragraphs\",\"points\":[\"...\"],\"terms\":[{\"w\":\"word\",\"m\":\"meaning\"}],\"why\":\"one short sentence on why you gave this rating\"}. " +
            "cls 0 = Good, 1 = Medium, 2 = Useless. Judge it for THIS learner: work out their role from the goal (student, developer, video editor, researcher, or a general learner). " +
            "Content that teaches craft for that role is Good even if it looks like entertainment (for example a film scene breakdown for an editor). Pure time-pass is Useless. " +
            "$detail $STYLE ${modeHint(mode)} Write topic, summary, points, terms and why in ${languageName(lang)}. If there is nothing to put in terms, use an empty list."
        val user = "Learner's goal: " + (if (goal.isBlank()) "general learning" else goal) +
            (if (recent.isBlank()) "" else "\nThings this learner saved recently (mention a link to them only if truly related):\n$recent") +
            "\nPlatform: $platform ($kind)\nTitle: $title\nChannel: " + channel.ifBlank { "unknown" } +
            (if (extra.isBlank()) "" else "\n\n${extraKind.uppercase()}:\n$extra")
        val body = JSONObject()
            .put("model", MODEL).put("max_tokens", 2000).put("system", sys)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", user)))
            .toString()
        return try {
            val (code, text) = http(
                "POST", "https://api.anthropic.com/v1/messages",
                mapOf("x-api-key" to key, "anthropic-version" to "2023-06-01", "content-type" to "application/json"), body
            )
            if (code == 401 || code == 403) return Result(null, "key")
            if (code != 200) return Result(null, "http $code")
            val out = JSONObject(text).getJSONArray("content").getJSONObject(0).getString("text")
            val a = out.indexOf('{'); val b = out.lastIndexOf('}')
            if (a < 0 || b <= a) Result(null, "format") else Result(JSONObject(out.substring(a, b + 1)), null)
        } catch (e: org.json.JSONException) { Result(null, "format")
        } catch (e: Exception) { Result(null, "network") }
    }
}
