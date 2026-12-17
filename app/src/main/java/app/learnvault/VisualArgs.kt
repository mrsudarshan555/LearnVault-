package app.learnvault

import org.json.JSONArray
import org.json.JSONObject

/** The model does not always shape explain_show the same way. Every shape becomes one list of steps here. */
object VisualArgs {
    private val CARD_KEYS = listOf("title", "lines", "points", "bullets", "body", "content", "model", "molecule", "parts", "fn", "events", "bars", "items", "places", "shape", "query")

    private fun looksLikeCard(o: JSONObject) = CARD_KEYS.any { o.has(it) }

    /** null = nothing to draw as steps (leave the call as it is). */
    fun steps(args: JSONObject): JSONArray? {
        val given = args.optJSONArray("steps")
        if (given != null && given.length() > 0) {
            val out = JSONArray()
            for (i in 0 until given.length()) {
                val step = given.optJSONObject(i) ?: continue
                if (step.has("card") || step.has("mark") || step.has("write") || !looksLikeCard(step)) { out.put(step); continue }
                val card = JSONObject(step.toString())          // a card sent without its "card" wrapper
                card.remove("say")
                val o = JSONObject().put("card", card)
                if (step.has("say")) o.put("say", step.optString("say"))
                out.put(o)
            }
            return out
        }
        val data = args.optJSONObject("data")
        val flat = JSONObject(args.toString())
        if (data != null) for (k in data.keys()) if (!flat.has(k)) flat.put(k, data.get(k))
        if (!looksLikeCard(flat)) return null
        for (k in listOf("say", "steps", "data", "question", "caption", "hold", "settle", "board", "color", "append")) flat.remove(k)
        return JSONArray().put(JSONObject().put("card", flat))
    }
}
