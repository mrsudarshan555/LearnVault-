package com.learnvault.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.*
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import kotlinx.coroutines.*
import java.util.Calendar

/** Foreground service (type mediaProjection). Captures phone PLAYBACK only (USAGE_MEDIA), never calls or your own voice. */
class CaptureService : Service() {
    private var proj: MediaProjection? = null
    private var rec: AudioRecord? = null
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var paused = false
    private var count = 0

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            "STOP" -> { stopAll(); return START_NOT_STICKY }
            "PAUSE" -> { paused = !paused; Status.msg.value = if (paused) "Paused" else "Listening"; notifyNow(); return START_STICKY }
        }
        val code = i?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) i?.getParcelableExtra("data", Intent::class.java) else i?.getParcelableExtra("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        val ch = NotificationChannel("lv", "Tracking", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        startForeground(1, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)   // must come before getMediaProjection (Android 14)
        proj = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
        proj?.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopAll() } }, null)
        try { startCapture() } catch (e: Exception) { Status.msg.value = "Could not start capture: ${e.message}"; stopAll(); return START_NOT_STICKY }
        scope.launch { Db.get(this@CaptureService).dao().all().collect { l -> count = l.count { it.startedAt >= dayStart() }; notifyNow() } }
        return START_NOT_STICKY
    }

    private fun startCapture() {
        val cfg = AudioPlaybackCaptureConfiguration.Builder(proj!!).addMatchingUsage(AudioAttributes.USAGE_MEDIA).build()
        val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        rec = AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(maxOf(min, 32000)).setAudioPlaybackCaptureConfig(cfg).build()
        rec!!.startRecording(); Status.tracking.value = true; Status.msg.value = "Listening"
        job = scope.launch {
            val seg = SilenceSegmenter(); val buf = ShortArray(1600); var zeroSec = 0f
            val am = getSystemService(AudioManager::class.java)
            while (isActive) {
                val n = rec?.read(buf, 0, buf.size) ?: break
                if (n <= 0 || paused) continue
                val chunk = buf.copyOf(n)
                zeroSec = if (chunk.all { it.toInt() == 0 }) zeroSec + n / 16000f else 0f
                // capturing but only silence for 20 s while media is playing -> the source app blocks capture
                Status.msg.value = if (zeroSec >= 20f && am.isMusicActive) "This app may be blocking audio capture" else "Listening"
                seg.feed(chunk)?.let { App.pipe.submit(it) }
                java.util.Arrays.fill(chunk, 0)
            }
            seg.flush()?.let { App.pipe.submit(it) }
        }
    }

    private fun dayStart() = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    private fun act(a: String, label: String): Notification.Action {
        val pi = PendingIntent.getService(this, a.hashCode(), Intent(this, CaptureService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(null, label, pi).build()
    }
    private fun notif(): Notification = Notification.Builder(this, "lv").setSmallIcon(android.R.drawable.ic_btn_speak_now)
        .setContentTitle("LearnVault is tracking · $count videos today").setContentText(if (paused) "Paused" else Status.msg.value)
        .setOngoing(true).addAction(act("PAUSE", if (paused) "Resume" else "Pause")).addAction(act("STOP", "Stop")).build()
    private fun notifyNow() = getSystemService(NotificationManager::class.java).notify(1, notif())

    private fun stopAll() {
        job?.cancel(); try { rec?.stop() } catch (_: Exception) {}; rec?.release(); rec = null
        try { proj?.stop() } catch (_: Exception) {}; proj = null
        Status.tracking.value = false; Status.msg.value = "Idle"
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() { stopAll(); scope.cancel(); super.onDestroy() }
}
