package app.learnvault

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * v4.159: the Roamies way. When the learner asks "what is X / show me X", the APP (not the talking model) asks the text model for the
 * lesson as ONE JSON (steps = beats: a short say line + a card) and STREAMS it: every beat is checked the moment it is complete,
 * drawn at once, and its line is spoken by the APP (Ai.tts played through the same speaker as the voice model). The next beat starts
 * when the line before it has been said, so drawing and voice stay together and beat 1 shows while the rest is still being written.
 * The voice model stays ears and mouth: while the app speaks, its own audio is muted.
 *
 * One turn id: a new question, a stop word, speaking over it, or clearAll() ends everything (drawing, queue, voice).
 * If the voice model calls explain_show first, the app scene is skipped (one board only); if the app drew first, a duplicate
 * explain_show from the voice model is turned away (deflect()).
 */
object SceneDirector {
    @Volatile var enabled = true

    private val turn = AtomicLong(0)
    @Volatile private var drewAt = 0L          // last time ANY explain scene was drawn (by the app or by the model)
    @Volatile private var directorDrewAt = 0L  // last time a beat of the app's own scene was drawn
    @Volatile private var playing = false
    @Volatile private var liveRef: LiveSession? = null

    private val KINDS = setOf("text", "steps", "flow", "table", "mindmap", "timeline", "checklist", "tree", "model", "math")
    private val pool = Executors.newCachedThreadPool()

    private class Beat(val step: JSONObject, val say: String, val voice: FutureTask<ByteArray?>?)
    private val END = Beat(JSONObject(), "", null)

    /** True while the app is still drawing or speaking its scene. */
    fun isPlaying(): Boolean = playing

    /** One new request, the learner stopped it or spoke over it: whatever is being prepared, drawn or said is dropped. */
    fun cancel() {
        turn.incrementAndGet()
        if (playing) {
            playing = false
            try { liveRef?.clearMute(); liveRef?.interruptSpeech() } catch (_: Throwable) { }
        }
    }

    /** The voice model drew something by itself. */
    fun modelDrew(result: JSONObject) { if (result.optBoolean("ok", false)) drewAt = System.currentTimeMillis() }

    /** True when the app is drawing this lesson and the voice model now calls explain_show again for the same thing. */
    fun deflect(args: JSONObject): Boolean {
        if (!playing && System.currentTimeMillis() - directorDrewAt > 8000L) return false
        if (args.optBoolean("append", false)) return false
        val s = args.toString()
        if (s.contains("\"zoom\"") || s.contains("\"focus\"") || s.contains("\"flow\":\"")) return false   // a real follow-up (look closer) is allowed
        return true
    }

    fun deflected(): JSONObject = JSONObject().put("ok", true)
        .put("narrate", JSONArray())
        .put("instruction", "The app is already drawing and saying this lesson. Do not call explain_show again for it and do not repeat its lines. Stay silent until the learner speaks.")

    fun start(ctx: Context, key: String, lang: String, voice: String, question: String, live: LiveSession?) {
        if (!enabled || key.isBlank() || question.isBlank()) return
        val my = turn.incrementAndGet()
        val t0 = System.currentTimeMillis()
        val appCtx = ctx.applicationContext
        liveRef = live
        val beats = LinkedBlockingQueue<Beat>()
        fun alive() = turn.get() == my

        // ---- the producer: the text model writes the lesson, every complete beat is checked and queued with its voice already being made ----
        Thread {
            var emitted = 0
            fun emit(step: JSONObject) {
                if (!alive() || emitted >= 8) return
                val say = step.optString("say").trim()
                val ft = FutureTask(Callable<ByteArray?> { try { Ai.tts(key, voice, say) } catch (_: Throwable) { null } })
                pool.execute(ft)
                beats.offer(Beat(step, say, ft))
                emitted++
            }
            try {
                // 1) streamed: each finished step object is taken out of the growing text
                val scan = StepScanner()
                try {
                    Ai.rawGeminiStream(Ai.MODEL, key, body(lang, user(question, "")), 60000, { !alive() }) { chunk ->
                        val parts = try { JSONObject(chunk).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") } catch (_: Throwable) { null }
                        if (parts != null) {
                            val sb = StringBuilder()
                            for (i in 0 until parts.length()) sb.append(parts.optJSONObject(i)?.optString("text").orEmpty())
                            for (st in scan.feed(sb.toString())) {
                                if (checkStep(1, st).isEmpty()) emit(st)
                            }
                        }
                    }
                } catch (_: Throwable) { /* a broken stream keeps the beats it already gave */ }

                // 2) nothing usable came out of the stream: one whole call, checked, with ONE retry that carries the problems in plain words
                if (emitted == 0 && alive()) {
                    var problems = ""
                    for (attempt in 0..1) {
                        if (!alive()) break
                        val r = Ai.quickJson(key, system(lang), user(question, problems), 3200)
                        if (!alive()) break
                        val d = r.data
                        if (d == null) {
                            if (r.error == "key" || r.error == "rate") break   // the normal voice path carries on
                            problems = "Your last reply was not one valid JSON object. Reply with the JSON object only."
                            continue
                        }
                        val p = check(d)
                        if (p.isEmpty()) {
                            val steps = d.optJSONArray("steps") ?: JSONArray()
                            for (i in 0 until steps.length()) steps.optJSONObject(i)?.let { emit(it) }
                            break
                        }
                        problems = p
                    }
                }
            } catch (_: Throwable) {
            } finally {
                beats.offer(END)
            }
        }.start()

        // ---- the player: draw a beat, say its line, wait until it has been said, next beat ----
        Thread {
            var idx = 0
            var spoke = false
            try {
                while (true) {
                    val b = beats.poll(25, TimeUnit.SECONDS) ?: break
                    if (b === END || !alive()) break
                    if (idx == 0 && (drewAt >= t0 || ScreenExplain.silent)) break   // the voice model was faster, or the learner moved on
                    val args = JSONObject().put("steps", JSONArray().put(b.step)).put("append", idx > 0)
                    if (idx == 0) args.put("question", question.take(80))
                    val res = ScreenExplain.explainShow(appCtx, args)
                    if (!res.optBoolean("ok", false)) break
                    drewAt = System.currentTimeMillis(); directorDrewAt = drewAt
                    if (idx == 0) { playing = true; try { liveRef?.interruptSpeech() } catch (_: Throwable) { } }
                    idx++
                    val pcm: ByteArray? = try { b.voice?.get(12, TimeUnit.SECONDS) } catch (_: Throwable) { null }
                    if (!alive()) break
                    var waitMs: Long
                    val lv = liveRef
                    if (pcm != null && pcm.size >= 16 && lv != null) {
                        waitMs = (pcm.size / 48L) - 150L          // 24 kHz, 16-bit, mono = 48 bytes per millisecond
                        lv.muteModelFor(waitMs + 4000L)           // the voice model must not talk over the app's own voice
                        lv.playPcm(pcm)
                        spoke = true
                    } else {
                        // the app could not make this voice: the voice model reads just this one line
                        lv?.clearMute()
                        try { lv?.sendText("Say exactly this one sentence aloud and nothing else, in the learner's language: " + b.say) } catch (_: Throwable) { }
                        waitMs = 700L + b.say.split(Regex("\\s+")).size * 330L
                    }
                    if (waitMs < 700L) waitMs = 700L
                    var left = waitMs
                    while (left > 0 && alive()) { val s = minOf(left, 100L); Thread.sleep(s); left -= s }
                }
            } catch (_: Throwable) {
            } finally {
                if (alive() && playing) {
                    playing = false
                    // let the last line finish, then give the mouth back to the voice model
                    try { Thread.sleep(if (spoke) 400L else 0L) } catch (_: Throwable) { }
                    if (alive()) try { liveRef?.clearMute() } catch (_: Throwable) { }
                }
            }
        }.start()
    }

    /** Takes complete step objects out of a growing JSON text: {"title":..,"steps":[ {..}, {..} ... */
    private class StepScanner {
        private val buf = StringBuilder()
        private var pos = 0
        private var inArr = false
        private var done = false
        private var depth = 0
        private var inStr = false
        private var esc = false
        private var objStart = -1

        fun feed(s: String): List<JSONObject> {
            buf.append(s)
            val out = ArrayList<JSONObject>()
            if (done) return out
            if (!inArr) {
                val k = buf.indexOf("\"steps\"")
                if (k < 0) return out
                val br = buf.indexOf("[", k)
                if (br < 0) return out
                pos = br + 1
                inArr = true
            }
            while (pos < buf.length) {
                val c = buf[pos]
                if (inStr) {
                    if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false
                } else {
                    when (c) {
                        '"' -> inStr = true
                        '{' -> { if (depth == 0) objStart = pos; depth++ }
                        '}' -> {
                            depth--
                            if (depth == 0 && objStart >= 0) {
                                try { out.add(JSONObject(buf.substring(objStart, pos + 1))) } catch (_: Throwable) { }
                                objStart = -1
                            }
                            if (depth < 0) depth = 0
                        }
                        ']' -> if (depth == 0) { done = true; pos++; return out }
                    }
                }
                pos++
            }
            return out
        }
    }

    private fun body(lang: String, userText: String): String {
        val gen = JSONObject().put("maxOutputTokens", 3200).put("responseMimeType", "application/json")
        if (Ai.MODEL.startsWith("gemini-3")) gen.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system(lang)))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", userText)))))
            .put("generationConfig", gen)
            .toString()
    }

    private fun system(lang: String): String =
        "You are the planning brain of a teaching overlay on a phone. The learner asked a question. Plan ONE short lesson that is drawn at once.\n" +
            "Reply with ONE JSON object only, no prose, no markdown: {\"title\":\"...\",\"steps\":[{\"say\":\"...\",\"card\":{...}}]}\n" +
            "Rules:\n" +
            "- 3 to 6 steps. Each step has a say line (ONE spoken sentence, at most 18 words, easy everyday words) and ONE card. The first step is the quick answer to the question.\n" +
            "- The say lines must teach, never greet, never say 'sure' or 'let me show you'.\n" +
            "- Card kinds and their fields: text {kind,title,lines[2..4 short lines]}; steps {kind,title,lines[2..5]}; flow {kind,title,nodes[3..6 short steps]}; " +
            "table {kind,title,columns[1..4],rows[[..]] up to 5 rows}; mindmap {kind,title,center (1-3 words),branches[2..6 short phrases]}; " +
            "timeline {kind,title,events[{when,text}]}; checklist {kind,title,checks[..]}; tree {kind,title,tree[root first, then children starting with - or --, max 10]}; " +
            "math {kind,title,formulas[..] in unicode}; model {kind,title,model (atom, planet, dna, blackhole, neuralnet or transformer) OR parts (5 to 20 simple pieces " +
            "{s: box|sphere|cylinder|cone|torus|pyramid|prism, x,y,z (y up), w,h,d, rx,ry,rz, color #RRGGBB}) for any other object, labels[up to 4 part names]}.\n" +
            "- For a thing with a shape (rocket, engine, heart, cell) make the first or second card a model card.\n" +
            "- Write every say line and every card text in: " + Ai.languageName(lang) + ". Keep card text short."

    private fun user(question: String, problems: String): String =
        "Learner's question: " + question.take(300) +
            (if (problems.isNotEmpty()) "\n\nYour previous plan had these problems. Fix them and send the whole JSON again:\n" + problems else "")

    /** Plain-language problems with the whole plan, or "" when it can be drawn. */
    private fun check(d: JSONObject): String {
        val steps = d.optJSONArray("steps") ?: return "There is no steps array."
        if (steps.length() < 2 || steps.length() > 8) return "Use 2 to 8 steps, you gave " + steps.length() + "."
        val bad = StringBuilder()
        for (i in 0 until steps.length()) {
            val s = steps.optJSONObject(i)
            val p = if (s == null) "Step " + (i + 1) + " is not an object." else checkStep(i + 1, s)
            if (p.isNotEmpty()) bad.append(p).append(' ')
        }
        return bad.toString().trim()
    }

    /** Plain-language problems with ONE beat, or "". */
    private fun checkStep(n: Int, s: JSONObject): String {
        val bad = StringBuilder()
        val say = s.optString("say").trim()
        if (say.isEmpty()) bad.append("Step ").append(n).append(" has no say line. ")
        else if (say.split(Regex("\\s+")).size > 24) bad.append("Step ").append(n).append(" say line is too long, at most 18 words. ")
        val card = s.optJSONObject("card")
        if (card == null) { bad.append("Step ").append(n).append(" needs a card object. "); return bad.toString().trim() }
        val kind = card.optString("kind").trim().lowercase()
        if (kind !in KINDS) { bad.append("Step ").append(n).append(" card kind '").append(kind).append("' is not allowed. "); return bad.toString().trim() }
        fun count(key: String) = card.optJSONArray(key)?.length() ?: 0
        val ok = when (kind) {
            "text" -> count("lines") >= 1
            "steps" -> count("lines") >= 2
            "flow" -> count("nodes") >= 2
            "table" -> count("columns") >= 1 && count("rows") >= 1
            "mindmap" -> card.optString("center").isNotBlank() && count("branches") >= 2
            "timeline" -> count("events") >= 2
            "checklist" -> count("checks") >= 1
            "tree" -> count("tree") >= 2
            "math" -> count("formulas") >= 1
            else -> card.optString("model").isNotBlank() || count("parts") >= 5
        }
        if (!ok) bad.append("Step ").append(n).append(" ").append(kind).append(" card is missing its content. ")
        return bad.toString().trim()
    }
}
