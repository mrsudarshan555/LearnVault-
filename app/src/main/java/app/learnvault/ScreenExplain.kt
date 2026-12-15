package app.learnvault

import android.content.Context
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject

/**
 * Coordinates LearnVault's Jarvis-ported visual explain & screen-marking tools:
 * - [markScreen]: fast, non-blocking multi-item screen highlights + labels + captions
 * - [explainShow]: rich floating HUD (3D models, molecules, graphs, charts, timelines, maps, geometry, steps, text)
 * - [drawBoard]: 68% bottom sheet draw board (cards, diagrams, quizzes, charts)
 * - [readScreenElements]: live Accessibility node labels + dp bounds for grounding
 */
object ScreenExplain {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var ink: InkOverlay? = null
    @Volatile private var board: ExplainOverlay? = null

    private fun overlayCtx(ctx: Context): Context = ReelWatcher.current() ?: ctx.applicationContext

    private fun ensureInk(ctx: Context): InkOverlay {
        val target = overlayCtx(ctx)
        val cur = ink
        if (cur != null) return cur
        return InkOverlay(target) { ink = null }.also { ink = it }
    }

    private fun ensureBoard(ctx: Context): ExplainOverlay {
        val target = overlayCtx(ctx)
        val cur = board
        if (cur != null) return cur
        return ExplainOverlay(target, onEvent = { }, onClosed = { board = null }).also { board = it }
    }

    fun onServiceDown() {
        main.post {
            try { ink?.hide() } catch (_: Throwable) {}
            try { board?.hide() } catch (_: Throwable) {}
            ink = null
            board = null
        }
    }

    fun onScreenScrolled() {
        try { ink?.marksOff() } catch (_: Throwable) {}
    }

    fun clearAll() {
        main.post {
            try { ink?.hide() } catch (_: Throwable) {}
            try { board?.hide() } catch (_: Throwable) {}
            ink = null
            board = null
        }
    }

    /** Returns visible screen elements as JSONArray of {label, x, y, w, h} in dp (and normalized nx, ny). */
    fun readScreenElements(ctx: Context): JSONArray {
        val out = JSONArray()
        val nodes = ReelWatcher.screenElements()
        val dm = ctx.resources.displayMetrics
        val wDp = (dm.widthPixels / dm.density).coerceAtLeast(1f)
        val hDp = (dm.heightPixels / dm.density).coerceAtLeast(1f)
        for ((label, rect) in nodes) {
            val xDp = rect.exactCenterX() / dm.density
            val yDp = rect.exactCenterY() / dm.density
            val rwDp = rect.width() / dm.density
            val rhDp = rect.height() / dm.density
            out.put(JSONObject()
                .put("label", label)
                .put("x", Math.round(xDp))
                .put("y", Math.round(yDp))
                .put("w", Math.round(rwDp))
                .put("h", Math.round(rhDp))
                .put("nx", Math.round(xDp / wDp * 1000.0) / 1000.0)
                .put("ny", Math.round(yDp / hDp * 1000.0) / 1000.0))
        }
        return out
    }

    private fun findBoundsDp(ctx: Context, query: String): FloatArray? {
        if (query.isBlank()) return null
        val q = query.trim().lowercase()
        val nodes = ReelWatcher.screenElements()
        val dm = ctx.resources.displayMetrics
        var best: Rect? = null
        var bestScore = 0
        for ((label, rect) in nodes) {
            val l = label.trim().lowercase()
            val score = when {
                l == q -> 100
                l.startsWith(q) -> 80
                l.contains(q) -> 60
                q.contains(l) && l.length >= 3 -> 40
                else -> 0
            }
            if (score > bestScore) {
                bestScore = score
                best = rect
            }
        }
        val r = best ?: return null
        return floatArrayOf(
            r.exactCenterX() / dm.density,
            r.exactCenterY() / dm.density,
            (r.width() / dm.density).coerceAtLeast(36f),
            (r.height() / dm.density).coerceAtLeast(36f)
        )
    }

    /**
     * Marks one or multiple items on screen immediately without blocking on user taps.
     * Each item can specify `target` (matched against live screen elements), or `x`/`y` (normalized 0..1 or dp).
     */
    fun markScreen(ctx: Context, args: JSONObject): JSONObject {
        val items = args.optJSONArray("items") ?: JSONArray().apply { put(args) }
        val dm = ctx.resources.displayMetrics
        val wDp = dm.widthPixels / dm.density
        val hDp = dm.heightPixels / dm.density
        val cmds = ArrayList<String>()

        val topCaption = args.optString("caption").trim()
        if (topCaption.isNotEmpty()) {
            cmds.add(JSONObject().put("op", "caption").put("text", topCaption).put("noWait", true).put("cps", 110).toString())
        }

        var marked = 0
        for (i in 0 until items.length()) {
            val it = items.optJSONObject(i) ?: continue
            val target = it.optString("target").trim()
            val label = it.optString("label", it.optString("tag", target)).trim()
            val cap = it.optString("caption").trim()
            var x = it.optDouble("x", -1.0).toFloat()
            var y = it.optDouble("y", -1.0).toFloat()
            var w = it.optDouble("w", 56.0).toFloat()
            var h = it.optDouble("h", 56.0).toFloat()

            if ((x < 0f || y < 0f) && target.isNotEmpty()) {
                val found = findBoundsDp(ctx, target)
                if (found != null) {
                    x = found[0]; y = found[1]; w = found[2]; h = found[3]
                }
            }
            if (x < 0f || y < 0f) continue
            if (x in 0f..1f && y in 0f..1f) {
                x *= wDp
                y *= hDp
            }
            if (w in 0f..1f) w *= wDp
            if (h in 0f..1f) h *= hDp

            if (cap.isNotEmpty()) {
                cmds.add(JSONObject().put("op", "caption").put("text", cap).put("noWait", true).put("cps", 110).toString())
            }
            val cmd = JSONObject()
                .put("op", "mark")
                .put("x", Math.round(x))
                .put("y", Math.round(y))
                .put("w", Math.round(w.coerceAtLeast(36f)))
                .put("h", Math.round(h.coerceAtLeast(36f)))
                .put("shape", it.optString("shape", "ring").ifBlank { "ring" })
                .put("color", it.optString("color", "#FF7A1A").ifBlank { "#FF7A1A" })
                .put("duration", it.optInt("duration", 9000))
            if (label.isNotEmpty()) cmd.put("tag", label)
            cmds.add(cmd.toString())
            marked++
        }

        if (cmds.isEmpty()) {
            return JSONObject().put("ok", false).put("error", "Could not locate any target on screen. Ask for screen elements or pass normalized x,y (0..1).")
        }

        var launched = false
        main.post {
            val ov = ensureInk(ctx)
            if (args.optBoolean("clearFirst", false)) {
                ov.run("{\"op\":\"clear\"}")
            }
            cmds.forEachIndexed { idx, c ->
                if (idx == 0) ov.run(c)
                else main.postDelayed({ try { ov.run(c) } catch (_: Throwable) {} }, idx * 70L)
            }
        }
        launched = ReelWatcher.connected || android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(ctx)
        return JSONObject().put("ok", launched).put("marked", marked)
    }

    /**
     * Shows the LearnVault Ink visual HUD (`model`, `molecule`, `graph`, `chart`, `timeline`, `map`, `geometry`, `steps`, `text`, `mark`).
     */
    fun explainShow(ctx: Context, args: JSONObject): JSONObject {
        val kind = args.optString("kind", "").trim()
        val cmd = JSONObject(args.toString())
        cmd.put("op", "explain")
        if (kind.isNotEmpty() && !cmd.has("kind")) cmd.put("kind", kind)
        val ok = ReelWatcher.connected || android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(ctx)
        if (!ok) return JSONObject().put("ok", false).put("error", "Overlay or Accessibility permission is required.")
        main.post {
            ensureInk(ctx).run(cmd.toString())
        }
        return JSONObject().put("ok", true).put("kind", kind.ifEmpty { "text" })
    }

    /**
     * Opens the LearnVault 68% bottom-sheet Draw Board (`board.html`) for interactive cards, diagrams, charts, or quizzes.
     */
    fun drawBoard(ctx: Context, args: JSONObject): JSONObject {
        val ok = ReelWatcher.connected || android.os.Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(ctx)
        if (!ok) return JSONObject().put("ok", false).put("error", "Overlay or Accessibility permission is required.")
        val wrapped = JSONObject().put("mode", "draw").put("payload", args).toString()
        main.post {
            ensureBoard(ctx).show(wrapped)
        }
        return JSONObject().put("ok", true)
    }
}
