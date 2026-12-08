package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * The two connectors that really work: YouTube (search + read a video) and Claude (a second AI the learner connects with their own Anthropic key).
 * They run here in Kotlin, so the floating Saathi can use them without opening the app page.
 * The Claude key stays only in this phone's private preferences and is sent only to api.anthropic.com.
 */
object Connectors {
    private const val UA = "Mozilla/5.0 (Linux; Android 9) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
    private const val CLAUDE_MODEL = "claude-sonnet-5-5"
    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    fun claudeKey(c: Context): String = sp(c).getString("claude_key", "") ?: ""
    fun setClaudeKey(c: Context, k: String) { sp(c).edit().putString("claude_key", k.trim().take(300)).apply() }
    fun claudeConnected(c: Context): Boolean = claudeKey(c).isNotBlank()

    /** The tools sent to the live talk: Claude's tool only appears once the learner connected Claude. */
    fun tools(c: Context): JSONArray {
        val all = Ai.liveTools()
        if (claudeConnected(c)) return all
        val out = JSONArray()
        for (i in 0 until all.length()) { val t = all.getJSONObject(i); if (t.optString("name") != "ask_claude") out.put(t) }
        return out
    }

    fun handles(name: String) = name == "youtube_search" || name == "youtube_video" || name == "ask_claude"

    /** Runs one connector tool. Always returns a JSON answer (with ok=false and a real reason on failure). Call on a background thread. */
    fun run(c: Context, name: String, args: JSONObject): JSONObject = try {
        when (name) {
            "youtube_search" -> youtubeSearch(args.optString("query"))
            "youtube_video" -> youtubeVideo(args.optString("url"))
            "ask_claude" -> askClaude(c, args.optString("question"))
            else -> JSONObject().put("ok", false).put("error", "unknown tool")
        }
    } catch (e: Throwable) { JSONObject().put("ok", false).put("error", (e.message ?: "failed").take(120)) }

    private fun get(url: String, ms: Int = 20000, max: Int = 1_500_000): Pair<Int, String> {
        val u = URL(url)
        require(u.protocol == "https" && (u.host == "www.youtube.com" || u.host == "youtube.com" || u.host == "m.youtube.com" || u.host == "youtu.be")) { "only YouTube links" }
        val h = u.openConnection() as HttpURLConnection
        h.connectTimeout = ms; h.readTimeout = ms
        h.setRequestProperty("User-Agent", UA)
        h.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        h.setRequestProperty("Cookie", "CONSENT=YES+1; SOCS=CAI")
        return try {
            val code = h.responseCode
            val ins = if (code in 200..299) h.inputStream else h.errorStream
            val buf = java.io.ByteArrayOutputStream()
            if (ins != null) { val b = ByteArray(8192); var n: Int; while (ins.read(b).also { n = it } > 0 && buf.size() < max) buf.write(b, 0, n) }
            code to buf.toString("UTF-8")
        } finally { h.disconnect() }
    }

    private fun jstr(raw: String): String = try { JSONObject("{\"a\":\"$raw\"}").optString("a") } catch (e: Exception) { raw }

    fun youtubeSearch(q: String): JSONObject {
        if (q.isBlank()) return JSONObject().put("ok", false).put("error", "empty query")
        val (code, html) = get("https://www.youtube.com/results?search_query=" + URLEncoder.encode(q.take(120), "UTF-8"))
        if (code != 200) return JSONObject().put("ok", false).put("error", "YouTube answered $code")
        val out = JSONArray(); val seen = HashSet<String>()
        for (m in Regex("\"videoRenderer\":\\{\"videoId\":\"([A-Za-z0-9_-]{11})\"").findAll(html)) {
            val id = m.groupValues[1]
            if (!seen.add(id)) continue
            val tail = html.substring(m.range.last, minOf(html.length, m.range.last + 2500))
            val title = Regex("\"title\":\\{\"runs\":\\[\\{\"text\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(tail)?.groupValues?.get(1)?.let { jstr(it) } ?: continue
            val chan = Regex("\"(?:ownerText|longBylineText)\":\\{\"runs\":\\[\\{\"text\":\"((?:[^\"\\\\]|\\\\.)*)\"").find(tail)?.groupValues?.get(1)?.let { jstr(it) } ?: ""
            val len = Regex("\"lengthText\":\\{[^}]*?\"simpleText\":\"([^\"]+)\"").find(tail)?.groupValues?.get(1) ?: ""
            out.put(JSONObject().put("title", title).put("channel", chan).put("length", len).put("url", "https://www.youtube.com/watch?v=$id"))
            if (out.length() >= 6) break
        }
        return if (out.length() == 0) JSONObject().put("ok", false).put("error", "no videos found") else JSONObject().put("ok", true).put("results", out)
    }

    fun youtubeVideo(url: String): JSONObject {
        val link = Ai.ytWatchUrl(url) ?: return JSONObject().put("ok", false).put("error", "not a YouTube link")
        val info = Ai.youtubeInfo(link)
        val tx = Ai.youtubeText(link)
        if (info == null && tx == null) return JSONObject().put("ok", false).put("error", "could not read that video")
        val o = JSONObject().put("ok", true).put("url", link)
        if (info != null) o.put("title", info.first).put("channel", info.second)
        if (tx != null) o.put("kind", tx.first).put("text", tx.second.take(9000))
        else o.put("note", "no captions were found; only the title is known")
        return o
    }

    /** Sends one question to Claude. Returns {ok, answer} or {ok:false, error}. */
    fun askClaude(c: Context, question: String, system: String = "You are Claude, answering a question for a learner inside the LearnVault app. Be correct, clear and complete, in the language of the question."): JSONObject {
        val key = claudeKey(c)
        if (key.isBlank()) return JSONObject().put("ok", false).put("error", "Claude is not connected. Ask the learner to add the Claude key in Settings > Connectors.")
        if (question.isBlank()) return JSONObject().put("ok", false).put("error", "empty question")
        val body = JSONObject().put("model", CLAUDE_MODEL).put("max_tokens", 1500).put("system", system)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", question.take(12000)))).toString()
        val h = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        h.requestMethod = "POST"; h.connectTimeout = 20000; h.readTimeout = 90000; h.doOutput = true
        h.setRequestProperty("x-api-key", key); h.setRequestProperty("anthropic-version", "2023-06-01"); h.setRequestProperty("content-type", "application/json")
        return try {
            h.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = h.responseCode
            val txt = (if (code in 200..299) h.inputStream else h.errorStream)?.bufferedReader()?.use { it.readText().take(400_000) } ?: ""
            if (code == 401 || code == 403) JSONObject().put("ok", false).put("error", "Claude key was refused. Add it again in Settings > Connectors.")
            else if (code == 429) JSONObject().put("ok", false).put("error", "Claude is busy or the key has no credit left")
            else if (code !in 200..299) JSONObject().put("ok", false).put("error", "Claude answered $code")
            else {
                val parts = JSONObject(txt).optJSONArray("content") ?: JSONArray()
                val sb = StringBuilder()
                for (i in 0 until parts.length()) sb.append(parts.getJSONObject(i).optString("text"))
                JSONObject().put("ok", true).put("answer", sb.toString().take(6000))
            }
        } catch (e: Exception) { JSONObject().put("ok", false).put("error", "no internet or Claude did not answer") } finally { h.disconnect() }
    }

    /** "Connect" button: checks the key with one tiny request. Returns "ok" or a short reason. */
    fun checkClaude(c: Context, key: String): String {
        val old = claudeKey(c)
        setClaudeKey(c, key)
        val r = askClaude(c, "Reply with the single word: ok")
        return if (r.optBoolean("ok")) "ok" else { setClaudeKey(c, old); r.optString("error", "failed") }
    }
}
