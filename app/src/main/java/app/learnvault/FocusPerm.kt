package app.learnvault

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.json.JSONObject

/**
 * What the chosen Focus rules need from the phone, and what is still missing. Before this, a session "started" even when
 * Accessibility was off, and then nothing was blocked. Now Start asks first (like Mindful's permission steps).
 */
object FocusPerm {
    data class Need(val id: String, val title: String, val why: String)

    fun missing(ctx: Context, rules: JSONObject): List<Need> {
        val out = ArrayList<Need>()
        val needs = FocusGuard.needs(ctx, rules.toString())
        for (i in 0 until needs.length()) {
            when (needs.optString(i)) {
                "accessibility" -> out.add(Need("accessibility", "Accessibility", "Needed to close blocked apps, YouTube Shorts, the home screen and Quick Settings. Open Accessibility > LearnVault and turn it on."))
                "dnd" -> out.add(Need("dnd", "Do Not Disturb access", "Needed to silence notifications while you focus."))
            }
        }
        val blocking = AppLock.chosen(ctx).isNotEmpty() || rules.optBoolean("study")
        if (blocking && !FocusService.usageGranted(ctx))
            out.add(Need("usage", "Usage access", "Lets LearnVault see which app is open, so a blocked app is closed even if Accessibility gets switched off (the way Mindful works)."))
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            out.add(Need("notif", "Notifications", "Shows the running timer in the notification shade."))
        return out
    }

    /** The settings screen for one missing item. */
    fun intentFor(ctx: Context, id: String): Intent = when (id) {
        "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        "dnd" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        "usage" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        else -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun fallback(ctx: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
