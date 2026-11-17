package app.learnvault

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.KeyguardManager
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

    private fun fix(o: JSONObject): JSONObject {
        if (o.optJSONObject("daily") == null) o.put("daily", JSONObject().put("from", "").put("to", "").put("days", JSONArray()))
        if (o.optJSONObject("reels") == null) o.put("reels", JSONObject().put("limit", 0).put("minutes", 0).put("count", 0).put("day", ""))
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
        if (now < o.optLong("pause_until", 0L)) return null
        if (o.optLong("duration_end", 0L) > now) return "duration"
        if (o.optLong("reel_until", 0L) > now) return "reels"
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
        val day = today()
        val count = if (r.optString("day") == day) r.optInt("count", 0) else 0
        val reason = reasonOf(o, now, cal)
        return JSONObject()
            .put("ok", true)
            .put("android9", Build.VERSION.SDK_INT >= 28)
            .put("accessibility", isAccessibilityOn(ctx))
            .put("reel_counting", reelCountingOn(ctx))
            .put("strict", o.optBoolean("strict", false))
            .put("paused_sec", maxOf(0L, (pauseUntil - now + 999) / 1000))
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
            .put("today", day)
            .put("how_to_stop", "Open LearnVault > Settings > Phone lock. In normal mode the 60 second stop button is in the notification. Strict mode has no stop button and refuses pause; turning it off needs typing STRICT, and turning any lock off needs typing STOP. Turning off LearnVault's accessibility service also stops the lock, and the app cannot prevent that.")
    }

    fun setDuration(ctx: Context, minutes: Int): String? {
        if (Build.VERSION.SDK_INT < 28) return "Phone lock needs Android 9 or newer"
        if (minutes !in 1..1440) return "minutes must be between 1 and 1440"
        synchronized(LOCK) {
            val o = read(ctx)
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
            val r = o.optJSONObject("reels")!!
            r.put("limit", limit); r.put("minutes", minutes); r.put("count", 0); r.put("day", today())
            o.put("pause_until", 0L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    /** part = duration, daily, reels or all. Strict mode is a separate choice and is not changed here. */
    fun clear(ctx: Context, part: String): String? {
        synchronized(LOCK) {
            val o = read(ctx)
            when (part.trim().lowercase()) {
                "duration" -> o.put("duration_end", 0L)
                "daily" -> o.put("daily", JSONObject().put("from", "").put("to", "").put("days", JSONArray()))
                "reels" -> {
                    o.put("reels", JSONObject().put("limit", 0).put("minutes", 0).put("count", 0).put("day", ""))
                    o.put("reel_until", 0L)   // a reel lock that is already running must stop too
                }
                else -> {
                    o.put("duration_end", 0L)
                    o.put("reel_until", 0L)
                    o.put("pause_until", 0L)
                    o.put("daily", JSONObject().put("from", "").put("to", "").put("days", JSONArray()))
                    o.put("reels", JSONObject().put("limit", 0).put("minutes", 0).put("count", 0).put("day", ""))
                }
            }
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    fun setStrict(ctx: Context, on: Boolean): String? {
        synchronized(LOCK) {
            val o = read(ctx)
            o.put("strict", on)
            if (on) o.put("pause_until", 0L)   // strict mode must not start during a 60 second pause
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

    /** The normal "stop now" button: no lock for 60 seconds, then it starts again by itself. Refused in strict mode. */
    fun pause(ctx: Context, seconds: Int = 60): String? {
        if (seconds !in 5..3600) return "Choose a pause between 5 seconds and 60 minutes"
        synchronized(LOCK) {
            val o = read(ctx)
            if (o.optBoolean("strict", false)) return "Strict mode is on. The 60 second stop is turned off; turn strict mode off in Settings > Phone lock by typing STRICT first."
            o.put("pause_until", System.currentTimeMillis() + seconds * 1000L)
            write(ctx, o)
        }
        changed(ctx)
        return null
    }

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
            if (lastTries.size >= 3) return false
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
        if (isSafe(pkg)) return false
        synchronized(lastTries) {
            if (lastTries.size >= 3) return false
            lastTries.addLast(now)
        }
        val ok = try {
            service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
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

    /** Emergency / dialer / clock alarm / keyguard / Settings / LearnVault are never locked. */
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
    }

    private fun hint(o: JSONObject): String =
        if (o.optBoolean("strict", false)) " Strict mode: tap here to open LearnVault > Settings > Phone lock." else " Tap here to open LearnVault and stop it."

    fun refreshNotification(ctx: Context) {
        val now = System.currentTimeMillis()
        val o = synchronized(LOCK) { read(ctx) }
        val pause = o.optLong("pause_until", 0L) - now
        val reason = reasonOf(o, now, Calendar.getInstance())
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (reason == null && pause <= 0) {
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
        if (pause > 0) {
            title = "Phone lock paused"
            text = "Paused for " + ((pause + 999) / 1000) + " seconds. It starts again by itself."
        } else {
            title = if (o.optBoolean("strict", false)) "Phone lock is on (strict)" else "Phone lock is on"
            text = when (reason) {
                "duration" -> "The timer is running. Each time you unlock, the phone locks again." + hint(o)
                "reels" -> "Reel limit reached: locked for " + r.optInt("minutes", 30) + " minutes." + hint(o)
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
        if (!o.optBoolean("strict", false)) {
            val stop = PendingIntent.getBroadcast(
                ctx, 4302, Intent(ctx, LockStopReceiver::class.java).setAction("app.learnvault.LOCK_STOP"),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            b.addAction(0, "Stop 60 sec", stop)
        }
        try { nm.notify(NID, b.build()); shown = true } catch (e: Exception) { }
    }
}

/** "Stop now" from the phone-lock notification. It only pauses for 60 seconds. */
class LockStopReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context?, i: Intent?) {
        c ?: return
        StudyLock.pause(c)
    }
}
