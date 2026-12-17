package app.learnvault

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.RemoteViews
import java.util.Calendar

/**
 * Home-screen widget (4 x 2): today's Good / Medium / Useless, Start learning / Stop, "ask your memory", Link, PDF.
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
        scheduleHourly(ctx)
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
        if (i.action == FocusWidget.ACT_REFRESH) { refresh(ctx); return }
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
        const val ACT_FOCUS = "app.learnvault.FOCUS"
        const val ACT_FOCUSGO = "app.learnvault.FOCUSGO"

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
                scheduleHourly(app)
            } catch (e: Throwable) { }
            try { BuddyWidget.refresh(ctx) } catch (e: Throwable) { }
        }

        /** The ribbon changes every hour: wake the widget at the start of the next hour (alarms are lost on a restart; the launcher's update after boot sets it again). */
        fun scheduleHourly(ctx: Context) {
            try {
                val app = ctx.applicationContext
                val am = app.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
                val cal = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 5); set(Calendar.MILLISECOND, 0) }
                val pi = PendingIntent.getBroadcast(app, 4421, Intent(app, LvWidget::class.java).setAction(FocusWidget.ACT_REFRESH), flags())
                am.setAndAllowWhileIdle(android.app.AlarmManager.RTC, cal.timeInMillis, pi)
            } catch (e: Throwable) { }
        }

        private fun flags() = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)

        private fun openApp(ctx: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getActivity(ctx, code,
                Intent(ctx, MainActivity::class.java).setAction(action)
                    .putExtra(EXTRA_ACTION_TOKEN, Store(ctx).actionToken)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), flags())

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

        /**
         * The small line under the Start button: split a long sentence at the space nearest the middle so it sits on two even lines
         * (no lonely last word, no word cut in half like "Accessi-bility"). Short lines and languages without spaces stay as they are.
         */
        fun twoLines(s: String): String {
            if (s.length < 18 || s.indexOf('\n') >= 0) return s
            val mid = s.length / 2
            var best = -1
            for (i in s.indices) if (s[i] == ' ' && (best < 0 || Math.abs(i - mid) < Math.abs(best - mid))) best = i
            return if (best < 0) s else s.substring(0, best) + "\n" + s.substring(best + 1)
        }

        fun build(ctx: Context): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_lv)
            // what the learner watched today, with the same three words as the app: Good / Medium / Useless
            var c = IntArray(3)
            try { c = Store(ctx).todayCounts() } catch (e: Throwable) { }
            rv.setTextViewText(R.id.w_nv, c[0].toString())
            rv.setTextViewText(R.id.w_nr, c[1].toString())
            rv.setTextViewText(R.id.w_ns, c[2].toString())
            val t = WidgetText.get(ctx)
            // corner ribbon: "Today" (in the learner's language), then the date, with a soft fade between them
            // while Focus runs the ribbon turns green (amber on a break / when paused) and says "Focus"
            val fw = try { FocusWidget.get(ctx) } catch (e: Throwable) { null }
            try {
                val fr: List<Pair<String, Int>> = if (fw != null) {
                    val rc = if (fw.paused || fw.brk) WidgetRibbon.YELLOW else WidgetRibbon.GREEN
                    listOf(Pair(t[13], rc), Pair(t[13], rc))
                } else {
                    val hr = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                    var fm = 0; var nt = 0; var sk = 0
                    // today's Focus minutes, notes and the streak are only needed after the first hours of the day
                    if (hr >= 9) try { val dc = DailySummary.counts(ctx); fm = dc.optInt("focus", 0); nt = dc.optInt("notes", 0); sk = dc.optInt("streak", 0) } catch (e: Throwable) { }
                    WidgetRibbon.frames(ctx, t, c, hr, fm, nt, sk)
                }
                rv.setImageViewBitmap(R.id.w_rib1, WidgetRibbon.make(ctx, fr[0].first, fr[0].second))
                rv.setImageViewBitmap(R.id.w_rib2, WidgetRibbon.make(ctx, fr[1].first, fr[1].second))
            } catch (e: Throwable) { RLog.add("widget: ribbon failed: " + e.javaClass.simpleName + ": " + e.message) }
            rv.setTextViewText(R.id.w_lv, t[14])
            rv.setTextViewText(R.id.w_lr, t[15])
            rv.setTextViewText(R.id.w_ls, t[16])
            rv.setTextViewText(R.id.w_ask_t, t[10])
            rv.setTextViewText(R.id.w_link_t, t[11])
            // the "Focus" pill opens the Focus page
            rv.setTextViewText(R.id.w_foc_t, t[13])
            rv.setOnClickPendingIntent(R.id.w_foc, openApp(ctx, ACT_FOCUS, 7))
            // the round play button: opens the app and starts Focus right away with the last settings
            rv.setOnClickPendingIntent(R.id.w_focgo, openApp(ctx, ACT_FOCUSGO, 8))
            // Focus is running: the pill turns orange and shows a live clock (count-up = time passed, countdown = time left)
            if (fw != null) {
                rv.setInt(R.id.w_focpill, "setBackgroundResource", R.drawable.w_pill_focus)
                val nowE = System.currentTimeMillis()
                val el = SystemClock.elapsedRealtime()
                if (fw.up || Build.VERSION.SDK_INT >= 24) {
                    val base = if (fw.up) el - (if (fw.paused) fw.v else nowE - fw.v) else el + (if (fw.paused) fw.v else fw.v - nowE)
                    if (!fw.up && Build.VERSION.SDK_INT >= 24) rv.setChronometerCountDown(R.id.w_foc_c, true)
                    rv.setViewVisibility(R.id.w_foc_t, View.GONE)
                    rv.setViewVisibility(R.id.w_foc_c, View.VISIBLE)
                    if (!fw.paused) rv.setImageViewResource(R.id.w_focgo_i, R.drawable.w_ic_pause)      // Focus is running: the round button shows "| |" instead of the triangle
                    rv.setChronometer(R.id.w_foc_c, base, null, !fw.paused)
                } else {
                    // Android 6 and older: no countdown clock, so show the minutes left
                    val left = if (fw.paused) fw.v else fw.v - nowE
                    rv.setTextViewText(R.id.w_foc_t, Math.max(1L, (left + 59_999L) / 60_000L).toString() + " min")
                    rv.setTextColor(R.id.w_foc_t, 0xFFFFFFFF.toInt())
                    if (!fw.paused) rv.setImageViewResource(R.id.w_focgo_i, R.drawable.w_ic_pause)
                }
            }
            val on = isOn(ctx)
            val old = Build.VERSION.SDK_INT < 29
            if (on) {
                rv.setInt(R.id.w_trk, "setBackgroundResource", R.drawable.w_btn_on)
                rv.setImageViewResource(R.id.w_trk_i, R.drawable.w_ic_stop)
                rv.setTextViewText(R.id.w_trk_t, t[5])
                rv.setTextColor(R.id.w_trk_t, 0xFFFFFFFF.toInt())
                rv.setTextViewText(R.id.w_st, twoLines(if (old) t[9] else t[8]))
                rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getBroadcast(ctx, 1,
                    Intent(ctx, LvWidget::class.java).setAction(ACTION_TOGGLE).putExtra(EXTRA_ACTION_TOKEN, Store(ctx).actionToken), flags()))
            } else {
                rv.setInt(R.id.w_trk, "setBackgroundResource", R.drawable.w_btn)
                rv.setImageViewResource(R.id.w_trk_i, R.drawable.w_ic_play)
                rv.setTextViewText(R.id.w_trk_t, t[4])
                rv.setTextColor(R.id.w_trk_t, ctx.resources.getColor(R.color.w_btn_fg))
                if (old && !accessibilityOn(ctx)) {
                    rv.setTextViewText(R.id.w_st, twoLines(t[7]))
                    rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getActivity(ctx, 2,
                        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), flags()))
                } else if (old) {
                    rv.setTextViewText(R.id.w_st, twoLines(t[6]))
                    rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getBroadcast(ctx, 1,
                        Intent(ctx, LvWidget::class.java).setAction(ACTION_TOGGLE).putExtra(EXTRA_ACTION_TOKEN, Store(ctx).actionToken), flags()))
                } else {
                    rv.setTextViewText(R.id.w_st, twoLines(t[6]))
                    rv.setOnClickPendingIntent(R.id.w_trk, PendingIntent.getActivity(ctx, 3,
                        Intent(ctx, QuickStartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), flags()))
                }
            }
            // the card changes its face with the day, like a mascot would
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (!on && c[0] >= 3) {
                rv.setImageViewResource(R.id.w_bg, R.drawable.w_bg_good)
                rv.setTextViewText(R.id.w_st, "Great day! 🎉\n" + c[0] + " good videos")
            } else if (!on && c[0] == 0 && hour >= 18) {
                rv.setImageViewResource(R.id.w_bg, R.drawable.w_bg_wait)
                rv.setTextViewText(R.id.w_st, "Nothing learnt yet 🥺\nStart now?")
            } else {
                rv.setImageViewResource(R.id.w_bg, R.drawable.widget_bg)
            }
            rv.setOnClickPendingIntent(R.id.w_ask, PendingIntent.getActivity(ctx, 4,
                Intent(ctx, AskStartActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION), flags()))
            rv.setOnClickPendingIntent(R.id.w_link, openApp(ctx, ACT_LINK, 5))
            return rv
        }
    }
}
