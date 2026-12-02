package app.learnvault

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Home-screen widget (4 x 2): today's Videos / Reels / Shorts, Start / Stop tracking, "ask your memory", Link, PDF.
 * Android 10+: Start asks for permissions on the home screen itself (see-through QuickStartActivity) and never opens the app. Android 9 and older (no audio capture): tracking = the
 * Reel counter (Accessibility service); Start turns it on, or opens the Accessibility settings if it is not enabled yet.
 */
class LvWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) {
        hook(ctx)
        val rv = safeBuild(ctx)
        for (id in ids) {
            try { m.updateAppWidget(id, rv) } catch (e: Throwable) { RLog.add("widget: update failed: " + e.javaClass.simpleName + ": " + e.message) }
        }
        notifyState()
        selfTest(ctx)
    }

    /** First widget put on the home screen. */
    override fun onEnabled(ctx: Context) {
        try { Store(ctx).widgetAdded = true } catch (e: Throwable) { }
        notifyState()
    }

    /** Last widget taken off the home screen. */
    override fun onDisabled(ctx: Context) {
        try { val s = Store(ctx); s.widgetBack = s.widgetBack + 1 } catch (e: Throwable) { }
        notifyState()
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        notifyState()
    }

    override fun onReceive(ctx: Context, i: Intent) {
        super.onReceive(ctx, i)
        hook(ctx)
        if (i.action == ACTION_TOGGLE) {
            if (i.getStringExtra(EXTRA_ACTION_TOKEN) != Store(ctx).actionToken) return
            val st = Store(ctx)
            if (isOn(ctx)) {
                // stop
                st.watch = false
                try { ctx.startService(Intent(ctx, CaptureService::class.java).setAction("STOP")) } catch (e: Throwable) { }
                if (Build.VERSION.SDK_INT < 29) Tracker.set(false, "Idle")
            } else if (Build.VERSION.SDK_INT < 29 && accessibilityOn(ctx)) {
                st.watch = true
                Tracker.set(true, "Counting reels and shorts")
            }
            refresh(ctx)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "app.learnvault.WIDGET_TOGGLE"
        const val EXTRA_ACTION_TOKEN = "app.learnvault.ACTION_TOKEN"
        const val ACT_ASK = "app.learnvault.ASK"
        const val ACT_LINK = "app.learnvault.LINK"
        const val ACT_NOTES = "app.learnvault.NOTES"
        const val ACT_PDF = "app.learnvault.PDF"
        const val ACT_TRACK = "app.learnvault.TRACK"

        /** The app sets this while it is open, so the teaching card can appear / disappear at once. */
        @Volatile var onState: (() -> Unit)? = null

        private fun notifyState() { try { onState?.invoke() } catch (e: Throwable) { } }

        fun isAdded(ctx: Context): Boolean = try {
            val app = ctx.applicationContext
            AppWidgetManager.getInstance(app).getAppWidgetIds(ComponentName(app, LvWidget::class.java)).isNotEmpty()
        } catch (e: Throwable) { false }

        private fun hook(ctx: Context) {
            val app = ctx.applicationContext
            if (Tracker.onWidget == null) Tracker.onWidget = { refresh(app) }
        }

        fun accessibilityOn(ctx: Context): Boolean = StudyLock.isAccessibilityOn(ctx)

        /** Tracking is on: audio tracking is running, or (Android 9 and older) the Reel counter is enabled and not switched off here. */
        fun isOn(ctx: Context): Boolean =
            Tracker.on || (Build.VERSION.SDK_INT < 29 && accessibilityOn(ctx) && Store(ctx).watch)

        fun refresh(ctx: Context) {
            try {
                val app = ctx.applicationContext
                val m = AppWidgetManager.getInstance(app)
                val ids = m.getAppWidgetIds(ComponentName(app, LvWidget::class.java))
                if (ids.isEmpty()) return
                val rv = safeBuild(app)
                for (id in ids) m.updateAppWidget(id, rv)
            } catch (e: Throwable) { }
            try { BuddyWidget.refresh(ctx) } catch (e: Throwable) { }
        }

        private fun flags() = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)

        private fun openApp(ctx: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getActivity(ctx, code,
                Intent(ctx, MainActivity::class.java).setAction(action)
                    .putExtra(EXTRA_ACTION_TOKEN, Store(ctx).actionToken)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), flags())

        private fun counts(ctx: Context): IntArray {
            val c = IntArray(3)
            try {
                val day = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
                val a = Store(ctx).all()
                for (i in 0 until a.length()) {
                    val x = a.optJSONObject(i) ?: continue
                    if (x.optLong("t") >= day) c[x.optInt("kind", 0).coerceIn(0, 2)]++
                }
            } catch (e: Throwable) { }
            return c
        }

        /** build() with a safety net: if anything throws, the launcher still gets a plain card instead of "An error occurred when loading widget". */
        fun safeBuild(ctx: Context): RemoteViews = try { build(ctx) } catch (e: Throwable) {
            RLog.add("widget: build failed: " + e.javaClass.name + ": " + e.message + " | " + e.stackTrace.take(5).joinToString(" < "))
            RemoteViews(ctx.packageName, R.layout.widget_loading)
        }

        /**
         * Widget self-test: opens the real card exactly like the launcher does (RemoteViews.apply) and writes the result to the Reel log.
         * "widget: inflate OK" = the phone can draw it. Otherwise the log holds the exact error. Must run on the main thread.
         */
        fun selfTest(ctx: Context) {
            try {
                val app = ctx.applicationContext
                val rv = build(app)
                rv.apply(app, android.widget.FrameLayout(app))
                RLog.add("widget: inflate OK")
            } catch (e: Throwable) {
                RLog.add("widget: " + e.javaClass.name + ": " + e.message + " | " + e.stackTrace.take(6).joinToString(" < "))
            }
        }

        fun build(ctx: Context): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_lv)
            val c = counts(ctx)
            rv.setTextViewText(R.id.w_nv, c[0].toString())
            rv.setTextViewText(R.id.w_nr, c[1].toString())
            rv.setTextViewText(R.id.w_ns, c[2].toString())
            val t = WidgetText.get(ctx)
            rv.setTextViewText(R.id.w_today, t[0])
            rv.setTextViewText(R.id.w_lv, t[1])
            rv.setTextViewText(R.id.w_lr, t[2])
            rv.setTextViewText(R.id.w_ls, t[3])
            rv.setTextViewText(R.id.w_ask_t, t[10])
            rv.setTextViewText(R.id.w_link_t, t[11])
            rv.setTextViewText(R.id.w_notes_t, t[12])
            val on = isOn(ctx)
            val old = Build.VERSION.SDK_INT < 29
            if (on) {
                rv.setInt(R.id.w_trk, "setBackgroundResource", R.drawable.w_btn_on)
                rv.setImageViewResource(R.id.w_trk_i, R.drawable.w_ic_stop)
                rv.setTextViewText(R.id.w_trk_t, t[5])
                rv.setTextColor(R.id.w_trk_t, 0xFFFFFFFF.toInt())
                rv.setTextViewText(R.id.w_st, if (old) t[9] else t[8])
                rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getBroadcast(ctx, 1,
                    Intent(ctx, LvWidget::class.java).setAction(ACTION_TOGGLE).putExtra(EXTRA_ACTION_TOKEN, Store(ctx).actionToken), flags()))
            } else {
                rv.setInt(R.id.w_trk, "setBackgroundResource", R.drawable.w_btn)
                rv.setImageViewResource(R.id.w_trk_i, R.drawable.w_ic_play)
                rv.setTextViewText(R.id.w_trk_t, t[4])
                rv.setTextColor(R.id.w_trk_t, ctx.resources.getColor(R.color.w_btn_fg))
                if (old && !accessibilityOn(ctx)) {
                    rv.setTextViewText(R.id.w_st, t[7])
                    rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getActivity(ctx, 2,
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags()))
                } else if (old) {
                    rv.setTextViewText(R.id.w_st, t[6])
                    rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getBroadcast(ctx, 1,
                        Intent(ctx, LvWidget::class.java).setAction(ACTION_TOGGLE).putExtra(EXTRA_ACTION_TOKEN, Store(ctx).actionToken), flags()))
                } else {
                    rv.setTextViewText(R.id.w_st, t[6])
                    rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getActivity(ctx, 3,
                        Intent(ctx, QuickStartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), flags()))
                }
            }
            rv.setOnClickPendingIntent(R.id.w_ask, PendingIntent.getActivity(ctx, 4,
                Intent(ctx, AskStartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), flags()))
            rv.setOnClickPendingIntent(R.id.w_link, openApp(ctx, ACT_LINK, 5))
            rv.setOnClickPendingIntent(R.id.w_notes, openApp(ctx, ACT_PDF, 6))
            return rv
        }
    }
}
