package app.learnvault

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Buddy widget: a small original character whose face, colour and words change with how the learner's day is going
 * (waiting, proud, worried, missing you, sleeping...). Every mood has several lines and the line changes through the day,
 * so the widget never looks the same twice. A tap opens the app.
 */
class BuddyWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val rv = safeBuild(ctx)
        for (id in ids) try { m.updateAppWidget(id, rv) } catch (e: Throwable) { }
    }

    companion object {
        private const val P = "lv_buddy"

        /** Called when the app comes to the front: remembers the time and refreshes the widget. */
        fun opened(ctx: Context) {
            try { ctx.applicationContext.getSharedPreferences(P, Context.MODE_PRIVATE).edit().putLong("last_open", System.currentTimeMillis()).apply() } catch (e: Throwable) { }
            refresh(ctx)
        }

        fun refresh(ctx: Context) {
            try {
                val app = ctx.applicationContext
                val m = AppWidgetManager.getInstance(app)
                val ids = m.getAppWidgetIds(ComponentName(app, BuddyWidget::class.java))
                if (ids.isEmpty()) return
                val rv = safeBuild(app)
                for (id in ids) m.updateAppWidget(id, rv)
            } catch (e: Throwable) { }
        }

        private fun safeBuild(ctx: Context): RemoteViews = try { build(ctx) } catch (e: Throwable) { RemoteViews(ctx.packageName, R.layout.widget_loading) }

        private class Mood(val img: Int, val bg: Int, val lines: List<Pair<String, String>>, val btn: String)

        private val HAPPY = Mood(R.drawable.buddy_happy, R.drawable.bg_buddy_happy, listOf(
            "Nice, you saved a note" to "Every note you keep is one you will not forget.",
            "Look at you go" to "A little every day adds up fast.",
            "That felt good, right?" to "Want to add one more?"), "Open")
        private val WAIT = Mood(R.drawable.buddy_wait, R.drawable.bg_buddy_wait, listOf(
            "Ready when you are" to "Watch something good and I will write the note.",
            "Got a minute?" to "Open LearnVault and see what is waiting.",
            "Hmm, what will you learn today?" to "Pick one video and keep its best part.",
            "Psst, over here" to "Your notes are waiting for you."), "Let's go")
        private val SLEEP = Mood(R.drawable.buddy_sleep, R.drawable.bg_buddy_sleep, listOf(
            "Shh, sleeping" to "Rest well. See you tomorrow.",
            "Zzz..." to "Even notes need a night off.",
            "Sleep first, learn later" to "I will be here in the morning."), "Open")
        private val WORRY = Mood(R.drawable.buddy_worry, R.drawable.bg_buddy_worry, listOf(
            "Today is almost over" to "You have not saved a note yet. Just one?",
            "Hey, are you there?" to "Take two minutes before the day ends.",
            "Don't let today go empty" to "One small note keeps your day going."), "Save one")
        private val SAD = Mood(R.drawable.buddy_sad, R.drawable.bg_buddy_sad, listOf(
            "I missed you" to "It has been a while. Come back for one note?",
            "Is anyone there?" to "Your notes are lonely without you.",
            "Long time, no notes" to "Start again with just one."), "Come back")
        private val PROUD = Mood(R.drawable.buddy_proud, R.drawable.bg_buddy_proud, listOf(
            "Amazing day!" to "You kept a lot of good things today.",
            "You are on fire" to "That is a great day of learning.",
            "Wow, so many notes" to "Your future self says thank you."), "See notes")

        private fun notesToday(ctx: Context): Int {
            return try {
                val day = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                val a = Store(ctx).all()
                var n = 0
                for (i in 0 until a.length()) { val x = a.optJSONObject(i) ?: continue; if (x.optLong("t") >= day) n++ }
                n
            } catch (e: Throwable) { 0 }
        }

        private fun pick(ctx: Context): Pair<Mood, Int> {
            val cal = Calendar.getInstance()
            val h = cal.get(Calendar.HOUR_OF_DAY)
            val last = try { ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getLong("last_open", 0L) } catch (e: Throwable) { 0L }
            val daysAway = if (last == 0L) 0 else ((System.currentTimeMillis() - last) / 86_400_000L).toInt()
            val n = notesToday(ctx)
            val seed = cal.get(Calendar.DAY_OF_YEAR) * 7 + h / 3
            return when {
                h >= 23 || h < 5 -> SLEEP to seed
                n >= 5 -> PROUD to seed
                n >= 1 -> HAPPY to seed
                daysAway >= 3 -> SAD to seed
                h >= 18 -> WORRY to seed
                else -> WAIT to seed
            }
        }

        fun build(ctx: Context): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_buddy)
            val (mood, seed) = pick(ctx)
            val line = mood.lines[seed % mood.lines.size]
            rv.setInt(R.id.b_root, "setBackgroundResource", mood.bg)
            rv.setImageViewResource(R.id.b_img, mood.img)
            rv.setTextViewText(R.id.b_title, line.first)
            rv.setTextViewText(R.id.b_sub, line.second)
            rv.setTextViewText(R.id.b_btn, mood.btn)
            val fl = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
            val open = PendingIntent.getActivity(ctx, 21, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), fl)
            rv.setOnClickPendingIntent(R.id.b_root, open)
            rv.setOnClickPendingIntent(R.id.b_btn, open)
            return rv
        }
    }
}
