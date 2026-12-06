package app.learnvault

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.RemoteViews

/** आज का ऐप-समय (Regain के usage widget जैसा): सीमा वाले ऐप, कितने मिनट चले और कितनी सीमा है. दबाने पर ऐप खुलती है. */
class UsageWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        val rv = build(ctx)
        for (id in ids) try { m.updateAppWidget(id, rv) } catch (e: Throwable) { }
    }

    companion object {
        private val ROWS = intArrayOf(R.id.uw_r1, R.id.uw_r2, R.id.uw_r3, R.id.uw_r4)

        fun refresh(ctx: Context) {
            try {
                val app = ctx.applicationContext
                val m = AppWidgetManager.getInstance(app)
                val ids = m.getAppWidgetIds(ComponentName(app, UsageWidget::class.java))
                if (ids.isEmpty()) return
                val rv = build(app)
                for (id in ids) m.updateAppWidget(id, rv)
            } catch (e: Throwable) { }
        }

        private fun build(ctx: Context): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_usage)
            val list = try { AppLimits.summary(ctx) } catch (e: Throwable) { emptyList() }
            val perm = try { AppLimits.hasPermission(ctx) } catch (e: Throwable) { false }
            for (i in ROWS.indices) {
                val t = when {
                    i == 0 && list.isEmpty() -> "No app limits yet. Set them in Focus."
                    i == 0 && !perm -> "Allow Usage access to count time."
                    i < list.size -> list[i].first.take(18) + "  " + list[i].second + " / " + list[i].third + " min"
                    else -> ""
                }
                rv.setTextViewText(ROWS[i], t)
            }
            val pi = PendingIntent.getActivity(ctx, 4431, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0))
            rv.setOnClickPendingIntent(R.id.uw_root, pi)
            return rv
        }
    }
}
