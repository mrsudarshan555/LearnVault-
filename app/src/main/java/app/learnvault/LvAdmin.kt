package app.learnvault

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

/**
 * Device admin (only the "lock the screen" power). Two things come from it:
 *  1. DevicePolicyManager.lockNow(): the phone locks at once after each unlock, not after a slow accessibility round trip.
 *  2. Android refuses to uninstall an app that is an active device admin, so deleting LearnVault does not end a lock.
 * It cannot read, wipe or change anything on the phone.
 */
class LvAdmin : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        RLog.add("device admin: ON")
        LockService.sync(context)
    }

    /** The text Android shows in the "turn off device admin?" box. */
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence? = StudyLock.adminWarning(context)

    override fun onDisabled(context: Context, intent: Intent) {
        RLog.add("device admin: OFF")
        try { StudyLock.refreshNotification(context) } catch (e: Throwable) { }
    }
}
