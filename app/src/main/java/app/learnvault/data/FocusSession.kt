package app.learnvault.data

import android.content.Context
import app.learnvault.FocusGuard
import org.json.JSONArray
import org.json.JSONObject

/**
 * The running focus session from the page (timer / stopwatch / pomodoro) and the settings shown in the Focus screen.
 * The session is plain JSON in SharedPreferences, so it survives process death and the widget / notification can read it.
 */
object FocusSession {
    private const val CFG = "focus_cfg"
    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    fun defaults(): JSONObject = JSONObject()
        .put("mode", "timer").put("focus", 35).put("brk", 4).put("sbk", 1).put("bd", 5)
        .put("pf", 25).put("pb", 5).put("pr", 4).put("ms", 25).put("label", "")
        .put("study", false).put("allow", JSONArray()).put("strict", false)
        .put("yt", false).put("ytlist", false).put("weblist", false).put("social", false)
        .put("fc", true).put("yhome", false).put("multi", false).put("adult", false)
        .put("noise", false).put("notif", false).put("home", false).put("qs", false)
        .put("awake", true).put("vib", true)

    fun cfg(ctx: Context): JSONObject {
        val d = defaults()
        val raw = try { sp(ctx).getString(CFG, "{}") } catch (e: Throwable) { "{}" }
        val o = try { JSONObject(raw ?: "{}") } catch (e: Throwable) { JSONObject() }
        val it = o.keys()
        while (it.hasNext()) { val k = it.next(); d.put(k, o.get(k)) }
        if (d.optJSONArray("allow") == null) d.put("allow", JSONArray())
        return d
    }

    fun saveCfg(ctx: Context, o: JSONObject) {
        sp(ctx).edit().putString(CFG, o.toString()).apply()
    }

    fun put(ctx: Context, key: String, value: Any) {
        val o = cfg(ctx)
        o.put(key, value)
        saveCfg(ctx, o)
    }

    fun phases(c: JSONObject): JSONArray {
        val a = JSONArray()
        if (c.optString("mode") == "pomodoro") {
            val rounds = c.optInt("pr", 4).coerceIn(1, 12)
            for (i in 0 until rounds) {
                a.put(JSONArray().put("f").put(c.optInt("pf", 25).coerceIn(1, 120) * 60_000L))
                if (i < rounds - 1) a.put(JSONArray().put("b").put(c.optInt("pb", 5).coerceIn(1, 60) * 60_000L))
            }
        } else {
            val focus = c.optInt("focus", 25).coerceIn(1, 720)
            val breaks = c.optInt("brk", 1).coerceIn(0, 12)
            val n = minOf(breaks, maxOf(0, focus / 5 - 1))
            val block = Math.round(focus * 60_000.0 / (n + 1))
            for (i in 0..n) {
                a.put(JSONArray().put("f").put(block))
                if (i < n) a.put(JSONArray().put("b").put(c.optInt("bd", 5).coerceIn(1, 20) * 60_000L))
            }
        }
        return a
    }

    fun studyOn(c: JSONObject): Boolean = c.optBoolean("study") && c.optJSONArray("allow")!!.length() > 0

    fun rules(c: JSONObject, until: Long): JSONObject {
        val study = studyOn(c)
        val allow = JSONArray()
        if (study) {
            val a = c.optJSONArray("allow")!!
            for (i in 0 until minOf(a.length(), 40)) allow.put(a.optString(i))
        }
        return JSONObject()
            .put("strict", c.optBoolean("strict"))
            .put("yt", c.optBoolean("yt") || study)
            .put("ytlist", c.optBoolean("ytlist"))
            .put("weblist", c.optBoolean("weblist"))
            .put("social", c.optBoolean("social"))
            .put("fc", c.optBoolean("fc", true))
            .put("yhome", c.optBoolean("yhome"))
            .put("multi", c.optBoolean("multi"))
            .put("adult", c.optBoolean("adult"))
            .put("uninst", false)
            .put("notif", c.optBoolean("notif"))
            .put("home", c.optBoolean("home"))
            .put("qs", c.optBoolean("qs"))
            .put("study", study)
            .put("allow", allow)
            .put("gbl", c.optJSONArray("gbl") ?: JSONArray()).put("gray", c.optBoolean("gray"))
            .put("gsa", c.optJSONArray("gsa") ?: JSONArray()).put("gsb", c.optJSONArray("gsb") ?: JSONArray())
            .put("until", until)
    }

    fun anyRule(c: JSONObject): Boolean =
        c.optBoolean("gray") || (c.optJSONArray("gbl")?.length() ?: 0) > 0 || (c.optJSONArray("gsa")?.length() ?: 0) > 0 || (c.optJSONArray("gsb")?.length() ?: 0) > 0 || c.optBoolean("yt") || studyOn(c) || c.optBoolean("ytlist") || c.optBoolean("weblist") ||
            c.optBoolean("social") || c.optBoolean("yhome") || c.optBoolean("multi") || c.optBoolean("adult") ||
            c.optBoolean("notif") || c.optBoolean("home") || c.optBoolean("qs") ||
            (c.optBoolean("strict") && c.optString("mode") != "stopwatch")

    fun start(ctx: Context): String? {
        val c = app.learnvault.AppGroups.apply(ctx, cfg(ctx))
        if (c.optString("mode") == "stopwatch") c.put("strict", false)
        val sw = c.optString("mode") == "stopwatch"
        val phases = if (sw) JSONArray() else phases(c)
        val now = System.currentTimeMillis()
        val run = if (sw) JSONObject()
            .put("m", "sw").put("ph", "f").put("acc", 0L).put("st", now)
            .put("bl", c.optInt("sbk", 1).coerceIn(0, 12)).put("end", 0L).put("pa", JSONObject.NULL)
            .put("done", false).put("added", false)
        else JSONObject()
            .put("m", c.optString("mode")).put("P", phases).put("i", 0)
            .put("end", now + phases.getJSONArray(0).getLong(1)).put("pa", JSONObject.NULL)
            .put("done", false).put("added", false)
        run.put("strict", c.optBoolean("strict")).put("vib", c.optBoolean("vib", true)).put("noise", c.optBoolean("noise"))
            .put("lb", c.optString("label", "").trim()).put("study", studyOn(c))
            .put("allow", if (studyOn(c)) c.optJSONArray("allow")!! else JSONArray())
            .put("gbl", c.optJSONArray("gbl") ?: JSONArray())
            .put("started", now)
        FocusStore.writeRun(ctx, run)
        if (anyRule(c) || app.learnvault.AppLock.chosen(ctx).isNotEmpty()) {      // the apps under "Blocked apps" are closed for the whole session, even with no other rule on
            val until = endAt(run, c)
            val err = FocusGuard.start(ctx, rules(c, until).toString())
            if (err != null) {
                FocusStore.writeRun(ctx, null)
                return err
            }
            run.put("guard", true)
            FocusStore.writeRun(ctx, run)
        }
        app.learnvault.FocusSfx.play(ctx, "start")
        app.learnvault.FocusService.start(ctx)      // the service keeps the session running with the app closed
        return null
    }

    private fun endAt(run: JSONObject, c: JSONObject): Long {
        if (run.optString("m") == "sw") return System.currentTimeMillis() + 12 * 3600_000L
        val now = System.currentTimeMillis()
        var t = now
        if (run.isNull("pa")) {
            val left = maxOf(0L, run.optLong("end", now) - now)
            t += left
        } else {
            t += run.optLong("pa", 0L)
        }
        val p = run.optJSONArray("P") ?: return t + 60_000L
        for (k in run.optInt("i", 0) + 1 until p.length()) t += p.getJSONArray(k).optLong(1)
        return t + 60_000L
    }

    fun state(ctx: Context): JSONObject {
        val run = FocusStore.readRun(ctx)
        if (run == null) return JSONObject().put("on", false)
        val c = cfg(ctx)
        tickRun(ctx, run, c)
        val saved = FocusStore.readRun(ctx)
        if (saved == null) return JSONObject().put("on", false)
        return view(saved, c)
    }

    fun view(run: JSONObject, c: JSONObject): JSONObject {
        val now = System.currentTimeMillis()
        val done = run.optBoolean("done")
        val paused = !run.isNull("pa")
        val sw = run.optString("m") == "sw"
        val focusMs = focusMs(run, now)
        var left = 0L
        var progress = 0f
        var label = ""
        var next = ""
        if (done) {
            label = "Session complete"
            next = "Well done. Take a moment, you earned it."
            progress = 1f
        } else if (sw) {
            if (run.optString("ph") == "f") {
                left = (focusMs % 60_000L)
                progress = left / 60_000f
                label = "Stopwatch"
                val bl = run.optInt("bl", 0)
                next = if (bl > 0) "$bl ${if (bl == 1) "break" else "breaks"} left" else "No breaks left"
            } else {
                left = maxOf(0L, if (paused) run.optLong("pa", 0L) else run.optLong("end", now) - now)
                progress = 1f - left / (c.optInt("bd", 5) * 60_000f).coerceAtLeast(1f)
                label = "Break"
                next = "Back to focus after this"
            }
        } else {
            left = maxOf(0L, if (paused) run.optLong("pa", 0L) else run.optLong("end", now) - now)
            val p = run.optJSONArray("P")
            val cur = if (p != null && run.optInt("i") < p.length()) p.getJSONArray(run.optInt("i")) else null
            if (cur != null) progress = (1f - left / cur.optLong(1).coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            label = if (cur != null && cur.optString(0) == "f") "Focus" else "Break"
            if (p != null && run.optInt("i") + 1 < p.length()) {
                val q = p.getJSONArray(run.optInt("i") + 1)
                next = "Next: " + (if (q.optString(0) == "f") "Focus " else "Break ") + Math.round(q.optLong(1) / 60000.0) + " min"
            } else next = "Last one. Almost there."
        }
        return JSONObject().put("on", true).put("done", done).put("paused", paused)
            .put("strict", run.optBoolean("strict")).put("mode", run.optString("m"))
            .put("label", label).put("next", next).put("phase", run.optString("ph", ""))
            .put("left_ms", left).put("focus_min", Math.round(focusMs / 60000.0).toInt())
            .put("progress", progress).put("note", run.optString("lb", ""))
            .put("study", run.optBoolean("study")).put("allow", run.optJSONArray("allow") ?: JSONArray()).put("gbl", run.optJSONArray("gbl") ?: JSONArray())
    }

    fun focusMs(run: JSONObject, now: Long): Long {
        if (run.optString("m") == "sw") {
            val acc = run.optLong("acc", 0L)
            return acc + if (run.optString("ph") == "f" && run.isNull("pa")) now - run.optLong("st", now) else 0L
        }
        var t = 0L
        val p = run.optJSONArray("P") ?: return 0L
        val i = run.optInt("i", 0)
        for (k in 0 until minOf(i, p.length())) if (p.getJSONArray(k).optString(0) == "f") t += p.getJSONArray(k).optLong(1)
        if (i < p.length() && p.getJSONArray(i).optString(0) == "f") {
            val total = p.getJSONArray(i).optLong(1)
            val left = if (!run.isNull("pa")) run.optLong("pa", 0L) else maxOf(0L, run.optLong("end", now) - now)
            t += total - left
        }
        return t
    }

    /** Advances phases when their clock is over. Safe to call from a UI ticker. */
    fun tick(ctx: Context) {
        val run = FocusStore.readRun(ctx) ?: return
        tickRun(ctx, run, cfg(ctx))
    }

    private fun tickRun(ctx: Context, run: JSONObject, c: JSONObject) {
        if (run.optBoolean("done") || !run.isNull("pa")) return
        val now = System.currentTimeMillis()
        var changed = false
        if (run.optString("m") == "sw") {
            if (run.optString("ph") == "b" && now >= run.optLong("end", now)) {
                run.put("ph", "f").put("st", now)
                changed = true
                guard(ctx, run, c, false)
            }
        } else {
            val p = run.optJSONArray("P") ?: return
            var guardCalls = 0
            while (now >= run.optLong("end", now) && guardCalls < 64) {
                guardCalls++
                if (run.optInt("i") >= p.length() - 1) {
                    finish(ctx, run)
                    return
                }
                val i = run.optInt("i") + 1
                run.put("i", i).put("end", run.optLong("end", now) + p.getJSONArray(i).optLong(1))
                changed = true
                guard(ctx, run, c, false)
            }
        }
        if (changed) FocusStore.writeRun(ctx, run)
    }

    private fun guard(ctx: Context, run: JSONObject, c: JSONObject, paused: Boolean) {
        if (!run.optBoolean("guard")) return
        val left = maxOf(0L, endAt(run, c) - System.currentTimeMillis())
        FocusGuard.setPaused(ctx, paused || inBreak(run), System.currentTimeMillis() + left)
    }

    private fun inBreak(run: JSONObject): Boolean =
        if (run.optString("m") == "sw") run.optString("ph") == "b"
        else {
            val p = run.optJSONArray("P")
            p != null && run.optInt("i") < p.length() && p.getJSONArray(run.optInt("i")).optString(0) == "b"
        }

    fun pause(ctx: Context) {
        val run = FocusStore.readRun(ctx) ?: return
        if (run.optBoolean("done") || !run.isNull("pa")) return
        val now = System.currentTimeMillis()
        if (run.optString("m") == "sw" && run.optString("ph") == "f") {
            run.put("acc", run.optLong("acc", 0L) + now - run.optLong("st", now)).put("pa", 0L)
        } else {
            run.put("pa", maxOf(0L, run.optLong("end", now) - now))
        }
        FocusStore.writeRun(ctx, run)
        guard(ctx, run, cfg(ctx), true)
    }

    fun resume(ctx: Context) {
        val run = FocusStore.readRun(ctx) ?: return
        if (run.optBoolean("done") || run.isNull("pa")) return
        val now = System.currentTimeMillis()
        if (run.optString("m") == "sw" && run.optString("ph") == "f") {
            run.put("st", now).put("pa", JSONObject.NULL)
        } else {
            run.put("end", now + run.optLong("pa", 0L)).put("pa", JSONObject.NULL)
        }
        FocusStore.writeRun(ctx, run)
        guard(ctx, run, cfg(ctx), false)
    }

    fun takeBreak(ctx: Context) {
        val run = FocusStore.readRun(ctx) ?: return
        if (run.optBoolean("done") || run.optString("m") != "sw") return
        val now = System.currentTimeMillis()
        val c = cfg(ctx)
        if (!run.isNull("pa")) resume(ctx)
        run.put("acc", run.optLong("acc", 0L) + now - run.optLong("st", now))
            .put("ph", "b").put("bl", maxOf(0, run.optInt("bl", 0) - 1))
            .put("end", now + c.optInt("bd", 5) * 60_000L).put("pa", JSONObject.NULL)
        FocusStore.writeRun(ctx, run)
        guard(ctx, run, c, true)
    }

    /** Curbox's "extend focus": adds minutes to the block that is running (timer / pomodoro; not the stopwatch). */
    fun extend(ctx: Context, minutes: Int) {
        val run = FocusStore.readRun(ctx) ?: return
        if (run.optBoolean("done") || run.optString("m") == "sw" || minutes < 1) return
        val p = run.optJSONArray("P") ?: return
        val i = run.optInt("i", 0)
        if (i >= p.length()) return
        val add = minutes.coerceAtMost(120) * 60_000L
        val cur = p.getJSONArray(i)
        p.put(i, JSONArray().put(cur.optString(0)).put(cur.optLong(1) + add))
        if (run.isNull("pa")) run.put("end", run.optLong("end", System.currentTimeMillis()) + add)
        else run.put("pa", run.optLong("pa", 0L) + add)
        FocusStore.writeRun(ctx, run)
        guard(ctx, run, cfg(ctx), !run.isNull("pa") || inBreak(run))
    }

    fun finish(ctx: Context, run: JSONObject) {
        if (!run.optBoolean("added")) {
            val m = Math.round(focusMs(run, System.currentTimeMillis()) / 60000.0).toInt()
            if (m >= 1) FocusStore.add(ctx, m)
            run.put("added", true)
        }
        run.put("done", true).put("pa", JSONObject.NULL)
        FocusStore.writeRun(ctx, run)
        if (run.optBoolean("guard")) FocusGuard.stop(ctx)
    }

    fun end(ctx: Context) {
        val run = FocusStore.readRun(ctx) ?: return
        if (!run.optBoolean("added")) {
            val m = Math.round(focusMs(run, System.currentTimeMillis()) / 60000.0).toInt()
            if (m >= 1) FocusStore.add(ctx, m)
        }
        FocusStore.writeRun(ctx, null)
        FocusGuard.stop(ctx)
        app.learnvault.FocusService.stop(ctx)
    }

    fun discard(ctx: Context) {
        FocusStore.writeRun(ctx, null)
        FocusGuard.stop(ctx)
        app.learnvault.FocusService.stop(ctx)
    }

    fun recover(ctx: Context) {
        val run = FocusStore.readRun(ctx) ?: return
        // Catch up elapsed phases without resuming a session the learner paused.
        tickRun(ctx, run, cfg(ctx))
    }
}
