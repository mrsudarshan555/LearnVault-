package app.learnvault

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.media.AudioManager
import android.os.PowerManager
import android.view.accessibility.AccessibilityManager
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Calendar
import java.util.Locale

/**
 * Phone lock: three kinds of rule.
 *  - duration: lock right now, until the timer ends.
 *  - daily: lock every time the screen is unlocked inside the chosen time window (days are 1=Mon..7=Sun).
 *  - reels: after N reels counted today, lock for M minutes.
 * It only *asks* the accessibility service to lock. It never uses screen timeout and never uses Device Admin.
 * Emergency calls, the dialer, clock alarms, the system keyguard, Settings and LearnVault itself are never locked.
 */
object StudyLock {
    const val ACTION_CHECK = "app.learnvault.LOCK_CHECK"
    private const val KEY = "study_lock"
    private const val CHANNEL = "lv_lock"
    private const val NID = 4301
    private const val PAUSE_MS = 60_000L
    private val LOCK = Any()
    /** True while our notification may be showing. Starts true so a stale one left by a killed process is cleaned once. */
    @Volatile private var shown = true

    private fun sp(ctx: Context) = ctx.getSharedPreferences("lv_native", Context.MODE_PRIVATE)

    private fun empty(): JSONObject = JSONObject()
        .put("strict", false)
        .put("duration_end", 0L)
        .put("reel_until", 0L)
        .put("pause_until", 0L)
        .put("daily", JSONObject().put("from", "").put("to", "").put("days", JSONArray()))
        .put("reels", JSONObject().put("limit", 0).put("minutes", 0).put("count", 0).put("day", ""))
        .put("waste_until", 0L)
        .put("waste", JSONObject().put("limit", 0).put("minutes", 0).put("acc", 0L).put("day", ""))

    private fun fix(o: JSONObject): JSONObject {
        if (o.optJSONObject("daily") == null) o.put("daily", JSONObject().put("from", "").put("to", "").put("days", JSONArray()))
        if (o.optJSONObject("reels") == null) o.put("reels", JSONObject().put("limit", 0).put("minutes", 0).put("count", 0).put("day", ""))
        if (o.optJSONObject("waste") == null) o.put("waste", JSONObject().put("limit", 0).put("minutes", 0).put("acc", 0L).put("day", ""))
        val d = o.optJSONObject("daily")!!
        if (d.optJSONArray("days") == null) d.put("days", JSONArray())
        return o
    }

    private fun read(ctx: Context): JSONObject = try {
        fix(JSONObject(sp(ctx).getString(KEY, "{}") ?: "{}"))
    } catch (e: Exception) { empty() }

    private fun write(ctx: Context, o: JSONObject) {
        try { sp(ctx).edit().putString(KEY, o.toString()).commit() } catch (e: Exception) { }
    }

    private fun minutesOf(t: String): Int = try {
        val p = t.trim().split(":")
        val h = p[0].toInt(); val m = p[1].toInt()
        if (h in 0..23 && m in 0..59) h * 60 + m else -1
    } catch (e: Exception) { -1 }

    private fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date())

    private fun dayOfWeek(cal: Calendar): Int = ((cal.get(Calendar.DAY_OF_WEEK) + 5) % 7) + 1   // Mon=1 .. Sun=7

    private fun daysOf(d: JSONObject): IntArray {
        val a = d.optJSONArray("days") ?: return IntArray(0)
        val out = ArrayList<Int>()
        for (i in 0 until a.length()) { val n = a.optInt(i, 0); if (n in 1..7 && !out.contains(n)) out.add(n) }
        return out.toIntArray()
    }

    private fun dailyActive(d: JSONObject?, now: Calendar): Boolean {
        d ?: return false
        val from = minutesOf(d.optString("from")); val to = minutesOf(d.optString("to"))
        if (from < 0 || to < 0 || from == to) return false
        val days = daysOf(d)
        val nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        fun allowed(c: Calendar) = days.isEmpty() || days.contains(dayOfWeek(c))
        return if (from < to) {
            nowMin >= from && nowMin < to && allowed(now)
        } else {
            if (nowMin >= from) allowed(now)
            else if (nowMin < to) {
                val y = now.clone() as Calendar
                y.add(Calendar.DAY_OF_YEAR, -1)
                allowed(y)
            } else false
        }
    }

    private fun reasonOf(o: JSONObject, now: Long, cal: Calendar): String? {
        // (an old saved "pause" is ignored: there is no stop any more)
        if (o.optLong("duration_end", 0L) > now) return "duration"
        if (o.optLong("reel_until", 0L) > now) return "reels"
        if (o.optLong("waste_until", 0L) > now) return "waste"
        if (dailyActive(o.optJSONObject("daily"), cal)) return "daily"
        return null
    }

    /**
     * Is LearnVault's Accessibility service switched on? Three ways, any one is enough, because some phones
     * (Oppo/ColorOS, Xiaomi, Vivo) do not list the service in AccessibilityManager right away:
     * the service says it is connected, or the system setting names it, or AccessibilityManager lists it.
     */
    fun isAccessibilityOn(ctx: Context): Boolean {
        if (ReelWatcher.connected) return true
        try {
            val on = android.provider.Settings.Secure.getInt(ctx.contentResolver, android.provider.Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
            val s = android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: ""
            if (on && s.split(':').any {
                    val c = android.content.ComponentName.unflattenFromString(it.trim())
                    c != null && c.packageName == ctx.packageName && c.className.endsWith("ReelWatcher")
                }) return true
        } catch (e: Exception) { }
        return try {
            val am = ctx.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { it.resolveInfo?.serviceInfo?.packageName == ctx.packageName }
        } catch (e: Exception) { false }
    }

    /** The reel rule counts only while tracking is on and reels are tracked (the two switches ReelWatcher checks). */
    private fun reelCountingOn(ctx: Context): Boolean = try {
        val st = Store(ctx); st.trkReels && st.watch
    } catch (e: Throwable) { false }

    /** What the Settings page and the AI read. */
    fun status(ctx: Context): JSONObject {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        val o = synchronized(LOCK) { read(ctx) }
        val durEnd = o.optLong("duration_end", 0L)
        val reelUntil = o.optLong("reel_until", 0L)
        val pauseUntil = o.optLong("pause_until", 0L)
        val d = o.optJSONObject("daily") ?: JSONObject()
        val r = o.optJSONObject("reels") ?: JSONObject()
        val reelsOn = r.optInt("limit", 0) > 0 && r.optInt("minutes", 0) > 0
        val w = o.optJSONObject("waste") ?: JSONObject()
        val wasteOn = w.optInt("limit", 0) > 0 && w.optInt("minutes", 0) > 0
        val wasteUsedMs = (if (w.optString("day") == today()) w.optLong("acc", 0L) else 0L) + synchronized(wasteLock) { wastePending }
        val day = today()
        val count = if (r.optString("day") == day) r.optInt("count", 0) else 0
        val reason = reasonOf(o, now, cal)
        val sa = o.optLong("stop_at", 0L)
        val stopWait = if (sa > 0L && reason != null && now - sa < STOP_WAIT_MS + STOP_OPEN_MS) Math.max(0L, (sa + STOP_WAIT_MS - now + 999L) / 1000L) else -1L
        return JSONObject()
            .put("ok", true)
            .put("android9", Build.VERSION.SDK_INT >= 28)
            .put("accessibility", isAccessibilityOn(ctx))
            .put("reel_counting", reelCountingOn(ctx))
            .put("strict", true)
            .put("admin", isAdminActive(ctx))
            .put("allow_calls", allowCalls(o))
            .put("call_perms", LockCall.hasPerms(ctx))
            .put("overlay", Build.VERSION.SDK_INT < 23 || android.provider.Settings.canDrawOverlays(ctx))
            .put("active_until", activeUntil(o, now, cal))
            .put("strict_busy", strictBusy(o) ?: "")
            .put("stop_wait", stopWait)
            .put("paused_sec", 0)
            .put("active", reason != null)
            .put("reason", reason ?: "")
            .put("duration", JSONObject()
                .put("on", durEnd > now)
                .put("minutes_left", if (durEnd > now) (durEnd - now + 59_999) / 60_000 else 0)
                .put("end", durEnd))
            .put("daily", JSONObject()
                .put("on", minutesOf(d.optString("from")) >= 0 && minutesOf(d.optString("to")) >= 0 && d.optString("from") != d.optString("to"))
                .put("from", d.optString("from"))
                .put("to", d.optString("to"))
                .put("days", JSONArray(daysOf(d).toList())))
            .put("reels", JSONObject()
                .put("on", reelsOn)
                .put("limit", r.optInt("limit", 0))
                .put("minutes", r.optInt("minutes", 0))
                .put("count", count)
                .put("until", reelUntil))
            .put("waste", JSONObject()
                .put("on", wasteOn)
                .put("limit", w.optInt("limit", 0))
                .put("minutes", w.optInt("minutes", 0))
                .put("used_min", wasteUsedMs / 60_000L)
                .put("until", o.optLong("waste_until", 0L)))
            .put("today", day)
            .put("how_to_stop", "A lock runs until its time is over. You can always stop it: tap \"I need to stop this lock\" in LearnVault > Settings > Phone lock, wait 2 minutes and confirm. To call someone urgently, press the power button and tell the AI on the lock screen.")
    }

    fun setDuration(ctx: Context, minutes: Int): String? {
        if (Build.VERSION.SDK_INT < 28) return "Phone lock needs Android 9 or newer"
        if (minutes !in 1..1440) return "minutes must be between 1 and 1440"
        synchronized(LOCK) {
            val o = read(ctx)
            strictBusy(o)?.let { return it }
            o.put("duration_end", System.currentTimeMillis() + minutes * 60_000L)
            o.put("pause_until", 0L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    /** "Lock now for" with the learner's own length: days, hours, minutes and seconds added up (10 seconds to 366 days). */
    fun setDurationSeconds(ctx: Context, seconds: Long): String? {
        if (Build.VERSION.SDK_INT < 28) return "Phone lock needs Android 9 or newer"
        if (seconds < 10L || seconds > 366L * 86_400L) return "Choose a time between 10 seconds and 366 days"
        synchronized(LOCK) {
            val o = read(ctx)
            strictBusy(o)?.let { return it }
            o.put("duration_end", System.currentTimeMillis() + seconds * 1000L)
            o.put("pause_until", 0L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    fun setDaily(ctx: Context, from: String, to: String, daysCsv: String): String? {
        if (Build.VERSION.SDK_INT < 28) return "Phone lock needs Android 9 or newer"
        val f = minutesOf(from); val t = minutesOf(to)
        if (f < 0 || t < 0) return "times must look like 18:00"
        if (f == t) return "start and end time cannot be the same"
        val days = daysCsv.split(",", " ").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.distinct()
        synchronized(LOCK) {
            val o = read(ctx)
            strictBusy(o)?.let { return it }
            val d = o.optJSONObject("daily")!!
            d.put("from", from.trim()); d.put("to", to.trim()); d.put("days", JSONArray(days))
            o.put("pause_until", 0L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    fun setReels(ctx: Context, limit: Int, minutes: Int): String? {
        if (Build.VERSION.SDK_INT < 28) return "Phone lock needs Android 9 or newer"
        if (limit !in 1..500) return "limit must be between 1 and 500 reels"
        if (minutes !in 1..1440) return "lock minutes must be between 1 and 1440"
        synchronized(LOCK) {
            val o = read(ctx)
            strictBusy(o)?.let { return it }
            val r = o.optJSONObject("reels")!!
            r.put("limit", limit); r.put("minutes", minutes); r.put("count", 0); r.put("day", today())
            o.put("pause_until", 0L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    /** "Useless minutes" rule: after [limitMin] minutes of watching things that are not for the goal in a day, lock for [minutes]. */
    fun setWaste(ctx: Context, limitMin: Int, minutes: Int): String? {
        if (Build.VERSION.SDK_INT < 28) return "Phone lock needs Android 9 or newer"
        if (limitMin !in 1..600) return "useless minutes must be between 1 and 600"
        if (minutes !in 1..1440) return "lock minutes must be between 1 and 1440"
        synchronized(wasteLock) { wastePending = 0L }
        synchronized(LOCK) {
            val o = read(ctx)
            strictBusy(o)?.let { return it }
            val w = o.optJSONObject("waste")!!
            w.put("limit", limitMin); w.put("minutes", minutes); w.put("acc", 0L); w.put("day", today())
            o.put("pause_until", 0L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    private val wasteLock = Any()
    private var wastePending = 0L

    /** The goal guard saw [ms] of watching that is not for the goal. Written to disk about every second, so the lock starts the moment the limit is passed. */
    fun wasteTick(ctx: Context, ms: Long) {
        if (ms <= 0L) return
        val flush: Long
        synchronized(wasteLock) {
            wastePending += ms
            if (wastePending < 1_000L) return
            flush = wastePending; wastePending = 0L
        }
        var triggered = false
        synchronized(LOCK) {
            val o = read(ctx)
            val w = o.optJSONObject("waste") ?: return
            val limit = w.optInt("limit", 0); val mins = w.optInt("minutes", 0)
            if (limit <= 0 || mins <= 0) return
            val now = System.currentTimeMillis()
            if (now < o.optLong("waste_until", 0L)) return          // already locked
            val day = today()
            if (w.optString("day") != day) { w.put("day", day); w.put("acc", 0L) }
            val acc = w.optLong("acc", 0L) + flush
            if (acc >= limit * 60_000L) {
                o.put("waste_until", now + mins.coerceIn(1, 1440) * 60_000L)
                w.put("acc", 0L)
                triggered = true
            } else w.put("acc", acc)
            write(ctx, o)
        }
        if (triggered) changed(ctx)
    }

    /** part = duration, daily, reels, waste or all. Strict mode is a separate choice and is not changed here. */
    fun clear(ctx: Context, part: String): String? {
        synchronized(LOCK) {
            val o = read(ctx)
            strictBusy(o)?.let { return it }
            when (part.trim().lowercase()) {
                "duration" -> o.put("duration_end", 0L)
                "daily" -> o.put("daily", JSONObject().put("from", "").put("to", "").put("days", JSONArray()))
                "reels" -> {
                    o.put("reels", JSONObject().put("limit", 0).put("minutes", 0).put("count", 0).put("day", ""))
                    o.put("reel_until", 0L)   // a reel lock that is already running must stop too
                }
                "waste" -> {
                    o.put("waste", JSONObject().put("limit", 0).put("minutes", 0).put("acc", 0L).put("day", ""))
                    o.put("waste_until", 0L)
                }
                else -> {
                    o.put("duration_end", 0L)
                    o.put("reel_until", 0L)
                    o.put("waste_until", 0L)
                    o.put("waste", JSONObject().put("limit", 0).put("minutes", 0).put("acc", 0L).put("day", ""))
                    o.put("pause_until", 0L)
                    o.put("daily", JSONObject().put("from", "").put("to", "").put("days", JSONArray()))
                    o.put("reels", JSONObject().put("limit", 0).put("minutes", 0).put("count", 0).put("day", ""))
                }
            }
            o.put("stop_at", 0L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    /** Strict lock is always on now. It cannot be switched off; asking to switch it on only checks Device admin. */
    fun setStrict(ctx: Context, on: Boolean): String? {
        if (!on) return "Strict lock is always on. It cannot be turned off."
        if (!isAdminActive(ctx)) return "Turn on Device admin first. Strict lock needs it so the phone can lock at once after each unlock."
        return null
    }

    /** The 60 second stop is gone: a lock runs until its time is over. (Kept so old callers get a clear answer.) */
    @Suppress("UNUSED_PARAMETER")
    fun pause(ctx: Context, seconds: Int = 60): String? =
        "There is no stop button any more. A lock runs until its time is over. If you must call someone, use the AI on the lock screen."

    /**
     * One new reel was counted. Returns true when this reel reached the limit and a lock was started.
     * The count is kept per day; it goes back to zero after each lock so the next N reels can lock again.
     */
    fun reelSeen(ctx: Context): Boolean {
        var triggered = false
        synchronized(LOCK) {
            val o = read(ctx)
            val r = o.optJSONObject("reels")!!
            val limit = r.optInt("limit", 0)
            if (limit <= 0 || r.optInt("minutes", 0) <= 0) return false
            val day = today()
            if (r.optString("day") != day) { r.put("day", day); r.put("count", 0) }
            var c = r.optInt("count", 0) + 1
            if (c >= limit) {
                val mins = r.optInt("minutes", 30).coerceIn(1, 1440)
                o.put("reel_until", System.currentTimeMillis() + mins * 60_000L)
                c = 0
                triggered = true
            }
            r.put("count", c)
            write(ctx, o)
        }
        if (triggered) changed(ctx)
        return triggered
    }

    /** True when a rule is on right now (pause is respected). */
    fun activeNow(ctx: Context): Boolean {
        val now = System.currentTimeMillis()
        return synchronized(LOCK) { reasonOf(read(ctx), now, Calendar.getInstance()) != null }
    }

    // ---------------- device admin: fast lock + uninstall protection ----------------

    private fun adminName(ctx: Context) = ComponentName(ctx, LvAdmin::class.java)

    fun isAdminActive(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager)?.isAdminActive(adminName(ctx)) == true
    } catch (e: Throwable) { false }

    /** Locks the screen at once through the device admin. False when the admin is not on. */
    private fun adminLock(ctx: Context): Boolean = try {
        val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        if (dpm != null && dpm.isAdminActive(adminName(ctx))) { dpm.lockNow(); true } else false
    } catch (e: Throwable) { false }

    /** The text Android shows when someone tries to turn the device admin off. */
    fun adminWarning(ctx: Context): String {
        val o = synchronized(LOCK) { read(ctx) }
        val running = true && reasonOf(o, System.currentTimeMillis(), Calendar.getInstance()) != null
        return if (running) "A STRICT phone lock is running right now. If you turn this off, the phone stops locking."
        else "Without this the phone lock cannot lock at once. Really turn it off?"
    }

    /** True when at least one lock rule is set (running now or waiting for its time). The lock service runs only then. */
    fun hasAnyRule(ctx: Context): Boolean {
        val o = synchronized(LOCK) { read(ctx) }
        val now = System.currentTimeMillis()
        val d = o.optJSONObject("daily"); val r = o.optJSONObject("reels"); val w = o.optJSONObject("waste")
        val dailyOn = d != null && minutesOf(d.optString("from")) >= 0 && minutesOf(d.optString("to")) >= 0 && d.optString("from") != d.optString("to")
        val reelsOn = r != null && r.optInt("limit", 0) > 0 && r.optInt("minutes", 0) > 0
        val wasteOn = w != null && w.optInt("limit", 0) > 0 && w.optInt("minutes", 0) > 0
        return o.optLong("duration_end", 0L) > now || o.optLong("reel_until", 0L) > now || o.optLong("waste_until", 0L) > now || dailyOn || reelsOn || wasteOn
    }

    /** When the lock that is on right now ends (the latest of the rules that are on), or 0. */
    private fun activeUntil(o: JSONObject, now: Long, cal: Calendar): Long {
        var end = 0L
        for (k in arrayOf("duration_end", "reel_until", "waste_until")) { val v = o.optLong(k, 0L); if (v > now && v > end) end = v }
        val d = o.optJSONObject("daily")
        if (dailyActive(d, cal) && d != null) {
            val from = minutesOf(d.optString("from")); val to = minutesOf(d.optString("to"))
            val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
            val c = cal.clone() as Calendar
            c.set(Calendar.HOUR_OF_DAY, to / 60); c.set(Calendar.MINUTE, to % 60); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
            if (from > to && nowMin >= from) c.add(Calendar.DAY_OF_YEAR, 1)    // a window that runs past midnight ends tomorrow
            if (c.timeInMillis > end) end = c.timeInMillis
        }
        return end
    }

    /**
     * A strict lock that is running cannot be changed, paused, shortened or turned off until it ends. Returns the text to show, or null.
     * (Outside its running time, strict mode can be changed again.)
     */
    /** Stopping a running lock is never impossible: ask, wait 2 minutes, then confirm within 10 minutes. */
    private const val STOP_WAIT_MS = 120_000L
    private const val STOP_OPEN_MS = 600_000L

    /** Step 1: starts the wait. Returns null when started (or already waiting), else the text to show. */
    fun stopAsk(ctx: Context): String? {
        val now = System.currentTimeMillis()
        synchronized(LOCK) {
            val o = read(ctx)
            if (reasonOf(o, now, Calendar.getInstance()) == null) return "No lock is running."
            val sa = o.optLong("stop_at", 0L)
            if (sa > 0L && now - sa < STOP_WAIT_MS + STOP_OPEN_MS) return null
            o.put("stop_at", now)
            write(ctx, o)
        }
        return null
    }

    fun stopCancel(ctx: Context) {
        synchronized(LOCK) { val o = read(ctx); o.put("stop_at", 0L); write(ctx, o) }
    }

    private fun strictBusy(o: JSONObject): String? {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance()
        if (reasonOf(o, now, cal) == null) return null
        val sa = o.optLong("stop_at", 0L)
        if (sa > 0L && now - sa >= STOP_WAIT_MS && now - sa < STOP_WAIT_MS + STOP_OPEN_MS) return null   // the wait is over: it may be turned off
        val until = activeUntil(o, now, cal)
        val t = if (until > now) " until " + SimpleDateFormat("d MMM, HH:mm", Locale.US).format(Date(until)) else ""
        return "Strict lock is running$t. To stop it, tap \"I need to stop this lock\", wait 2 minutes, then confirm."
    }

    private var lastFast = 0L
    private var lastHelper = 0L

    /**
     * While a lock is on and the lock screen is showing, put the "ask the AI to call someone" screen over it (no unlock needed).
     * Needs "Display over other apps" for LearnVault; without it Android refuses to start a screen from the background.
     */
    fun showHelper(ctx: Context): Boolean {
        val now = System.currentTimeMillis()
        val o = synchronized(LOCK) { read(ctx) }
        if (reasonOf(o, now, Calendar.getInstance()) == null) return false
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        if (!pm.isInteractive) return false
        if (AlarmService.active || inCallOrRinging(ctx)) return false
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked != true) return false
        if (LockAskActivity.showing || now - lastHelper < 1500L) return false
        lastHelper = now
        return try {
            ctx.startActivity(Intent(ctx, LockAskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            true
        } catch (e: Throwable) { RLog.add("lock screen helper could not open: " + (e.message ?: "")); false }
    }

    /**
     * The quick lock, used by the lock service right after an unlock: no waiting, no accessibility round trip.
     * Strict mode locks whatever is on screen except a call, the dialer, an emergency screen and a ringing alarm.
     * Normal mode also leaves LearnVault, Settings and the other safe screens alone when the accessibility service can see them.
     */
    fun fastLock(ctx: Context, justUnlocked: Boolean): Boolean {
        val now = System.currentTimeMillis()
        val o = synchronized(LOCK) { read(ctx) }
        val reason = reasonOf(o, now, Calendar.getInstance()) ?: return false
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        if (!pm.isInteractive) return false
        if (inCallOrRinging(ctx)) return false
        if (AlarmService.active) return false                              // a ringing alarm must be stoppable
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) return false
        val strict = true
        var front = try { ReelWatcher.frontPkg() } catch (e: Throwable) { "" }
        if (justUnlocked && front.lowercase(Locale.US) == "com.android.systemui") front = ""    // unlock animation: it is the home screen
        if (front.isNotEmpty() && (if (strict) isSafeStrict(front, allowCalls(o)) else isSafe(front))) return false
        if (now - lastFast < 70L) return false                            // one command, then give the keyguard a moment
        lastFast = now
        val ok = adminLock(ctx)
        if (ok) RLog.add("phone lock (admin): $reason" + (if (strict) " (strict)" else "") + " | " + front.ifEmpty { "home" })
        return ok
    }

    /** A harmless throttle so a burst of accessibility events cannot send more than 3 lock commands a second. */
    private val lastTries = ArrayDeque<Long>()
    @Volatile private var lastRefresh = 0L

    /**
     * Asks the accessibility service to lock the phone, if a rule is on, the screen is really unlocked, and the app in front is safe.
     * When [fallbackPkg] is given and the active window cannot be read, it is used to decide whether the app is safe.
     */
    fun lockNow(service: AccessibilityService, fallbackPkg: String = "", justUnlocked: Boolean = false): Boolean {
        if (Build.VERSION.SDK_INT < 28) return false
        val now = System.currentTimeMillis()
        synchronized(lastTries) {
            while (lastTries.isNotEmpty() && now - lastTries.first() > 1000) lastTries.removeFirst()
            if (lastTries.size >= 8) return false
        }
        val cal = Calendar.getInstance()
        val o = synchronized(LOCK) { read(service) }
        val reason = reasonOf(o, now, cal)
        if (now - lastRefresh > 2000) { lastRefresh = now; refreshNotification(service) }
        if (reason == null) return false
        val pm = service.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        if (!pm.isInteractive) return false
        if (inCallOrRinging(service)) return false
        val km = service.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isKeyguardLocked == true) return false
        val front = try { service.rootInActiveWindow?.packageName?.toString() } catch (e: Throwable) { null }
        var pkg = (front?.takeIf { it.isNotBlank() } ?: fallbackPkg).trim()
        // Right after an unlock the front window is often still system UI (unlock animation) or cannot be read yet.
        // The keyguard is already gone (checked above), so that is the home screen: use the last real app, or lock anyway.
        if (justUnlocked && (pkg.isEmpty() || pkg.lowercase(Locale.US) == "com.android.systemui")) {
            val fb = fallbackPkg.trim()
            pkg = if (fb.isNotEmpty() && fb.lowercase(Locale.US) != "com.android.systemui") fb else "home-after-unlock"
        }
        if (pkg.isEmpty()) return false
        if (if (true) isSafeStrict(pkg, allowCalls(o)) else isSafe(pkg)) return false
        synchronized(lastTries) {
            if (lastTries.size >= 8) return false
            lastTries.addLast(now)
        }
        val ok = try {
            adminLock(service) || service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        } catch (e: Throwable) { false }
        if (ok) {
            RLog.add("phone lock: $reason | $pkg")
            refreshNotification(service)
        }
        return ok
    }

    /** A call is ringing or going on (normal call, call screening, WhatsApp-style call): never lock then. */
    private fun inCallOrRinging(ctx: Context): Boolean = try {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val m = am?.mode ?: AudioManager.MODE_NORMAL
        m == AudioManager.MODE_RINGTONE || m == AudioManager.MODE_IN_CALL ||
            m == AudioManager.MODE_IN_COMMUNICATION || m == AudioManager.MODE_CALL_SCREENING
    } catch (e: Throwable) { false }

    /**
     * Strict mode: only a call, the dialer, an emergency screen and the clock alarm stay open.
     * Settings, LearnVault, the app installer and the home screen are locked like everything else.
     */
    private fun isSafeStrict(pkg: String, allowCalls: Boolean): Boolean {
        val p = pkg.lowercase(Locale.US)
        // a call that is ringing or running, an emergency screen and the clock alarm are always open
        if (p == "com.android.incallui" || p == "com.android.emergency") return true
        if (p.contains("incall") || p.contains("telecom") || p.contains("emergency") || p.contains("deskclock") || p.contains("alarmclock")) return true
        if (!allowCalls) return false
        // "Keep calls open": the Phone and Contacts apps are not locked
        if (p == "com.android.phone" || p == "com.android.contacts") return true
        if (p.endsWith(".dialer") || p.endsWith(".phone")) return true
        return p.contains("dialer") || p.contains("contacts")
    }

    /** Option "Keep calls open" (on by default): the Phone and Contacts apps stay open in strict mode. */
    private fun allowCalls(o: JSONObject): Boolean = o.optBoolean("allow_calls", true)

    /** Turns "Keep calls open" on or off. Turning it ON while a strict lock runs would loosen it, so that is refused; OFF is always fine. */
    fun setAllowCalls(ctx: Context, on: Boolean): String? {
        synchronized(LOCK) {
            val o = read(ctx)
            if (on) strictBusy(o)?.let { return it }
            o.put("allow_calls", on)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    /** Emergency / dialer / clock alarm / keyguard / Settings / LearnVault are never locked (normal mode). */
    private fun isSafe(pkg: String): Boolean {
        val p = pkg.lowercase(Locale.US)
        if (p == "app.learnvault" || p == "com.android.systemui" || p == "com.android.settings" || p == "com.android.phone") return true
        if (p == "com.android.contacts" || p == "com.android.incallui" || p == "com.android.emergency") return true   // dialer on Oppo / Realme / Xiaomi and others
        if (p.endsWith(".packageinstaller") || p.endsWith(".permissioncontroller")) return true                     // uninstall and permission screens
        if (p.endsWith(".dialer") || p.endsWith(".phone")) return true
        return p.contains("dialer") || p.contains("incall") || p.contains("telecom") || p.contains("emergency") ||
            p.contains("deskclock") || p.contains("alarmclock") || p.contains("keyguard") || p.contains("clock")
    }

    /** Called after every change, so the service checks at once. */
    private fun changed(ctx: Context) {
        refreshNotification(ctx)
        try { ctx.sendBroadcast(Intent(ACTION_CHECK).setPackage(ctx.packageName)) } catch (e: Exception) { }
        try { LockService.sync(ctx) } catch (e: Throwable) { }
    }

    private fun hint(o: JSONObject): String =
        if (true) " Strict: it cannot be stopped. Need a call? Tap Call." else " Need a call? Tap Call."

    fun refreshNotification(ctx: Context) {
        val now = System.currentTimeMillis()
        val o = synchronized(LOCK) { read(ctx) }
        val reason = reasonOf(o, now, Calendar.getInstance())
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (reason == null) {
            if (shown) { try { nm.cancel(NID) } catch (e: Exception) { }; shown = false }
            return
        }
        if (Build.VERSION.SDK_INT >= 26) {
            try { nm.createNotificationChannel(NotificationChannel(CHANNEL, "Phone lock", NotificationManager.IMPORTANCE_LOW)) } catch (e: Exception) { }
        }
        val d = o.optJSONObject("daily") ?: JSONObject()
        val r = o.optJSONObject("reels") ?: JSONObject()
        val title: String
        val text: String
        run {
            title = if (true) "Phone lock is on (strict)" else "Phone lock is on"
            text = when (reason) {
                "duration" -> "The timer is running. Each time you unlock, the phone locks again." + hint(o)
                "reels" -> "Reel limit reached: locked for " + r.optInt("minutes", 30) + " minutes." + hint(o)
                "waste" -> "Too much time on things that are not for your goal: locked for " + (o.optJSONObject("waste")?.optInt("minutes", 30) ?: 30) + " minutes." + hint(o)
                else -> "Daily " + d.optString("from") + " to " + d.optString("to") + ". Each unlock locks the phone again." + hint(o)
            }
        }
        val open = PendingIntent.getActivity(
            ctx, 4303, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)   // readable on the lock screen: the way back to Settings / the stop button
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setContentIntent(open)
        // no stop button: the only action is the AI call screen
        val ask = PendingIntent.getActivity(
            ctx, 4302, Intent(ctx, LockAskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        b.addAction(0, "Call (ask the AI)", ask)
        try { nm.notify(NID, b.build()); shown = true } catch (e: Exception) { }
    }
}

/** Old "Stop 60 sec" button of earlier versions. It is gone and this does nothing; the class stays so an old notification cannot crash. */
class LockStopReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context?, i: Intent?) { }
}
