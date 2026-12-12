package app.learnvault.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import app.learnvault.Ai
import app.learnvault.Store
import org.json.JSONObject

/** Background quiz generation; the old page got the result through window.lvQuizDone. */
object AiJobs {
    private val main = Handler(Looper.getMainLooper())

    /** Returns "ok" | "nokey" | "wifi"; onDone runs on the main thread with (data, error). */
    fun quiz(ctx: Context, id: String, title: String, text: String, onDone: (JSONObject?, String?) -> Unit): String {
        val store = Store(ctx)
        if (store.key.isBlank()) return "nokey"
        if (!LinkFlow.online(ctx, store)) return "wifi"
        Thread {
            val r = Ai.quiz(store.key, store.goal, store.lang, title, text, store.mode)
            main.post { onDone(r.data, r.error) }
        }.start()
        return "ok"
    }
}
