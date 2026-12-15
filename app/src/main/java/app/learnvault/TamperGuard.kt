package app.learnvault

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import java.security.MessageDigest

/**
 * Verifies the APK signing certificate SHA-256.
 * If someone modifies/repacks the APK and signs it with another key, [isAuthentic] returns false,
 * [playAlertLoop] plays the bundled MP3 from res/raw/, and [showBlockedScreen] locks access.
 *
 * Set your release keystore SHA-256 (uppercase hex, with or without colons) in [EXPECTED_CERT_SHA256]
 * before publishing (get it via: keytool -list -v -keystore your.jks).
 * While [EXPECTED_CERT_SHA256] is blank, local debug/unconfigured builds remain accessible.
 */
object TamperGuard {
    // Paste your official release keystore SHA-256 here before Play Store / public release.
    // Example: "A1B2C3D4..." (64 hex chars, colons optional)
    private const val EXPECTED_CERT_SHA256 = ""

    @Volatile private var player: MediaPlayer? = null

    fun currentCertSha256(ctx: Context): String {
        return try {
            val pm = ctx.packageManager
            val pkg = ctx.packageName
            val rawCerts = if (Build.VERSION.SDK_INT >= 28) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val si = info.signingInfo ?: return ""
                if (si.hasMultipleSigners()) si.apkContentsSigners else si.signingCertificateHistory
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
            }
            val first = rawCerts?.firstOrNull() ?: return ""
            val digest = MessageDigest.getInstance("SHA-256").digest(first.toByteArray())
            digest.joinToString("") { "%02X".format(it) }
        } catch (_: Throwable) {
            ""
        }
    }

    fun isAuthentic(ctx: Context): Boolean {
        val expected = EXPECTED_CERT_SHA256.replace(":", "").trim().uppercase()
        if (expected.isEmpty()) return true
        val actual = currentCertSha256(ctx).replace(":", "").trim().uppercase()
        return actual.isNotEmpty() && actual == expected
    }

    fun playAlertLoop(ctx: Context) {
        try {
            if (player?.isPlaying == true) return
            stopAlert()
            val mp = MediaPlayer.create(ctx.applicationContext, R.raw.focus_mode_end_sound) ?: return
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            mp.isLooping = true
            mp.setVolume(1f, 1f)
            mp.start()
            player = mp
        } catch (_: Throwable) { }
    }

    fun stopAlert() {
        try { player?.stop() } catch (_: Throwable) { }
        try { player?.release() } catch (_: Throwable) { }
        player = null
    }

    /**
     * Checks APK integrity. If tampered, starts looping the MP3 and replaces the Activity content
     * with a blocking screen, returning false so callers abort normal initialization.
     */
    fun ensureOrBlock(activity: Activity): Boolean {
        if (isAuthentic(activity)) return true
        playAlertLoop(activity)
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#0A0A0A"))
            setPadding(72, 72, 72, 72)
        }
        val title = TextView(activity).apply {
            text = "Unofficial Build Detected"
            setTextColor(Color.parseColor("#FF7A1A"))
            textSize = 22f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        val body = TextView(activity).apply {
            text = "This copy of LearnVault has been modified or signed with an unauthorized key.\n\nPlease install the official LearnVault app."
            setTextColor(Color.parseColor("#F4F1EB"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 0)
        }
        root.addView(title)
        root.addView(body)
        activity.setContentView(root)
        return false
    }
}
