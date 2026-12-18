package app.learnvault

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * "Start tracking" from the home-screen widget WITHOUT opening the app: a see-through screen that asks for what is still
 * missing (notifications, microphone, display over other apps, screen-capture consent), starts tracking and closes itself.
 * Android remembers the answers, so after the first time only the quick screen-capture question is left.
 * If something cannot be done here (Android 9 and older, speech model missing) it hands over to the app as before.
 */
class QuickStartActivity : AppCompatActivity() {
    private lateinit var store: Store
    private var waitingOverlay = false

    private val notif = registerForActivityResult(ActivityResultContracts.RequestPermission()) { askMic() }
    private val mic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askOverlay() else fail("Microphone permission is needed to listen to the phone audio")
    }
    private val proj = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == RESULT_OK && d != null) {
            store.watch = true
            Tracker.set(true, "Starting…")
            ContextCompat.startForegroundService(applicationContext,
                Intent(applicationContext, CaptureService::class.java).putExtra("code", r.resultCode).putExtra("data", d))
            done()
        } else fail("Tracking was not allowed")
    }

    // every Android permission page this app opens gets the direct page and an on-page guide (PermGuide)
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        super.startActivityForResult(PermGuide.prepare(this, intent), requestCode, options)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(applicationContext)
        if (Build.VERSION.SDK_INT < 29) { toApp(); return }
        if (Tracker.on) { done(); return }
        if (Models.existing(applicationContext, store.speechLang) == null) {
            if (Models.bundled(applicationContext, store.speechLang)) {
                try { Models.ensure(applicationContext, store.speechLang) { _, _, _ -> } } catch (e: Throwable) { toApp(); return }
            } else { toApp(); return }
        }
        askNotif()
    }

    private fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notif.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else askMic()
    }

    private fun askMic() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) askOverlay()
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun askOverlay() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this) && !store.ovSkip) {
            waitingOverlay = true
            val tries = listOf(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            for (i in tries) { try { startActivity(i); return } catch (e: Exception) { } }
            waitingOverlay = false
        }
        askProjection()
    }

    override fun onResume() {
        super.onResume()
        // back from the "Display over other apps" page: carry on (tracking works with or without the floating panel)
        if (waitingOverlay) { waitingOverlay = false; askProjection() }
    }

    private fun askProjection() {
        try { proj.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) }
        catch (e: Exception) { fail("Could not start tracking on this phone") }
    }

    private fun toApp() {
        startActivity(Intent(this, MainActivity::class.java).setAction(LvWidget.ACT_TRACK)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        done()
    }

    private fun fail(msg: String) {
        Toast.makeText(applicationContext, msg, Toast.LENGTH_LONG).show()
        done()
    }

    private fun done() {
        LvWidget.refresh(applicationContext)
        finish()
        overridePendingTransition(0, 0)
    }
}
