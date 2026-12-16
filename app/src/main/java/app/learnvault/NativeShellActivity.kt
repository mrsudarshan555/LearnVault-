package app.learnvault

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import android.app.KeyguardManager
import android.content.Context
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import app.learnvault.data.P8Store
import app.learnvault.ui.theme.LvTheme as LvThemeObj
import androidx.core.view.WindowCompat
import app.learnvault.data.ItemsRepo
import app.learnvault.data.LegacyMigration
import app.learnvault.data.Repo
import app.learnvault.ui.LvApp
import app.learnvault.ui.theme.LvTheme
import app.learnvault.ui.theme.ThemeState

/**
 * The native (Jetpack Compose) app. During the port it is a SECOND launcher icon ("LearnVault Native") next to the old
 * WebView app, so the old app keeps working untouched and no user data is at risk. In the last step this activity is renamed
 * to MainActivity and the WebView activity is deleted (PORT_STATUS.md).
 */
class NativeShellActivity : ComponentActivity() {
    /** Study tools > App lock: Android's own confirm-credential screen (fingerprint, face or phone PIN) before the app shows anything. */
    private var unlocked by mutableStateOf(true)
    private val gate = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) unlocked = true else finish()
    }

    /** v4.145: widget taps and the daily-summary notification arrive here now, not in the old HTML screen. */
    private fun takeJob(i: android.content.Intent?) {
        val a = i?.action ?: return
        if (i.getBooleanExtra("lv_job_done", false)) return
        i.putExtra("lv_job_done", true)
        // v4.146: shared / selected text from other apps (the old HTML screen did this before)
        if ((a == android.content.Intent.ACTION_SEND && i.type?.startsWith("text/") == true) || a == android.content.Intent.ACTION_PROCESS_TEXT) {
            val t = (if (a == android.content.Intent.ACTION_SEND) i.getStringExtra(android.content.Intent.EXTRA_TEXT)
                     else i.getCharSequenceExtra(android.content.Intent.EXTRA_PROCESS_TEXT)?.toString()).orEmpty()
            if (t.isNotBlank()) { app.learnvault.ui.ScreenState.shareText = t; app.learnvault.ui.ScreenState.launch = "share" }
            return
        }
        val job = when (a) {
            LvWidget.ACT_ASK -> "ask"
            LvWidget.ACT_LINK -> "link"
            LvWidget.ACT_NOTES -> "notes"
            LvWidget.ACT_FOCUS -> "focus"
            LvWidget.ACT_FOCUSGO -> "focusgo"
            DailySummary.ACT_OPEN -> "dsum"
            else -> return
        }
        // widget actions carry a token (a stranger app cannot fire them); the summary notification is ours
        val ok = a == DailySummary.ACT_OPEN || i.getStringExtra(LvWidget.EXTRA_ACTION_TOKEN) == Store(applicationContext).actionToken
        if (ok) app.learnvault.ui.ScreenState.launch = job
    }

    // v4.146: inside the app the floating orb strip is hidden (the old MainActivity did this; the native shell did not, so it sat on top of every screen)
    override fun onStart() { super.onStart(); AskBubbleService.setFront(true) }
    override fun onStop() { super.onStop(); if (!isChangingConfigurations) AskBubbleService.setFront(false) }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        takeJob(intent)
    }

    override fun onResume() {
        super.onResume()
        try { FocusGuard.expireIfDue(applicationContext); FocusService.resumeIfRunning(applicationContext) } catch (e: Throwable) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        takeJob(intent)
        if (!TamperGuard.ensureOrBlock(this)) return
        if (!TamperGuard.ensureOrBlock(this)) return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        ThemeState.load(this)          // theme is known before the first frame, so there is no light/dark flash
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isDeviceSecure && try { P8Store.read(this).optBoolean("bio") } catch (e: Throwable) { false }) {
            val i = km.createConfirmDeviceCredentialIntent("LearnVault", "Confirm it is you")
            if (i != null) { unlocked = false; gate.launch(i) }
        }
        setContent {
            LvTheme {
                if (unlocked) {
                    val d = LocalDensity.current
                    // Large text: the old page made chat and note text 19px (+26%); here the text scale goes up by 20%
                    CompositionLocalProvider(LocalDensity provides (if (ThemeState.large) Density(d.density, d.fontScale * 1.2f) else d)) { LvApp() }
                } else Box(Modifier.fillMaxSize().background(LvThemeObj.colors.base))
            }
        }
        // after the first frame: rescue the old localStorage once (does nothing when already done)
        // The state file is only read AFTER the migration, so the old data is never skipped. If the migration fails the next start retries;
        // after 5 failures the native app starts empty (the old app and its data are untouched).
        window.decorView.post {
            LegacyMigration.runIfNeeded(this) { ok ->
                if (ok || LegacyMigration.noteFailure(this) >= 5) { Repo.init(this); ItemsRepo.init(this) }
            }
        }
    }
}
