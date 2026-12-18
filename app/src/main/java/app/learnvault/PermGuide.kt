package app.learnvault

import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/**
 * Every time LearnVault sends the learner to an Android permission page, this does two things:
 * 1) opens the MOST DIRECT page that phone knows (the toggle page of LearnVault itself, not a long list), and
 * 2) shows a small guide on top of that page that says exactly what to tap and switch ON, and rings the LearnVault row
 *    when the accessibility service is already running. It goes away by itself when the permission is granted.
 * All three activities call [prepare] from startActivityForResult, so every existing button gets this without changes.
 */
object PermGuide {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var banner: View? = null
    @Volatile private var token = 0

    fun kindOf(i: Intent): String? = when (i.action) {
        Settings.ACTION_ACCESSIBILITY_SETTINGS, "android.settings.ACCESSIBILITY_DETAILS_SETTINGS" -> "access"
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION -> "overlay"
        Settings.ACTION_USAGE_ACCESS_SETTINGS -> "usage"
        Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS -> "dnd"
        Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS -> "battery"
        Settings.ACTION_APP_NOTIFICATION_SETTINGS -> "notif"
        else -> if (Build.VERSION.SDK_INT >= 31 && i.action == Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM) "exact" else null
    }

    private fun steps(kind: String): List<String> = when (kind) {
        "access" -> listOf("Tap \"LearnVault\" (it can be under Downloaded apps or Installed services)", "Switch the toggle ON", "Tap Allow, then press Back")
        "overlay" -> listOf("Switch ON \"Allow display over other apps\" for LearnVault", "Press Back")
        "usage" -> listOf("Tap \"LearnVault\" if you see a list", "Switch ON \"Permit usage access\"", "Press Back")
        "dnd" -> listOf("Tap \"LearnVault\" if you see a list", "Switch ON the toggle", "Press Back")
        "exact" -> listOf("Switch ON \"Allow setting alarms and reminders\"", "Press Back")
        "battery" -> listOf("Find \"LearnVault\"", "Choose \"Unrestricted\" or \"Don't optimise\"", "Press Back")
        "notif" -> listOf("Switch ON \"Allow notifications\"", "Press Back")
        else -> emptyList()
    }

    private fun granted(c: Context, kind: String): Boolean = try {
        when (kind) {
            "access" -> ScreenExplain.accessibilitySwitchOn(c)
            "overlay" -> Settings.canDrawOverlays(c)
            "usage" -> {
                val ops = c.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
                @Suppress("DEPRECATION") val m = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), c.packageName)
                m == AppOpsManager.MODE_ALLOWED
            }
            "dnd" -> (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).isNotificationPolicyAccessGranted
            "notif" -> androidx.core.app.NotificationManagerCompat.from(c).areNotificationsEnabled()
            "exact" -> if (Build.VERSION.SDK_INT >= 31) (c.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).canScheduleExactAlarms() else true
            "battery" -> if (Build.VERSION.SDK_INT >= 23) (c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(c.packageName) else true
            else -> false
        }
    } catch (_: Throwable) { false }

    private fun resolves(c: Context, i: Intent) = try { i.resolveActivity(c.packageManager) != null } catch (_: Throwable) { false }

    /** Returns the most direct intent for what was asked (the same intent when nothing better is known) and starts the on-page guide. */
    fun prepare(c: Context, intent: Intent): Intent {
        val kind = kindOf(intent) ?: return intent
        var out = intent
        try {
            val pkg = c.packageName
            when (kind) {
                // the page of the LearnVault service itself (Android 14+); older phones keep the list page with the LearnVault row lit up
                "access" -> if (Build.VERSION.SDK_INT >= 34 && intent.action == Settings.ACTION_ACCESSIBILITY_SETTINGS) {
                    val d = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                        .putExtra("android.provider.extra.ACCESSIBILITY_SERVICE_COMPONENT_NAME", ComponentName(c, ReelWatcher::class.java).flattenToString())
                    if (resolves(c, d)) out = d
                }
                // straight to LearnVault's own switch instead of the list of all apps
                "usage" -> if (Build.VERSION.SDK_INT >= 29 && intent.data == null) { val d = Intent(intent).setData(Uri.parse("package:$pkg")); if (resolves(c, d)) out = d }
                "dnd" -> if (Build.VERSION.SDK_INT >= 30) {
                    val d = Intent("android.settings.NOTIFICATION_POLICY_ACCESS_DETAIL_SETTINGS", Uri.parse("package:$pkg"))
                    if (resolves(c, d)) out = d
                }
            }
        } catch (_: Throwable) { out = intent }
        try { show(c.applicationContext, kind) } catch (_: Throwable) { }
        return out
    }

    private fun show(c: Context, kind: String) {
        val list = steps(kind); if (list.isEmpty()) return
        val me = ++token
        main.post { removeBanner() }
        val overlayOk = Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c)
        main.postDelayed({
            if (me != token) return@postDelayed
            if (overlayOk) addBanner(c, kind, list) else toastLoop(c, kind, list, me, 0)
        }, 700)
        // when the accessibility service is already running, ring the LearnVault row on the page (stops at the first success)
        if (kind != "access") Thread {
            for (wait in longArrayOf(1600, 2000, 2500)) {
                try { Thread.sleep(wait) } catch (_: InterruptedException) { return@Thread }
                if (me != token || granted(c, kind)) return@Thread
                try {
                    if (!ReelWatcher.connected) return@Thread
                    val r = ScreenExplain.markScreen(c, JSONObject().put("items", JSONArray().put(JSONObject().put("target", "LearnVault").put("label", "Tap here").put("shape", "circle"))))
                    if (r.optBoolean("ok")) return@Thread
                } catch (_: Throwable) { }
            }
        }.start()
    }

    private fun toastLoop(c: Context, kind: String, list: List<String>, me: Int, n: Int) {
        if (me != token || n >= 6 || granted(c, kind)) return
        try { Toast.makeText(c, list.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n"), Toast.LENGTH_LONG).show() } catch (_: Throwable) { }
        main.postDelayed({ toastLoop(c, kind, list, me, n + 1) }, 3600)
    }

    private fun addBanner(c: Context, kind: String, list: List<String>) {
        val d = c.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val box = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(12))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(16).toFloat(); setStroke(dp(2), Color.parseColor("#FF7A1A")) }
            elevation = dp(8).toFloat()
        }
        val head = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val title = TextView(c).apply { text = "Do this on this page"; setTextColor(Color.parseColor("#FF7A1A")); textSize = 14f; typeface = Typeface.DEFAULT_BOLD }
        head.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        val x = TextView(c).apply { text = "✕"; setTextColor(Color.parseColor("#555555")); textSize = 18f; setPadding(dp(10), 0, 0, 0); setOnClickListener { token++; removeBanner() } }
        head.addView(x)
        box.addView(head)
        list.forEachIndexed { i, s -> box.addView(TextView(c).apply { text = "${i + 1}. $s"; setTextColor(Color.parseColor("#1A1A1A")); textSize = 14f; setPadding(0, dp(4), 0, 0) }) }
        val lp = WindowManager.LayoutParams(-1, -2,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT)
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; lp.y = dp(40); lp.horizontalMargin = 0.03f
        val wm = c.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        try { wm.addView(box, lp); banner = box } catch (_: Throwable) { return }
        val me = token; val t0 = System.currentTimeMillis()
        val poll = object : Runnable {
            override fun run() {
                if (me != token || banner !== box) return
                if (granted(c, kind)) { title.text = "Done ✓ Allowed"; main.postDelayed({ if (banner === box) removeBanner() }, 1200); return }
                if (System.currentTimeMillis() - t0 > 120000) { removeBanner(); return }
                main.postDelayed(this, 1000)
            }
        }
        main.postDelayed(poll, 1000)
    }

    private fun removeBanner() {
        val b = banner ?: return
        banner = null
        try { (b.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeViewImmediate(b) } catch (_: Throwable) { }
    }
}
