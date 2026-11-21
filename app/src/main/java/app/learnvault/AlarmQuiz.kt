package app.learnvault

import android.content.Context
import org.json.JSONArray

/**
 * The alarm quiz: while an alarm rings it can only be stopped by answering [need] questions right.
 * The questions are the learner's own quiz questions (made from their notes); the page keeps a copy in [Store.alarmQs].
 * No questions yet, or the setting is Off: the alarm has the plain Stop button, so a ringing alarm can never get stuck.
 */
object AlarmQuiz {
    class Q(val q: String, val o: List<String>, val a: Int, val e: String)

    fun need(ctx: Context): Int = try { Store(ctx).alarmQuizN } catch (e: Throwable) { 0 }

    fun bank(ctx: Context): List<Q> {
        val out = ArrayList<Q>()
        try {
            val arr = JSONArray(Store(ctx).alarmQs)
            for (i in 0 until arr.length()) {
                val x = arr.optJSONObject(i) ?: continue
                val o = x.optJSONArray("o") ?: continue
                val a = x.optInt("a", -1)
                val q = x.optString("q").trim()
                if (q.isEmpty() || o.length() != 4 || a !in 0..3) continue
                out.add(Q(q, List(4) { o.optString(it) }, a, x.optString("e")))
            }
        } catch (e: Throwable) { }
        return out
    }

    fun active(ctx: Context): Boolean = need(ctx) > 0 && bank(ctx).isNotEmpty()
}
