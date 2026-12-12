package app.learnvault

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        ThemeState.load(this)          // theme is known before the first frame, so there is no light/dark flash
        setContent { LvTheme { LvApp() } }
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
