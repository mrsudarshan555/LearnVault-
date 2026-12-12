package app.learnvault.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import app.learnvault.Ai
import app.learnvault.LinkParser
import app.learnvault.Store
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Add-a-link flow of the old page: peek/describe, count, then write the note.
 * Same rules: chat shares are refused, the same link is counted once per day, every
 * link in a pasted text gets its own item, and the note is written off the main thread.
 */
object LinkFlow {
    class Peek(
        val ok: Boolean,
        val err: String,
        val text: String,
        val url: String,
        val platform: String,
        val kind: Int,
        var title: String,
        var thumb: String,
        var channel: String,
        val dup: Boolean,
        val n: Int
    )

    class AddResult(val r: String, val id: String, val ids: List<String>, val n: Int, val dup: Int)

    private val inFlight = java.util.Collections.synchronizedSet(HashSet<String>())

    fun online(ctx: Context, store: Store): Boolean {
        if (store.wifiOnly && !wifi(ctx)) return false
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val n = cm.activeNetwork ?: return false
        val c = cm.getNetworkCapabilities(n) ?: return false
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun wifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val n = cm.activeNetwork ?: return false
        val c = cm.getNetworkCapabilities(n) ?: return false
        return c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun sampleSeen(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)
        if (sp.getBoolean("sample_seen", false)) return true
        return LegacyMigration.readLegacy(ctx)?.optString("lv_sample") == "1"
    }

    fun markSampleSeen(ctx: Context) {
        ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE).edit().putBoolean("sample_seen", true).apply()
    }

    fun trackSeen(ctx: Context): Boolean {
        val sp = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)
        if (sp.getBoolean("trk_seen", false)) return true
        return LegacyMigration.readLegacy(ctx)?.optString("lv_trk_seen") == "1"
    }

    fun markTrackSeen(ctx: Context) {
        ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE).edit().putBoolean("trk_seen", true).apply()
    }

    fun describe(ctx: Context, text: String): Peek {
        val store = Store(ctx)
        val all = LinkParser.parseAll(text)
        val p = all.firstOrNull()
            ?: return Peek(false, if (text.isBlank()) "empty" else "bad", text, "", "", 0, "", "", "", false, 0)
        return Peek(
            true, "", text, p.url, p.platform, p.kind, p.title, p.thumb, "",
            all.size == 1 && store.findToday(p.url) != null, all.size
        )
    }

    fun peekClipboard(ctx: Context): Peek = describe(ctx, clipboardText(ctx))

    fun clipboardText(ctx: Context): String {
        return try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    fun copy(ctx: Context, text: String) {
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("LearnVault", text))
        } catch (e: Exception) {
        }
    }

    fun add(ctx: Context, text: String, lang: String): AddResult {
        val all = LinkParser.parseAll(text)
        if (all.isEmpty()) {
            LinkParser.parse(text, null)?.let { return addParsed(ctx, it, lang) }
            return AddResult("bad", "", emptyList(), 0, 0)
        }
        if (all.size > 1) {
            val ids = ArrayList<String>()
            var dup = 0
            all.forEach { p ->
                val r = addParsed(ctx, p, lang)
                if (r.r == "ok") ids.add(r.id) else if (r.r == "dup") dup++
            }
            if (ids.isEmpty()) return AddResult("dup", "", emptyList(), 0, dup)
            return AddResult("ok", ids[0], ids, ids.size, dup)
        }
        return addParsed(ctx, all[0], lang)
    }

    private fun isChatShare(u: String): Boolean {
        val s = u.lowercase()
        return s.contains("claude.ai/share") || s.contains("chatgpt.com/share") ||
            s.contains("chat.openai.com/share") || s.contains("gemini.google.com/share") ||
            s.contains("g.co/gemini/share")
    }

    private fun addParsed(ctx: Context, p: LinkParser.Parsed, lang: String): AddResult {
        if (isChatShare(p.url)) return AddResult("chat", "", emptyList(), 0, 0)
        val store = Store(ctx)
        store.findToday(p.url)?.let { return AddResult("dup", it.optString("id"), emptyList(), 1, 0) }
        val now = System.currentTimeMillis()
        val id = "i" + now + "_" + UUID.randomUUID().toString().take(8)
        val o = JSONObject()
            .put("id", id).put("t", now).put("url", p.url)
            .put("platform", p.platform).put("kind", p.kind)
            .put("title", p.title).put("cls", 1)
        if (p.thumb.isNotBlank()) o.put("thumb", p.thumb)
        if (lang.isNotBlank()) o.put("olang", lang)
        if (!store.add(o)) return AddResult("dup", "", emptyList(), 0, 0)
        Thread {
            thumbFor(ctx, id)
            enrich(ctx, id)
        }.start()
        return AddResult("ok", id, listOf(id), 1, 0)
    }

    fun addSample(ctx: Context): String {
        val store = Store(ctx)
        if (store.key.isBlank()) return "nokey"
        if (!online(ctx, store)) return "wifi"
        val title = "Pomodoro: study in short bursts"
        val text = "The Pomodoro technique is a simple way to study without getting tired. You set a timer for 25 minutes and work on one task only. When the timer rings you take a 5 minute break. After four rounds you take a longer break of 15 to 30 minutes. It works because the brain focuses better when it knows a break is near. Phones should stay away during the 25 minutes. Write the task on paper before you start, so you do not waste time deciding. If a distraction comes, write it down and deal with it in the break. Many students use it for revision: one round for one chapter, then a quick recall from memory in the break. Track how many rounds you finish each day. Start with three rounds and slowly increase."
        val now = System.currentTimeMillis()
        val id = "i" + now + "_" + UUID.randomUUID().toString().take(8)
        val o = JSONObject().put("id", id).put("t", now).put("url", "").put("platform", "Text")
            .put("kind", 0).put("title", title).put("cls", 1).put("txt", text)
        if (!store.add(o)) return "dup"
        markSampleSeen(ctx)
        Thread { enrich(ctx, id) }.start()
        return "ok"
    }

    /** Real title / preview picture; works without an AI key. */
    fun thumbFor(ctx: Context, id: String) {
        val store = Store(ctx)
        val cur = store.get(id) ?: return
        val url = cur.str("url")
        val platform = cur.str("platform")
        if (url.isBlank()) return
        val f = JSONObject()
        val generic = cur.str("title").let { t ->
            t.isBlank() || t == platform || (t.startsWith("$platform ") && t.length <= platform.length + 7)
        }
        if (platform == "YouTube") {
            Ai.youtubeInfo(url)?.let { (t, c) ->
                if (t.isNotBlank()) f.put("title", t)
                if (c.isNotBlank()) f.put("channel", c)
            }
        } else {
            Ai.ogInfo(url)?.let { (img, t) ->
                if (cur.str("thumb").isBlank() && img.isNotBlank()) f.put("thumb", img)
                if (generic && t.isNotBlank()) f.put("title", t.take(120))
            }
        }
        if (f.length() > 0) store.update(id, f)
    }

    /** Write the note (the core of MainActivity.enrichNow, without tracker progress callbacks). */
    fun enrich(ctx: Context, id: String) {
        if (!inFlight.add(id)) return
        try {
            enrichNow(ctx, id)
        } catch (e: Throwable) {
            Store(ctx).update(id, JSONObject().put("aiErr", 1))
        } finally {
            inFlight.remove(id)
        }
    }

    private fun enrichNow(ctx: Context, id: String) {
        val store = Store(ctx)
        val cur = store.get(id) ?: return
        if (cur.int("ai") == 1 || cur.int("aiErr") == 1) return
        val key = store.key
        if (key.isBlank() || !online(ctx, store)) {
            store.update(id, JSONObject().put("aiErr", 1))
            return
        }
        var title = cur.str("title")
        var channel = cur.str("channel")
        val url = cur.str("url")
        val platform = cur.str("platform")
        val audio = cur.int("aud") == 1
        val lang = cur.str("olang").ifBlank { store.lang }
        val kind = listOf("video", "reel", "short")[cur.int("kind", 0).coerceIn(0, 2)]
        val recent = recentText(store, id)

        if (!audio && platform == "YouTube" && channel.isBlank()) {
            Ai.youtubeInfo(url)?.let { (t, c) ->
                if (t.isNotBlank()) title = t
                channel = c
                store.update(id, JSONObject().put("title", title).put("channel", channel))
            }
        }

        var src = "title"
        var extra = ""
        val result: Ai.Result
        if (audio) {
            extra = cur.str("tx")
            src = "transcript"
            result = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, extra, src, recent, store.mode)
        } else if (platform == "Text" || cur.str("txt").isNotBlank()) {
            extra = cur.str("txt")
            src = "text"
            result = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, extra, src, recent, store.mode)
        } else if (platform == "YouTube" && url.isNotBlank()) {
            val cap = try { Ai.youtubeText(url) } catch (e: Exception) { null }
            val watch = Ai.ytWatchUrl(url)
            if (cap != null && cap.first == "transcript") {
                src = "transcript"
                extra = cap.second
                result = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, extra, src, recent, store.mode)
            } else {
                result = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, "", "title", recent, store.mode, watch)
                if (result.data != null) src = "video"
                else {
                    Ai.youtubeText(url)?.let { (k, t) -> src = k; extra = t }
                    val second = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, extra, src, recent, store.mode)
                    return finish(ctx, id, second, src, extra)
                }
            }
        } else {
            if (url.isNotBlank() && platform !in listOf("Instagram", "Facebook", "TikTok", "Snapchat")) {
                Ai.pageText(url)?.let { t -> src = "article"; extra = t }
            }
            result = Ai.analyze(key, store.goal, lang, title, channel, platform, kind, extra, src, recent, store.mode)
        }
        finish(ctx, id, result, src, extra)
    }

    private fun finish(ctx: Context, id: String, r: Ai.Result, src: String, extra: String) {
        val store = Store(ctx)
        val d = r.data
        if (d == null || d.optString("summary").isBlank()) {
            store.update(id, JSONObject().put("aiErr", 1))
            return
        }
        val latest = store.get(id)
        val platform = latest?.str("platform") ?: ""
        val topic = d.optString("topic").take(40)
        val f = JSONObject().put("ai", 1).put("src", src).put("topic", topic)
            .put("summary", d.optString("summary").take(9000))
            .put("why", d.optString("why").take(200))
        val generic = latest?.str("title")?.let { t ->
            t.isBlank() || t == platform || (t.startsWith("$platform ") && t.length <= platform.length + 7)
        } ?: false
        val chosenLang = latest?.str("olang")?.let { it.isNotBlank() && it != "Auto" } ?: false
        if ((generic || chosenLang) && d.optString("title").isNotBlank()) {
            if (!generic && latest != null && latest.str("otitle").isBlank()) f.put("otitle", latest.str("title"))
            f.put("title", d.optString("title").take(100))
        }
        val haveTags = latest?.optJSONArray("tags")
        d.optJSONArray("tags")?.let { tg ->
            if (tg.length() > 0 && (haveTags == null || haveTags.length() == 0)) f.put("tags", tg)
        }
        d.optJSONArray("points")?.let { f.put("points", it) }
        d.optJSONArray("terms")?.let { f.put("terms", it) }
        d.optJSONArray("sections")?.let { f.put("sections", it) }
        d.optJSONArray("todo")?.let { f.put("todo", it) }
        if (d.optString("sh").isNotBlank()) f.put("sh", d.optString("sh").take(40))
        if (d.optString("th").isNotBlank()) f.put("th", d.optString("th").take(40))
        if (latest != null && latest.int("manual") != 1) f.put("cls", d.optInt("cls", 1).coerceIn(0, 2))
        if (d.optBoolean("junk", false)) f.put("nopdf", 1).put("junk", 1)
        if (latest != null && latest.str("folder").isBlank()) f.put("folder", topic)
        if (src == "transcript" && extra.length >= 20 && (latest == null || latest.str("tx").isBlank())) {
            f.put("tx", extra.take(24000))
        }
        store.update(id, f)
    }

    private fun recentText(store: Store, except: String): String {
        val a = store.all()
        val out = ArrayList<String>()
        for (i in a.length() - 1 downTo 0) {
            if (out.size >= 4) break
            val x = a.optJSONObject(i) ?: continue
            if (x.str("id") == except) continue
            val title = x.str("title")
            if (title.isBlank()) continue
            out.add("- " + title + (x.str("topic").takeIf { it.isNotBlank() }?.let { " (" + it + ")" } ?: ""))
        }
        return out.joinToString("\n")
    }

    /** A JSONArray of ids (helper for the multi-link result). */
    fun idsJson(ids: List<String>): JSONArray {
        val a = JSONArray()
        ids.forEach { a.put(it) }
        return a
    }
}
