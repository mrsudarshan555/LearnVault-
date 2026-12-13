package app.learnvault.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import app.learnvault.Shots
import app.learnvault.Store
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backup now / Restore, same file format as the old app ({app:"learnvault", v:1, at, page:{...}, items, settings, shots}),
 * so a backup made by the old HTML app can be restored here and the other way round. The Gemini key is never written.
 * Restore ADDS what is missing (notes by id, quiz sets with more practice, answers, chats, items, small pictures); it never deletes.
 */
object Backup {
    private const val MAX_BYTES = 20L * 1024 * 1024
    private const val MAX_ITEMS = 5000
    private const val MAX_SHOTS = 250
    private const val MAX_SHOT_BYTES = 2L * 1024 * 1024

    /** Writes the file and opens the share sheet. Returns false when it failed. */
    fun backupNow(ctx: Context): Boolean {
        val app = ctx.applicationContext
        return try {
            val st = Repo.state.value
            val store = Store(app)
            val o = JSONObject().put("app", "learnvault").put("v", 1).put("at", System.currentTimeMillis())
            val page = JSONObject()
            page.put("chats", Chats.rawJson(app))
            page.put("notes", st.notes); page.put("q", st.q)
            val ql = JSONArray(); for (e in st.qlog) ql.put(JSONArray().put(e.t.toLong()).put(e.ok)); page.put("qlog", ql)
            page.put("prof", st.prof); page.put("cfg", st.cfg); page.put("goal", st.goal); page.put("acc", st.acc); page.put("plan", st.plan); page.put("prem", st.prem)
            o.put("page", page); o.put("items", store.all())
            o.put("settings", JSONObject().put("goal", store.goal).put("lang", store.lang).put("mode", store.mode).put("voice", store.voice).put("rtime", store.rtime))
            val sh = JSONObject()
            Shots.dir(app).listFiles()?.forEach { f -> if (f.length() < 60000 && sh.length() < 400) sh.put(f.nameWithoutExtension, android.util.Base64.encodeToString(f.readBytes(), android.util.Base64.NO_WRAP)) }
            o.put("shots", sh)
            val dir = File(app.cacheDir, "exports").apply { mkdirs() }
            val f = File(dir, "LearnVault-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".json")
            f.writeText(o.toString())
            val uri = FileProvider.getUriForFile(app, app.packageName + ".files", f)
            val send = Intent(Intent.ACTION_SEND).apply { type = "application/json"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            app.startActivity(Intent.createChooser(send, "LearnVault").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Throwable) { false }
    }

    /** Returns a message for the toast. Blocking: call from a background thread. */
    fun restore(ctx: Context, uri: Uri): String {
        val app = ctx.applicationContext
        return try {
            val txt = app.contentResolver.openInputStream(uri)!!.use { ins ->
                val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var total = 0L
                while (true) { val n = ins.read(buf); if (n < 0) break; total += n; if (total > MAX_BYTES) throw java.io.IOException("too big"); out.write(buf, 0, n) }
                out.toString("UTF-8")
            }
            val o = JSONObject(txt)
            if (o.optString("app") != "learnvault") return "This file is not a LearnVault backup"
            val store = Store(app)
            // counted items
            val have = HashSet<String>(); val cur = store.all()
            for (i in 0 until cur.length()) have.add(cur.getJSONObject(i).optString("id"))
            val items = o.optJSONArray("items") ?: JSONArray()
            if (items.length() > MAX_ITEMS) return "This backup has too many items"
            var added = 0
            for (i in 0 until items.length()) { val x = items.getJSONObject(i); if (x.optString("id") !in have) { cur.put(x); added++ } }
            if (added > 0) store.replaceAll(cur)
            // small pictures
            val sh = o.optJSONObject("shots")
            if (sh != null && sh.length() <= MAX_SHOTS) {
                val d = Shots.dir(app); val ks = sh.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    if (!k.matches(Regex("[A-Za-z0-9_-]{1,64}"))) continue
                    val b64 = sh.optString(k, "")
                    if (b64.length.toLong() > MAX_SHOT_BYTES * 4 / 3 + 8) continue
                    val f = File(d, "$k.jpg")
                    if (!f.exists()) try { f.writeBytes(android.util.Base64.decode(b64, android.util.Base64.DEFAULT)) } catch (e: Exception) { }
                }
            }
            val st = o.optJSONObject("settings")
            if (st != null) {
                if (store.goal.isBlank()) store.goal = st.optString("goal")
                if (store.lang == "Auto") store.lang = st.optString("lang", "Auto")
                store.mode = st.optString("mode", store.mode); store.voice = st.optString("voice", store.voice)
            }
            // the page part: same rules as the old lvRestore()
            val d = o.optJSONObject("page") ?: JSONObject()
            Chats.mergeRaw(app, d.optJSONArray("chats"))
            Repo.update { s0 ->
                val notes = JSONArray(s0.notes.toString())
                val ids = HashSet<String>(); for (i in 0 until notes.length()) notes.optJSONObject(i)?.let { ids.add(it.optString("id")) }
                d.optJSONArray("notes")?.let { a -> for (i in 0 until a.length()) { val n = a.optJSONObject(i) ?: continue; if (n.optString("id") !in ids) notes.put(n) } }
                val q = JSONObject(s0.q.toString())
                d.optJSONObject("q")?.let { dq ->
                    val ks = dq.keys()
                    while (ks.hasNext()) {
                        val id = ks.next(); val oo = dq.optJSONObject(id) ?: continue
                        val c0 = q.optJSONObject(id)
                        fun total(x: JSONObject?): Int { var t = 0; val a = x?.optJSONArray("qs"); if (a != null) for (i in 0 until a.length()) t += a.optJSONObject(i)?.optInt("n") ?: 0; return t }
                        if (c0 == null || total(oo) > total(c0)) q.put(id, oo)
                    }
                }
                val seen = HashSet<String>(); for (e in s0.qlog) seen.add(e.t.toLong().toString() + "," + e.ok)
                val log = ArrayList(s0.qlog)
                d.optJSONArray("qlog")?.let { a -> for (i in 0 until a.length()) { val e = a.optJSONArray(i) ?: continue; val k = e.optLong(0).toString() + "," + e.optInt(1); if (seen.add(k)) log.add(Srs.QLogEntry(e.optLong(0).toDouble(), e.optInt(1))) } }
                log.sortBy { it.t }
                val trimmed = if (log.size > 400) log.subList(log.size - 400, log.size).toList() else log.toList()
                val goal = if (s0.goal.isBlank()) d.optString("goal") else s0.goal
                val prof = if (s0.profString("name").isBlank()) { val p = JSONObject(d.optJSONObject("prof")?.toString() ?: "{}"); val k = s0.prof.keys(); while (k.hasNext()) { val kk = k.next(); if (s0.prof.optString(kk).isNotEmpty()) p.put(kk, s0.prof.get(kk)) }; p } else s0.prof
                val cfg = JSONObject(d.optJSONObject("cfg")?.toString() ?: "{}"); run { val k = s0.cfg.keys(); while (k.hasNext()) { val kk = k.next(); cfg.put(kk, s0.cfg.get(kk)) } }
                s0.copy(ob = true, goal = goal, notes = notes, q = q, qlog = trimmed, prof = prof, cfg = cfg)
            }
            "Backup restored" + (if (added > 0) ": $added saved item" + (if (added == 1) "" else "s") + " added" else "")
        } catch (e: Throwable) { "This file is not a LearnVault backup" }
    }
}
