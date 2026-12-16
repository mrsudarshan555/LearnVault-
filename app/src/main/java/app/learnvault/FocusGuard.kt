package app.learnvault

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/**
 * Ultra Focus: what the phone itself enforces while a Focus session is running.
 * The session screen (timer, breaks, the quiz that ends a strict session) lives in the page; this object keeps the rules,
 * and the Accessibility service (ReelWatcher) asks it what to do.
 * Rules: block the home screen and Recents, block Quick Settings, protect LearnVault from being uninstalled or switched off,
 * YouTube Study Mode (reels and shorts closed, videos checked against the goal), block notifications (Do Not Disturb, priority only),
 * the apps picked under "Blocked apps", and Study mode (only the chosen study apps stay open, everything else is closed).
 * Every rule ends by itself at "until", even if the app is killed. Breaks pause the rules.
 * A STRICT session also needs real time to pass: moving the phone clock forward does not end it (elapsed-realtime check), it survives a reboot,
 * a new session cannot replace it, and only [unlock] (called after the page's quiz is passed) ends it early.
 */
object FocusGuard {
    private const val K = "focus_guard"
    private const val K_DND = "focus_dnd_prev"
    private const val ACTION_END = "app.learnvault.FOCUS_END"
    private const val MAX_MS = 12L * 3600_000L
    private val INSTALLERS = setOf(
        "com.google.android.packageinstaller", "com.android.packageinstaller", "com.samsung.android.packageinstaller",
        "com.miui.packageinstaller", "com.oplus.packageinstaller", "com.coloros.packageinstaller"
    )

    @Volatile private var cached: JSONObject? = null
    @Volatile private var cachedAt = 0L
    @Volatile private var homes: Set<String>? = null

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun fresh(ctx: Context): JSONObject =
        try { JSONObject(sp(ctx).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }

    private fun read(ctx: Context): JSONObject {
        val n = System.currentTimeMillis()
        val c = cached
        if (c != null && n - cachedAt < 1000L) return c
        val o = fresh(ctx)
        cached = o; cachedAt = n
        return o
    }

    private fun write(ctx: Context, o: JSONObject) {
        try { sp(ctx).edit().putString(K, o.toString()).commit() } catch (e: Throwable) { }
        cached = null
    }

    /** The session time is over. A strict session needs the wall clock AND the elapsed-realtime clock to agree (a reboot resets the second one, then the wall clock decides). */
    private fun due(o: JSONObject, now: Long): Boolean {
        if (now < o.optLong("until", 0L)) return false
        if (!o.optBoolean("strict", false)) return true
        val el = SystemClock.elapsedRealtime()
        return el < o.optLong("el0", 0L) || el >= o.optLong("elu", 0L)
    }

    private fun isOn(o: JSONObject, now: Long) = o.optBoolean("on", false) && !o.optBoolean("paused", false) && !due(o, now)

    /** True while a session is running and not on a break. */
    fun active(ctx: Context): Boolean = isOn(read(ctx), System.currentTimeMillis())
    fun homeOn(ctx: Context): Boolean = read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("home", false) }
    fun qsOn(ctx: Context): Boolean = read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("qs", false) }
    fun gray(ctx: Context): Boolean = read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("gray", false) }
    fun yt(ctx: Context): Boolean = read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("yt", false) }

    /** YouTube: सिर्फ़ चुने हुए channels (StudyAllow की सूची). सूची ख़ाली हो तो नियम बेअसर. */
    fun ytList(ctx: Context): Boolean =
        read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("ytlist", false) }

    /** Browser: सिर्फ़ चुनी हुई websites. */
    fun webList(ctx: Context): Boolean =
        read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("weblist", false) }

    /** YouTube Home (घर का feed) ढका रहे; खोज और नीचे की पट्टी खुली. */
    fun yhome(ctx: Context): Boolean =
        read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("yhome", false) }

    /** Split-screen, तैरती (floating) और PiP window बंद. */
    fun multi(ctx: Context): Boolean =
        read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("multi", false) }

    /** Browser में adult साइट बंद. */
    fun adult(ctx: Context): Boolean =
        read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("adult", false) }

    /** Shorts / Reels / Explore / feeds बंद. */
    fun social(ctx: Context): Boolean =
        read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("social", false) }

    /** AI या नेट न मिले तो वीडियो चलने देना है या रोक देना है. Focus में रोकना ही ठीक है. */
    fun failClosed(ctx: Context): Boolean =
        read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("fc", true) }
    /** Always false: LearnVault never blocks uninstalling or switching itself off (Google Play does not allow it). Kept so old callers still compile. */
    @Suppress("UNUSED_PARAMETER")
    fun uninst(ctx: Context): Boolean = false

    /** A session exists (also on a break). Used to refuse changes to what it protects. */
    fun running(ctx: Context): Boolean = fresh(ctx).let { it.optBoolean("on", false) && !due(it, System.currentTimeMillis()) }

    /** For the page: is a session running, how long, strict or not. The page rebuilds its screen from this (a session that started by schedule, or after the page was cleared). */
    fun status(ctx: Context): JSONObject {
        val o = fresh(ctx)
        val on = o.optBoolean("on", false) && !due(o, System.currentTimeMillis())
        return JSONObject().put("on", on).put("paused", o.optBoolean("paused", false)).put("until", o.optLong("until", 0L))
            .put("strict", o.optBoolean("strict", false)).put("study", o.optBoolean("study", false)).put("allow", o.optJSONArray("allow") ?: JSONArray())
            .put("src", o.optString("src", ""))      // "bed" = started by Bedtime
            .put("ytlist", o.optBoolean("ytlist", false)).put("weblist", o.optBoolean("weblist", false))
            .put("yhome", o.optBoolean("yhome", false)).put("multi", o.optBoolean("multi", false)).put("adult", o.optBoolean("adult", false))
            .put("social", o.optBoolean("social", false)).put("fc", o.optBoolean("fc", true))
    }

    private fun homePkgs(ctx: Context): Set<String> {
        homes?.let { return it }
        val s = HashSet<String>()
        try {
            val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            for (r in ctx.packageManager.queryIntentActivities(i, 0)) s.add(r.activityInfo.packageName)
        } catch (e: Throwable) { }
        homes = s
        return s
    }

    private fun allowSet(o: JSONObject): Set<String> {
        val a = o.optJSONArray("allow") ?: return emptySet()
        val r = HashSet<String>()
        for (i in 0 until a.length()) { val v = a.optString(i, ""); if (v.isNotEmpty()) r.add(v) }
        return r
    }

    @Volatile private var launch: Set<String>? = null
    @Volatile private var launchAt = 0L

    /** Apps with a launcher icon (the ones a person can open on purpose). Keyboards, pickers and system dialogs are not in it, so they are never closed. */
    private fun launchable(ctx: Context): Set<String> {
        val n = System.currentTimeMillis()
        launch?.let { if (n - launchAt < 60_000L) return it }
        val s = HashSet<String>()
        try { val a = AppLock.installed(ctx); for (i in 0 until a.length()) s.add(a.getJSONObject(i).getString("p")) } catch (e: Throwable) { }
        launch = s; launchAt = n
        return s
    }

    /** True while a Study-mode session is running (not on a break). */
    fun studyOn(ctx: Context): Boolean = read(ctx).let { isOn(it, System.currentTimeMillis()) && it.optBoolean("study", false) }

    /** The study apps of the running session. The page may open only these from the timer screen. */
    fun studyApps(ctx: Context): Set<String> = fresh(ctx).let { if (it.optBoolean("on", false) && it.optBoolean("study", false)) allowSet(it) else emptySet() }

    /** The reason this app must be sent back to LearnVault right now, or null. */
    private fun strSet(o: JSONObject, k: String): Set<String> {
        val a = o.optJSONArray(k) ?: return emptySet()
        return (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }.toSet()
    }
    /** Websites of the chosen Allow group / Block group (only while the session runs). */
    fun groupAllowedSites(ctx: Context): Set<String> = read(ctx).let { if (isOn(it, System.currentTimeMillis())) strSet(it, "gsa") else emptySet() }
    fun groupBlockedSites(ctx: Context): Set<String> = read(ctx).let { if (isOn(it, System.currentTimeMillis())) strSet(it, "gsb") else emptySet() }
    fun groupSites(ctx: Context): Boolean = groupAllowedSites(ctx).isNotEmpty() || groupBlockedSites(ctx).isNotEmpty()

    private fun gblSet(o: JSONObject): Set<String> {
        val a = o.optJSONArray("gbl") ?: return emptySet()
        return (0 until a.length()).map { a.optString(it) }.filter { it.isNotEmpty() }.toSet()
    }

    fun check(ctx: Context, pkg: String): String? {
        if (pkg.isEmpty() || pkg == ctx.packageName) return null
        val o = read(ctx)
        if (!isOn(o, System.currentTimeMillis())) return null
        if (o.optBoolean("study", false)) {
            // Study mode: only the study apps (and the phone's own essentials) stay open. A study app is open even if it is also in the blocked list.
            if (pkg in allowSet(o)) return null
            if (pkg in AppLock.chosen(ctx) || pkg in launchable(ctx)) return "not a study app"
        } else if (pkg in AppLock.chosen(ctx) || pkg in gblSet(o)) return "blocked app"      // the apps picked under "Blocked apps" are closed for the whole session
        if (o.optBoolean("home", false) && pkg in homePkgs(ctx)) return "home screen"
        return null
    }

    /** Which phone permissions the chosen rules need and are still missing: "accessibility", "admin", "dnd". */
    fun needs(ctx: Context, json: String): JSONArray {
        val out = JSONArray()
        val o = try { JSONObject(json) } catch (e: Throwable) { return out }
        val strict = o.optBoolean("strict")
        if ((o.optBoolean("yt") || o.optBoolean("ytlist") || o.optBoolean("weblist") || o.optBoolean("social") ||
                o.optBoolean("yhome") || o.optBoolean("multi") || o.optBoolean("adult") || StudyAllow.hasBlockedChannels(ctx) ||
                o.optBoolean("gray") || o.optBoolean("study") || (o.optJSONArray("gbl")?.length() ?: 0) > 0 || (o.optJSONArray("gsa")?.length() ?: 0) > 0 || (o.optJSONArray("gsb")?.length() ?: 0) > 0 || o.optBoolean("home") || o.optBoolean("qs") || strict || AppLock.chosen(ctx).isNotEmpty()) &&
            !StudyLock.isAccessibilityOn(ctx)) out.put("accessibility")
        if (o.optBoolean("notif") && !dndGranted(ctx)) out.put("dnd")
        return out
    }

    fun dndGranted(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted
    } catch (e: Throwable) { false }

    /** json: {"until":ms or 0,"strict":b,"yt":b,"uninst":b,"notif":b,"home":b,"qs":b}. Returns null when started, else the text to show. */
    fun start(ctx: Context, json: String): String? {
        val app = ctx.applicationContext
        val n = try { JSONObject(json) } catch (e: Throwable) { return "bad data" }
        val now = System.currentTimeMillis()
        val cur = fresh(app)
        if (cur.optBoolean("on", false) && cur.optBoolean("strict", false) && !due(cur, now)) return "A strict focus session is already running. It cannot be replaced."
        var until = n.optLong("until", 0L)
        if (until <= now || until > now + MAX_MS) until = now + MAX_MS
        val strict = n.optBoolean("strict")
        val el = SystemClock.elapsedRealtime()
        val o = JSONObject().put("on", true).put("paused", false).put("until", until).put("el0", el).put("elu", el + (until - now))
            .put("strict", strict).put("yt", n.optBoolean("yt")).put("uninst", false).put("src", n.optString("src", ""))
            .put("notif", n.optBoolean("notif")).put("home", n.optBoolean("home")).put("qs", n.optBoolean("qs"))
            .put("ytlist", n.optBoolean("ytlist")).put("weblist", n.optBoolean("weblist"))
            .put("yhome", n.optBoolean("yhome")).put("multi", n.optBoolean("multi")).put("adult", n.optBoolean("adult"))
            .put("social", n.optBoolean("social")).put("fc", n.optBoolean("fc", true))
            .put("study", n.optBoolean("study") && (n.optJSONArray("allow")?.length() ?: 0) > 0).put("allow", n.optJSONArray("allow") ?: JSONArray())
            .put("gbl", n.optJSONArray("gbl") ?: JSONArray()).put("gray", n.optBoolean("gray"))
            .put("gsa", n.optJSONArray("gsa") ?: JSONArray()).put("gsb", n.optJSONArray("gsb") ?: JSONArray())
        write(app, o)
        if (o.optBoolean("notif")) dnd(app, true)
        schedule(app, until)
        ReelWatcher.recheck = true
        RLog.add("focus guard: ON" + if (strict) " (strict)" else "")
        return null
    }

    /** A break pauses the rules, the next focus block resumes them. [until] moves the end (0 = leave it). */
    fun setPaused(ctx: Context, paused: Boolean, until: Long) {
        val app = ctx.applicationContext
        val o = fresh(app)
        if (!o.optBoolean("on", false)) return
        val now = System.currentTimeMillis()
        if (until > now) {
            val u = minOf(until, now + MAX_MS)
            o.put("until", u).put("elu", SystemClock.elapsedRealtime() + (u - now))
        }
        o.put("paused", paused)
        write(app, o)
        if (o.optBoolean("notif")) dnd(app, !paused)
        schedule(app, o.optLong("until", now))
        ReelWatcher.recheck = true
    }

    /** From the page when the session is over. A strict session that is not really over yet says "locked" and stays. */
    fun requestStop(ctx: Context): String {
        val o = fresh(ctx)
        if (o.optBoolean("on", false) && o.optBoolean("strict", false) && !due(o, System.currentTimeMillis())) return "locked"
        stop(ctx)
        return "ok"
    }

    /** Ends everything now. Only called after the page's quiz was passed (or by [requestStop] / the alarm). */
    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        val o = fresh(app)
        if (o.optBoolean("notif", false)) dnd(app, false)
        write(app, JSONObject().put("on", false))
        cancel(app)
        ReelWatcher.recheck = true
        RLog.add("focus guard: OFF")
    }

    /** Ends the rules when the time is over (called by the alarm, and whenever the app wakes up). */
    fun expireIfDue(ctx: Context) {
        val app = ctx.applicationContext
        val o = fresh(app)
        if (!o.optBoolean("on", false)) return
        val now = System.currentTimeMillis()
        if (due(o, now)) {
            stop(app)
            if (o.optString("src", "") == "bed") { try { Bedtime.morning(app) } catch (e: Throwable) { } }      // a Bedtime lock ends with the morning note, not "Focus session finished"
            else post(app, "Focus session finished", "Well done. Your focus rules are off now.")
        }
        else if (o.optLong("until", 0L) <= now) schedule(app, now + 60_000L)      // strict and the phone clock was moved: look again in a minute
    }

    /** After a restart: end an old session, or set the end alarm again. */
    fun onBoot(ctx: Context) {
        val app = ctx.applicationContext
        try { FocusService.resumeIfRunning(app) } catch (e: Throwable) { }
        val o = fresh(app)
        if (!o.optBoolean("on", false)) return
        if (due(o, System.currentTimeMillis())) stop(app) else schedule(app, o.optLong("until", 0L))
    }

    /** Do Not Disturb, "priority only": app notifications are silent, alarms and starred callers still get through. The old setting comes back after. */
    private fun dnd(ctx: Context, enable: Boolean) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!nm.isNotificationPolicyAccessGranted) return
            val p = sp(ctx)
            if (enable) {
                if (!p.contains(K_DND)) p.edit().putInt(K_DND, nm.currentInterruptionFilter).commit()
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else if (p.contains(K_DND)) {
                val prev = p.getInt(K_DND, NotificationManager.INTERRUPTION_FILTER_ALL)
                nm.setInterruptionFilter(if (prev in 1..4) prev else NotificationManager.INTERRUPTION_FILTER_ALL)
                p.edit().remove(K_DND).commit()
            }
        } catch (e: Throwable) { }
    }

    /** A heads-up notification that opens LearnVault (session finished / scheduled focus started). */
    fun post(ctx: Context, title: String, text: String) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (android.os.Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(android.app.NotificationChannel("lv_focus", "Focus session", NotificationManager.IMPORTANCE_HIGH))
            val open = PendingIntent.getActivity(ctx, 4411, ctx.packageManager.getLaunchIntentForPackage(ctx.packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val n = androidx.core.app.NotificationCompat.Builder(ctx, "lv_focus").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title).setContentText(text)
                .setContentIntent(open).setAutoCancel(true).setVibrate(longArrayOf(0, 300, 150, 300)).build()
            nm.notify(4411, n)
        } catch (e: Throwable) { }
    }

    /**
     * Count-up focus (Stopwatch): one quiet ongoing notification. While it runs, the PHONE draws the counting clock (a chronometer that starts at [base]),
     * so it stays right if the app is closed or killed. [base] = now minus the focused time so far. While paused or on a break there is no clock, only [text].
     * Pass on = false to remove it.
     */
    fun countNote(ctx: Context, on: Boolean, base: Long, text: String, running: Boolean) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!on) { nm.cancel(4415); return }
            if (android.os.Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(android.app.NotificationChannel("lv_focus_count", "Focus count-up", NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(ctx, 4415, ctx.packageManager.getLaunchIntentForPackage(ctx.packageName), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val b = androidx.core.app.NotificationCompat.Builder(ctx, "lv_focus_count").setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Focus: counting up").setContentText(text.take(80))
                .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).setCategory(androidx.core.app.NotificationCompat.CATEGORY_PROGRESS)
            if (running && base > 0L) b.setWhen(base).setShowWhen(true).setUsesChronometer(true) else b.setShowWhen(false).setUsesChronometer(false)
            nm.notify(4415, b.build())
        } catch (e: Throwable) { }
    }

    private fun pi(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, 4410, Intent(ctx, FocusEndReceiver::class.java).setAction(ACTION_END),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun schedule(ctx: Context, at: Long) {
        try { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at + 1000L, pi(ctx)) } catch (e: Throwable) { }
    }

    private fun cancel(ctx: Context) {
        try { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(ctx)) } catch (e: Throwable) { }
    }
}

/**
 * "Daily focus schedule": at the chosen time (on the chosen days) a focus session starts by itself, even when the app is closed.
 * It uses the rules saved with the schedule. Opening the app then shows the running session (the page reads [FocusGuard.status]).
 */
object FocusSched {
    private const val K = "focus_sched"
    private const val ACT = "app.learnvault.FOCUS_SCHED"

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    fun get(ctx: Context): JSONObject = try { JSONObject(sp(ctx).getString(K, "{}") ?: "{}") } catch (e: Throwable) { JSONObject() }

    /** json: {"on":b,"time":"HH:MM","days":[1..7 Mon=1],"mins":5..720,"strict":b,"yt":b,"uninst":b,"notif":b,"home":b,"qs":b}. Null when saved, else the text to show. */
    fun set(ctx: Context, json: String): String? {
        val app = ctx.applicationContext
        val n = try { JSONObject(json) } catch (e: Throwable) { return "bad data" }
        val t = n.optString("time", "").trim()
        val p = t.split(":")
        val h = p.getOrNull(0)?.trim()?.toIntOrNull()
        val m = p.getOrNull(1)?.trim()?.toIntOrNull()
        if (p.size != 2 || h == null || m == null || h !in 0..23 || m !in 0..59) return "Choose a start time."
        val mins = n.optInt("mins", 0)
        if (mins !in 5..720) return "Choose a length between 5 minutes and 12 hours."
        if (get(app).optBoolean("on", false) && get(app).optBoolean("strict", false) && FocusGuard.running(app)) return "A strict session is running. The schedule cannot be changed until it ends."
        val days = JSONArray()
        val a = n.optJSONArray("days")
        if (a != null) for (i in 0 until a.length()) { val d = a.optInt(i, 0); if (d in 1..7) days.put(d) }
        val o = JSONObject().put("on", n.optBoolean("on")).put("time", String.format(java.util.Locale.US, "%02d:%02d", h, m)).put("days", days).put("mins", mins)
            .put("strict", n.optBoolean("strict")).put("yt", n.optBoolean("yt")).put("uninst", false)
            .put("notif", n.optBoolean("notif")).put("home", n.optBoolean("home")).put("qs", n.optBoolean("qs"))
            .put("ytlist", n.optBoolean("ytlist")).put("weblist", n.optBoolean("weblist")).put("social", n.optBoolean("social")).put("fc", n.optBoolean("fc", true))
            .put("yhome", n.optBoolean("yhome")).put("multi", n.optBoolean("multi")).put("adult", n.optBoolean("adult"))
            .put("study", n.optBoolean("study")).put("allow", n.optJSONArray("allow") ?: JSONArray())
        sp(app).edit().putString(K, o.toString()).commit()
        scheduleNext(app)
        return null
    }

    private fun pi(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, 4412, Intent(ctx, FocusSchedReceiver::class.java).setAction(ACT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun disarm(ctx: Context) {
        try { (ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pi(ctx)) } catch (e: Throwable) { }
    }

    private fun arm(ctx: Context, at: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx)) }
        catch (e: Throwable) { try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(ctx)) } catch (x: Throwable) { } }
    }

    /** Sets the alarm for the next chosen day and time (also called after a reboot and after each run). */
    fun scheduleNext(ctx: Context) {
        val app = ctx.applicationContext
        disarm(app)
        val o = get(app)
        if (!o.optBoolean("on", false)) return
        val p = o.optString("time", "").split(":")
        val h = p.getOrNull(0)?.toIntOrNull() ?: return
        val m = p.getOrNull(1)?.toIntOrNull() ?: return
        val da = o.optJSONArray("days")
        val days = HashSet<Int>()
        if (da != null) for (i in 0 until da.length()) days.add(da.optInt(i))
        val now = System.currentTimeMillis()
        for (d in 0..7) {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, d)
            c.set(Calendar.HOUR_OF_DAY, h); c.set(Calendar.MINUTE, m); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            val dow = ((c.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1      // Mon=1 .. Sun=7
            if (c.timeInMillis > now + 1000L && (days.isEmpty() || days.contains(dow))) { arm(app, c.timeInMillis); return }
        }
    }

    /** The alarm: start the session with the saved rules, tell the learner, set the next alarm. */
    fun fire(ctx: Context) {
        val app = ctx.applicationContext
        val o = get(app)
        if (!o.optBoolean("on", false)) return
        if (!FocusGuard.running(app)) {
            val until = System.currentTimeMillis() + o.optInt("mins", 60) * 60_000L
            val r = JSONObject(o.toString()).put("until", until)
            if (FocusGuard.start(app, r.toString()) == null) FocusGuard.post(app, "Focus time", "Your scheduled focus session has started.")
        }
        scheduleNext(app)
    }
}

class FocusEndReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) { FocusGuard.expireIfDue(context) }
}

class FocusSchedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) { FocusSched.fire(context) }
}
