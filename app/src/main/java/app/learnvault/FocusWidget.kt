package app.learnvault

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONObject

/**
 * What the home-screen widget shows while a Focus session runs.
 * The page (index.html, wnote) sends one small record each time the session changes (start, pause, resume, break, end):
 *   {"on":1,"up":1,"st":"f","v":<ms>}  up = 1: count-up (stopwatch), v = the moment it started (epoch ms), or the time passed when paused
 *                                      up = 0: countdown,            v = the moment the phase ends (epoch ms), or the time left when paused
 *   st: "f" focus running, "b" on a break, "p" paused.   {"on":0} = no session.
 * The widget turns the Focus pill orange and shows a live clock in it (Chronometer: the phone itself ticks, no widget updates needed).
 */
object FocusWidget {
    private const val K = "focus_widget"
    const val ACT_REFRESH = "app.learnvault.WIDGET_REFRESH"
    private const val MAX_AGE = 12L * 3600_000L

    class St(val up: Boolean, val paused: Boolean, val brk: Boolean, val v: Long)

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    /** From the page. Saves the record, sets an alarm for the end of a countdown, and redraws the widget. */
    fun set(ctx: Context, json: String) {
        val app = ctx.applicationContext
        try {
            val o = JSONObject(json)
            o.put("at", System.currentTimeMillis())
            sp(app).edit().putString(K, o.toString()).apply()
            val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val pi = PendingIntent.getBroadcast(app, 4420, Intent(app, LvWidget::class.java).setAction(ACT_REFRESH),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            am.cancel(pi)
            if (o.optInt("on", 0) == 1 && o.optInt("up", 0) == 0 && o.optString("st", "f") != "p") {
                try { am.setAndAllowWhileIdle(AlarmManager.RTC, o.optLong("v", 0L) + 1500L, pi) } catch (e: Throwable) { }
            }
        } catch (e: Throwable) { RLog.add("focus widget: " + e.javaClass.simpleName + ": " + e.message) }
        try { LvWidget.refresh(app) } catch (e: Throwable) { }
    }

    /** The running session, or null when there is none (or the record is old / a countdown already ended). */
    fun get(ctx: Context): St? {
        return try {
            val o = JSONObject(sp(ctx).getString(K, "{}") ?: "{}")
            if (o.optInt("on", 0) != 1) return null
            val now = System.currentTimeMillis()
            if (now - o.optLong("at", 0L) > MAX_AGE) return null
            val up = o.optInt("up", 0) == 1
            val st = o.optString("st", "f")
            val v = o.optLong("v", 0L)
            if (!up && st != "p" && v < now - 1000L) return null
            St(up, st == "p", st == "b", v)
        } catch (e: Throwable) { null }
    }
}
