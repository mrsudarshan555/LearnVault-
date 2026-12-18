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
 * Widget "Ask" (and the floating panel's Ask): a see-through screen that makes sure the microphone and "Display over other apps"
 * are allowed, starts the floating Saathi, and closes itself. Without a Gemini key it opens the app instead.
 */
class AskStartActivity : AppCompatActivity() {
    private val mic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) askOverlay() else fail("Microphone permission is needed to talk")
    }

    private val cam = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) toService(Intent(applicationContext, AskBubbleService::class.java).setAction(AskBubbleService.ACTION_CAM)) else fail("Camera permission is needed")
    }
    private val screen = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val d = r.data
        if (r.resultCode == RESULT_OK && d != null)
            toService(Intent(applicationContext, AskBubbleService::class.java).setAction(AskBubbleService.ACTION_SCREEN).putExtra("code", r.resultCode).putExtra("data", d))
        else fail("Screen sharing was not allowed")
    }

    private fun toService(i: Intent) {
        try { ContextCompat.startForegroundService(applicationContext, i) } catch (_: Throwable) { }
        done()
    }

    // every Android permission page this app opens gets the direct page and an on-page guide (PermGuide)
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        super.startActivityForResult(PermGuide.prepare(this, intent), requestCode, options)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // from the floating bar: the camera or the screen share needs a visible screen to ask Android for permission
        when (intent?.getStringExtra("mode")) {
            "cam" -> {
                if (!AskBubbleService.running) { done(); return }
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
                    toService(Intent(applicationContext, AskBubbleService::class.java).setAction(AskBubbleService.ACTION_CAM))
                else cam.launch(Manifest.permission.CAMERA)
                return
            }
            "screen" -> {
                if (!AskBubbleService.running) { done(); return }
                try { screen.launch(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent()) } catch (e: Exception) { fail("Could not share the screen on this phone") }
                return
            }
        }
        val store = Store(applicationContext)
        if (store.key.isBlank()) { toApp(); return }
        if (AskBubbleService.running) { done(); return }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) askOverlay()
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun askOverlay() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            Toast.makeText(applicationContext, "Allow \"Display over other apps\" for LearnVault, then tap Ask again", Toast.LENGTH_LONG).show()
            val tries = listOf(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            for (i in tries) { try { startActivity(i); done(); return } catch (e: Exception) { } }
            toApp(); return
        }
        try {
            ContextCompat.startForegroundService(applicationContext, Intent(applicationContext, AskBubbleService::class.java))
        } catch (e: Throwable) { toApp(); return }
        // keep this see-through screen in front until the service has really started
        val h = android.os.Handler(android.os.Looper.getMainLooper())
        var waited = 0
        val poll = object : Runnable {
            override fun run() {
                waited += 100
                if (AskBubbleService.running || waited >= 1500) done() else h.postDelayed(this, 100)
            }
        }
        h.postDelayed(poll, 100)
    }

    private fun toApp() {
        startActivity(Intent(this, MainActivity::class.java).setAction(LvWidget.ACT_ASK)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        done()
    }

    private fun fail(msg: String) { Toast.makeText(applicationContext, msg, Toast.LENGTH_LONG).show(); done() }

    private fun done() { finish(); overridePendingTransition(0, 0) }
}
