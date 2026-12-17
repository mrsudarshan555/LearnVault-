package app.learnvault

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import app.learnvault.data.LiveTalk

/**
 * Screen share for the native Ask sheet (the HTML plus menu item "Share screen").
 * Android 14 wants a foreground service of type mediaProjection BEFORE the projection is used, so this tiny service holds the
 * ScreenFeed (LiveMedia.kt) and sends one small JPEG about every second to the running live talk (LiveTalk.sendImage).
 */
@SuppressLint("NewApi")
class LiveShareService : Service() {
    companion object {
        const val ACTION_STOP = "app.learnvault.LIVESHARE_STOP"
        private const val CH = "lvshare"
        private const val NID = 31
        @Volatile private var running: LiveShareService? = null

        fun start(ctx: Context, code: Int, data: Intent) {
            val i = Intent(ctx.applicationContext, LiveShareService::class.java).putExtra("code", code).putExtra("data", data)
            androidx.core.content.ContextCompat.startForegroundService(ctx.applicationContext, i)
        }

        fun stop(ctx: Context) {
            if (running != null) try { ctx.applicationContext.startService(Intent(ctx.applicationContext, LiveShareService::class.java).setAction(ACTION_STOP)) } catch (_: Throwable) { }
            else LiveTalk.screen.value = false
        }
    }

    private var feed: ScreenFeed? = null
    private var proj: MediaProjection? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (i?.action == ACTION_STOP) { end(); return START_NOT_STICKY }
        if (feed != null) return START_NOT_STICKY
        val code = i?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) i?.getParcelableExtra("data", Intent::class.java) else i?.getParcelableExtra("data")
        if (data == null || code == 0) { stopSelf(); return START_NOT_STICKY }
        if (!LvPolicy.agreed(applicationContext)) {
            android.widget.Toast.makeText(applicationContext, "Open LearnVault and agree to the new Privacy Policy first", android.widget.Toast.LENGTH_LONG).show()
            stopSelf(); return START_NOT_STICKY
        }
        try {
            startFg()   // the screen-capture type must be on the notification before getMediaProjection
            val p = getSystemService(Context.MEDIA_PROJECTION_SERVICE).let { (it as MediaProjectionManager).getMediaProjection(code, data) } ?: throw IllegalStateException()
            proj = p
            val f = ScreenFeed(applicationContext, p, { j -> LiveTalk.sendImage(j) }, { end() })
            f.start()
            feed = f
            running = this
            LiveTalk.screen.value = true
            LiveTalk.sendText("The learner is now sharing their screen with you. You see it as pictures that keep updating. Answer questions about what is on the screen and guide them step by step. Do not describe the screen unless asked; say one short sentence that you can see it.")
        } catch (e: Throwable) {
            LiveTalk.screen.value = false
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startFg() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "Screen share", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 9, Intent(this, LiveShareService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0))
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CH) else @Suppress("DEPRECATION") Notification.Builder(this)
        b.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Sharing your screen with ${Ai.NAME}").setContentText("Tap here to stop").setOngoing(true).setContentIntent(stop)
        if (Build.VERSION.SDK_INT >= 29) startForeground(NID, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        else startForeground(NID, b.build())
    }

    private fun end() {
        val f = feed
        feed = null
        try { f?.stop() } catch (_: Throwable) { }
        running = null
        LiveTalk.screen.value = false
        try { LiveTalk.sendText("The learner stopped sharing the screen.") } catch (_: Throwable) { }
        try { stopForeground(true) } catch (_: Throwable) { }
        stopSelf()
    }

    override fun onDestroy() {
        val f = feed
        feed = null
        try { f?.stop() } catch (_: Throwable) { }
        running = null
        LiveTalk.screen.value = false
        super.onDestroy()
    }
}
