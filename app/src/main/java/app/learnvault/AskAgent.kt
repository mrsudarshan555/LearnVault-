package app.learnvault

import android.content.Context
import android.text.Html
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/**
 * The chat agent behind the Ask sheet (like ChatGPT / Claude): it can think, search the web, read the pages it finds and,
 * on the Pro plan, make pictures. [respond] returns the text to store as one chat message. Besides the answer it carries
 * small blocks the chat page draws as cards:
 *   :::steps ... :::   what it thought and did (opens when tapped)
 *   :::src Title|url ... :::   the pages it used
 *   ![alt](lv:file.png) or ![alt](https://...)   a picture
 */
object AskAgent {
    private const val IMAGE_MODEL = "gemini-2.5-flash-image"
    private const val COMMONS_API = "https://commons.wikimedia.org/w/api.php"

    class TopicImage(val url: String, val caption: String, val credit: String, val source: String)

    /** Search openly licensed Wikimedia Commons images for an educational topic. */
    fun findTopicImage(topic: String): TopicImage? {
        val query = topic.replace(Regex("\\s+"), " ").trim().take(140)
        if (query.length < 3) return null
        return try {
            val url = "$COMMONS_API?action=query&generator=search&gsrsearch=" +
                URLEncoder.encode(query, "UTF-8") +
                "&gsrnamespace=6&gsrlimit=5&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=768&format=json"
            val (code, body) = Ai.publicFetch(
                url,
                mapOf("User-Agent" to "LearnVault/1.0 (educational image search)", "Accept" to "application/json"),
                readMs = 10000,
                maxBytes = 512 * 1024
            )
            if (code != 200) return null
            val pages = JSONObject(body).optJSONObject("query")?.optJSONObject("pages") ?: return null
            val names = pages.keys()
            while (names.hasNext()) {
                val page = pages.optJSONObject(names.next()) ?: continue
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val image = info.optString("thumburl").ifBlank { info.optString("url") }
                if (!isCommonsImageUrl(image)) continue
                val metadata = info.optJSONObject("extmetadata")
                fun meta(key: String): String = metadata?.optJSONObject(key)?.optString("value")
                    ?.let { Html.fromHtml(it, Html.FROM_HTML_MODE_LEGACY).toString() }
                    ?.replace(Regex("\\s+"), " ")?.trim()?.take(100).orEmpty()
                val title = page.optString("title").removePrefix("File:").replace('_', ' ').replace('|', ' ').take(100)
                val credit = listOf("Wikimedia Commons", meta("Artist"), meta("LicenseShortName"))
                    .filter { it.isNotBlank() }.distinct().joinToString(" · ").replace('|', ' ').take(180)
                val source = info.optString("descriptionurl").takeIf(::isCommonsSourceUrl).orEmpty()
                return TopicImage(image, title.ifBlank { query }, credit, source)
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    fun isCommonsImageUrl(value: String): Boolean = try {
        val uri = android.net.Uri.parse(value)
        uri.scheme == "https" && uri.host.equals("upload.wikimedia.org", ignoreCase = true) &&
            (uri.port == -1 || uri.port == 443) && uri.userInfo == null
    } catch (_: Exception) { false }

    private fun isCommonsSourceUrl(value: String): Boolean = try {
        val uri = android.net.Uri.parse(value)
        uri.scheme == "https" && uri.host.equals("commons.wikimedia.org", ignoreCase = true) &&
            (uri.port == -1 || uri.port == 443) && uri.userInfo == null
    } catch (_: Exception) { false }

    /** The picture request is recognised from the words too (English, Hindi, Hinglish). */
    private val DRAW = Regex(
        "(?i)(\\b(create|generate|make|draw|design|paint)\\b.{0,40}\\b(image|picture|photo|logo|poster|wallpaper|illustration|sketch)\\b)|" +
        "((image|photo|picture|pic|tasveer|logo|poster)\\s*(bana|banao|banado|bana do|create|generate))|(इमेज|चित्र|फोटो|तस्वीर|लोगो|पोस्टर).{0,12}(बना|बनाओ|बनाइए|बनाना)"
    )
    fun wantsPicture(q: String): Boolean = DRAW.containsMatchIn(q)

    /** Plain text of an older message for the model: the cards and pictures are left out. */
    fun forModel(t: String): String = t
        .replace(Regex("(?s):::(steps|src)\\n.*?\\n:::\\n?"), "")
        .replace(Regex("(?s):::\\s*photo\\n.*?\\n:::\\n?"), "[a related image was shown]")
        .replace(Regex("(?m)^:::retry\\s*$"), "")
        .replace(Regex("(?m)^!\\[[^\\]]*]\\([^)]*\\)\\s*$"), "[a picture was shown]")
        .trim()

    fun respond(
        ctx: Context, key: String, goal: String, mode: String, question: String, history: String, memory: String,
        files: List<Pair<String, String>>?, web: Boolean, think: Boolean, picture: Boolean, isPro: Boolean
    ): String {
        if (picture) {
            if (!isPro) return "Making pictures is part of the Pro plan. Open Settings, then Premium, and choose Pro. Everything else (web search, thinking, notes) stays free."
            return draw(ctx, key, question, files)
        }
        return think(ctx, key, goal, mode, question, history, memory, files, web, think)
    }

    /** v4.145: one place for every error line. The word comes from the server ("sign_in", "credits", "rate" ...) or from Ai.kt. */
    fun errorText(word: String?): String = when (word) {
        "sign_in" -> "You are signed out. Open Settings > Account and sign in again."
        "credits" -> "Your credits for today are used up. They fill again tomorrow."
        "rate" -> "Saathi is very busy right now. Wait a minute and ask again."
        "busy" -> "Saathi is busy for a moment. Ask again in a few seconds."
        "key" -> "That Gemini key was refused. Add it again in Settings > AI."
        "server_key" -> "The server's AI key has a problem. Please tell the admin."
        "network", "wifi", "timeout" -> "No internet right now. Check the connection and ask again."
        else -> "The answer could not be made right now. Try once more."
    }

    private fun failText(code: Int, text: String): String {
        val w = Ai.serverWord(code, text)
        if (w != null) return errorText(w)
        return when {
            code == 401 || code == 403 || text.contains("API_KEY_INVALID") -> errorText("key")
            code == 429 -> errorText("rate")
            code == 402 -> errorText("credits")
            code == 503 -> errorText("busy")
            code == -2 -> errorText("timeout")      // a timeout is not "no internet"
            code == -1 -> errorText("network")
            else -> errorText(null)
        }
    }

    /** True when [t] is one of our own error lines (so the tools-free second try knows the first one failed). */
    private fun isFail(t: String): Boolean = listOf("sign_in", "credits", "rate", "busy", "key", "server_key", "network", "timeout").any { errorText(it) == t } || errorText(null) == t

    /** v4.145: "Web search: On" means "search when it helps". Tools (and the extra credits they cost) only go with a question that needs the web. */
    private val NEEDS_WEB = Regex("(?i)(https?://|www\\.|\\.(com|org|net|in|io|ai)\\b|\\b(search|google|latest|news|today|tonight|yesterday|tomorrow|now|current|currently|price|cost|weather|score|live|trending|release|released|version|update|vs|review|stock|rate)\\b|\\b20[2-9][0-9]\\b|\\b(aaj|kal|abhi|taaza|khabar|bhav|mausam)\\b|आज|कल|अभी|ताज़ा|ताजा|खबर|भाव|मौसम|कीमत)")
    fun needsWeb(q: String): Boolean = NEEDS_WEB.containsMatchIn(q)

    private fun sysFor(mode: String, web: Boolean): String =
        "You are ${Ai.NAME}, the learning partner inside LearnVault. Answer like a smart, patient friend: clear, correct, complete. " + Ai.FRIEND_TONE +
            (if (web) "You can search the web and open pages. Search whenever the question is about anything recent, a price, a score, a person, a product, a version, a law or any fact you are not sure of, and when the learner gives a link, read it. Say what you found and where it comes from. " else "You cannot browse the web in this chat; say so if the answer needs live information. ") +
            "Write in simple markdown: short paragraphs, **bold** for key words, lists for steps. For a simple question answer directly; for 'samjhao' or a detailed question explain every main part with an example and end with one useful takeaway. " +
            "Never invent facts, numbers, dates, quotes or links. When files or photos are attached, look at them closely first. " +
            "Teach ethical hacking and security fully but do not help attack someone else's system or write malware. " +
            "Answer in the same language and script the learner used in their latest message (any language). ${Ai.modeHint(mode)}"

    private fun userFor(goal: String, history: String, memory: String, question: String): String =
        "Learner's goal: " + (if (goal.isBlank()) "general learning" else goal) +
            (if (history.isBlank()) "" else "\n\nEarlier in this chat:\n" + history.take(6000)) +
            (if (memory.isBlank()) "" else "\n\n" + memory.take(3200)) +
            "\n\nMessage: " + question.take(if (question.contains("[Attached")) 64000 else 4000)

    private fun bodyFor(m: String, sys: String, user: String, files: List<Pair<String, String>>?, web: Boolean, deep: Boolean): JSONObject {
        val parts = JSONArray()
        if (files != null) for ((mime, b64) in files) parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", mime).put("data", b64)))
        parts.put(JSONObject().put("text", user))
        val gen = JSONObject().put("maxOutputTokens", 12000)
        gen.put("thinkingConfig", if (m.startsWith("gemini-3"))
            JSONObject().put("thinkingLevel", if (deep) "high" else "low").put("includeThoughts", true)
        else JSONObject().put("thinkingBudget", if (deep) 6000 else 800).put("includeThoughts", true))
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", gen)
        if (web) body.put("tools", JSONArray().put(JSONObject().put("googleSearch", JSONObject())).put(JSONObject().put("urlContext", JSONObject())))
        return body
    }

    private fun think(
        ctx: Context, key: String, goal: String, mode: String, question: String, history: String, memory: String,
        files: List<Pair<String, String>>?, web: Boolean, deep: Boolean
    ): String {
        val sys = sysFor(mode, web)
        val user = userFor(goal, history, memory, question)
        var last = "The answer could not be made right now. Try once more."
        for (m in Ai.CHAIN) {
            val body = bodyFor(m, sys, user, files, web, deep)
            val (code, text) = try { Ai.rawGemini(m, key, body.toString(), if (deep || web || !files.isNullOrEmpty()) 150000 else 60000) } catch (e: Exception) { -1 to "" }
            if (code == 401 || code == 403) return failText(code, text)
            if (code == 404 || code == 503 || code == 500 || code == 429 || code == 402) { last = failText(code, text); continue }
            if (code != 200) { last = failText(code, text); if (code == -1) break else continue }
            val out = try { parse(text) } catch (e: Exception) { null }
            if (out != null) return out
        }
        return last
    }

    // ---------------------------------------------------------------------------------------------------------------
    // v4.142: real streaming. Every piece of the answer is shown as it arrives: the thought, each search, each opened page, the words.
    // ---------------------------------------------------------------------------------------------------------------

    /** What the chat page draws while the answer is being made. [steps] feeds the steps card, [label] is the one line next to the dot (empty once words flow). */
    class Progress(val steps: List<String>, val answer: String, val label: String)

    /** [complete] false = the stream broke after some words: [text] holds what came, ending with the ":::retry" line (the page draws the "Try again" button). */
    class Result(val text: String, val complete: Boolean, val failed: Boolean = false)

    /** Like [respond], but [onProgress] is called (about every 90 ms, on the worker thread) while the answer grows. Pictures are not streamed. */
    fun respondStream(
        ctx: Context, key: String, goal: String, mode: String, question: String, history: String, memory: String,
        files: List<Pair<String, String>>?, web: Boolean, think: Boolean, picture: Boolean, isPro: Boolean,
        onProgress: (Progress) -> Unit
    ): Result {
        if (picture) return Result(respond(ctx, key, goal, mode, question, history, memory, files, web, think, picture, isPro), true)
        fun run(w: Boolean): Result {
            val streamed = try { thinkStream(key, goal, mode, question, history, memory, files, w, think, onProgress) } catch (e: Exception) { null }
            // null = streaming was not possible or gave nothing at all: the old way (one generateContent call) is the backup
            if (streamed != null) return streamed
            val t = think(ctx, key, goal, mode, question, history, memory, files, w, think)
            return Result(t, true, isFail(t))
        }
        val useWeb = web && needsWeb(question)
        val first = run(useWeb)
        // a call with tools can fail where a plain call works (tools only go to some models): the same question once more without tools
        if (useWeb && first.failed) {
            onProgress(Progress(emptyList(), "", "Trying another way…"))
            val second = run(false)
            if (!second.failed) return second
            return second
        }
        return first
    }

    private fun clean(t: String): String = t.replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1").replace(Regex("\\s+"), " ").trim()

    /** A short glimpse of the thought: its latest bold heading (Gemini writes thought summaries like "**Checking the sources**"), else the last words. */
    private fun glimpse(thought: String): String {
        val h = Regex("\\*\\*([^*]{3,80})\\*\\*").findAll(thought).lastOrNull()?.groupValues?.get(1)?.trim()
        if (!h.isNullOrBlank()) return h
        val c = clean(thought)
        return if (c.length <= 90) c else "…" + c.takeLast(90).trim()
    }

    private fun stepLines(thought: String, queries: List<String>, urls: List<String>): List<String> {
        val steps = ArrayList<String>()
        val th = clean(thought)
        if (th.isNotEmpty()) steps.add("Thought: " + th.take(520))
        for (q in queries.take(5)) steps.add("Searched the web: " + q.replace("\n", " "))
        for (u in urls.take(4)) steps.add("Opened: " + host(u))
        return steps
    }

    /** Streams from the first model that works. Null = fall back to the normal call. */
    private fun thinkStream(
        key: String, goal: String, mode: String, question: String, history: String, memory: String,
        files: List<Pair<String, String>>?, web: Boolean, deep: Boolean, onProgress: (Progress) -> Unit
    ): Result? {
        val sys = sysFor(mode, web)
        val user = userFor(goal, history, memory, question)
        var serverFail: Result? = null    // the last real answer of the server (limit, busy ...), shown if no model could stream
        for (m in Ai.CHAIN) {
            val body = bodyFor(m, sys, user, files, web, deep)
            val thought = StringBuilder(); val answer = StringBuilder()
            val queries = LinkedHashSet<String>(); val urls = LinkedHashSet<String>()
            val sources = LinkedHashMap<String, String>()
            var label = ""
            var lastEmit = 0L
            fun emit(force: Boolean) {
                val now = System.currentTimeMillis()
                if (!force && now - lastEmit < 90) return    // one update about every 90 ms: the chat page does not recompose per word
                lastEmit = now
                onProgress(Progress(stepLines(thought.toString(), queries.toList(), urls.toList()), answer.toString(), if (answer.isNotEmpty()) "" else label))
            }
            val outcome = try {
                Ai.rawGeminiStream(m, key, body.toString(), if (deep || web || !files.isNullOrEmpty()) 150000 else 60000) { raw ->
                    val j = try { JSONObject(raw) } catch (e: Exception) { return@rawGeminiStream }   // a broken piece is skipped
                    val cand = j.optJSONArray("candidates")?.optJSONObject(0)
                    if (cand != null) {
                        var stepEvent = false
                        val parts = cand.optJSONObject("content")?.optJSONArray("parts")
                        if (parts != null) for (i in 0 until parts.length()) {
                            val p = parts.getJSONObject(i)
                            val t = p.optString("text")
                            if (t.isEmpty()) continue
                            if (p.optBoolean("thought")) { thought.append(t).append('\n'); if (answer.isEmpty()) label = "Thinking: " + glimpse(thought.toString()) }
                            else answer.append(t)
                        }
                        val gm = cand.optJSONObject("groundingMetadata")
                        val q = gm?.optJSONArray("webSearchQueries")
                        if (q != null) for (i in 0 until q.length()) {
                            val s1 = q.optString(i)
                            if (s1.isNotBlank() && queries.add(s1)) { stepEvent = true; if (answer.isEmpty()) label = "Searched the web: " + s1 }
                        }
                        val um = cand.optJSONObject("urlContextMetadata")?.optJSONArray("urlMetadata")
                        if (um != null) for (i in 0 until um.length()) {
                            val u = um.optJSONObject(i)?.optString("retrievedUrl").orEmpty()
                            if (u.isNotBlank() && urls.add(u)) { stepEvent = true; if (answer.isEmpty()) label = "Opened: " + host(u) }
                        }
                        val ch = gm?.optJSONArray("groundingChunks")
                        if (ch != null) for (i in 0 until ch.length()) {
                            val w = ch.optJSONObject(i)?.optJSONObject("web") ?: continue
                            val uri = w.optString("uri"); if (uri.isBlank() || !uri.startsWith("https://")) continue
                            if (sources.size < 6 && !sources.containsKey(uri)) sources[uri] = w.optString("title").replace("|", " ").replace("\n", " ").take(60).ifBlank { host(uri) }
                        }
                        emit(stepEvent)    // a new search / opened page is shown at once, words are throttled
                    }
                }
            } catch (e: java.io.IOException) { -2 to "" } catch (e: Exception) { -1 to "" }
            val (code, text) = outcome
            val got = answer.toString().trim()
            fun finalText(): String {
                val steps = stepLines(thought.toString(), queries.toList(), urls.toList())
                val sb = StringBuilder()
                if (steps.isNotEmpty()) sb.append(":::steps\n").append(steps.joinToString("\n") { it.replace("\n", " ") }).append("\n:::\n")
                sb.append(got)
                if (sources.isNotEmpty()) sb.append("\n\n:::src\n").append(sources.entries.joinToString("\n") { it.value + "|" + it.key }).append("\n:::")
                return sb.toString()
            }
            if (code == 200) {
                if (got.isEmpty()) continue            // an empty stream: try the next model, then the normal call
                emit(true)
                return Result(finalText(), true)
            }
            if (got.isNotEmpty()) {                    // the stream broke after words came: keep them and offer "Try again"
                emit(true)
                return Result(finalText() + "\n\n:::retry", false)
            }
            if (code == 401 || code == 403) return Result(failText(code, text), true, true)
            if (code == 501 || code == 400) return null                       // the server cannot stream this: the normal call is used
            if (code == -1 || code == -2) break                               // network trouble before any word: the normal call gets its turn
            serverFail = Result(failText(code, text), true, true)                   // 404 / 429 / 5xx: the next model
        }
        // nothing came from any model: a real server answer (limit, busy) is shown as it is; null = the normal call is tried
        return serverFail
    }

    private fun parse(text: String): String? {
        val cand = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0) ?: return null
        val parts = cand.optJSONObject("content")?.optJSONArray("parts") ?: return null
        val answer = StringBuilder(); val thought = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            val t = p.optString("text")
            if (t.isEmpty()) continue
            if (p.optBoolean("thought")) thought.append(t).append('\n') else answer.append(t)
        }
        val a = answer.toString().trim()
        if (a.isEmpty()) return null
        val steps = ArrayList<String>()
        val th = thought.toString().replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1").replace(Regex("\\s+"), " ").trim()
        if (th.isNotEmpty()) steps.add("Thought: " + th.take(520))
        val gm = cand.optJSONObject("groundingMetadata")
        val q = gm?.optJSONArray("webSearchQueries")
        if (q != null) for (i in 0 until minOf(q.length(), 5)) steps.add("Searched the web: " + q.optString(i))
        val um = cand.optJSONObject("urlContextMetadata")?.optJSONArray("urlMetadata")
        if (um != null) for (i in 0 until minOf(um.length(), 4)) {
            val u = um.optJSONObject(i)?.optString("retrievedUrl").orEmpty()
            if (u.isNotBlank()) steps.add("Opened: " + host(u))
        }
        val src = ArrayList<String>()
        val ch = gm?.optJSONArray("groundingChunks")
        if (ch != null) for (i in 0 until minOf(ch.length(), 6)) {
            val w = ch.optJSONObject(i)?.optJSONObject("web") ?: continue
            val uri = w.optString("uri"); if (uri.isBlank() || !uri.startsWith("https://")) continue
            val title = w.optString("title").replace("|", " ").replace("\n", " ").take(60).ifBlank { host(uri) }
            src.add("$title|$uri")
        }
        val sb = StringBuilder()
        if (steps.isNotEmpty()) sb.append(":::steps\n").append(steps.joinToString("\n") { it.replace("\n", " ") }).append("\n:::\n")
        sb.append(a)
        if (src.isNotEmpty()) sb.append("\n\n:::src\n").append(src.joinToString("\n")).append("\n:::")
        return sb.toString()
    }

    private fun host(u: String): String = try { android.net.Uri.parse(u).host.orEmpty().removePrefix("www.").ifBlank { u.take(40) } } catch (e: Exception) { u.take(40) }

    /** Pro: a new picture (or an edit of the attached one) from Gemini's image model. Saved in the app's private folder. */
    private fun draw(ctx: Context, key: String, prompt: String, files: List<Pair<String, String>>?): String {
        val parts = JSONArray()
        if (files != null) for ((mime, b64) in files) if (mime.startsWith("image/")) parts.put(JSONObject().put("inlineData", JSONObject().put("mimeType", mime).put("data", b64)))
        parts.put(JSONObject().put("text", prompt.take(2000)))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("responseModalities", JSONArray().put("TEXT").put("IMAGE")))
        val (code, text) = try { Ai.rawGemini(IMAGE_MODEL, key, body.toString(), 150000) } catch (e: Exception) { -1 to "" }
        if (code != 200) return if (code == 402 || code == 429) "The picture allowance for today is over. Try again later." else failText(code, text)
        return try {
            val ps = JSONObject(text).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder(); var cap = ""
            if (ps != null) for (i in 0 until ps.length()) {
                val p = ps.getJSONObject(i)
                val d = p.optJSONObject("inlineData") ?: p.optJSONObject("inline_data")
                if (d != null && d.optString("data").isNotEmpty()) {
                    val bytes = Base64.decode(d.optString("data"), Base64.DEFAULT)
                    val ext = if (d.optString("mimeType", d.optString("mime_type")).contains("jpeg")) "jpg" else "png"
                    val dir = File(ctx.filesDir, "lv_chat_img"); dir.mkdirs()
                    val f = File(dir, "img_" + System.currentTimeMillis() + "_" + i + "." + ext)
                    f.writeBytes(bytes)
                    sb.append("![picture](lv:").append(f.name).append(")\n\n")
                } else if (p.optString("text").isNotBlank()) cap += p.optString("text")
            }
            if (sb.isEmpty()) "The picture could not be made. Try describing it a little differently." else sb.toString() + cap.trim()
        } catch (e: Exception) { "The picture could not be made. Try once more." }
    }
}
