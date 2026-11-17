package app.learnvault

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/**
 * The ringing alarm. A foreground service (type mediaPlayback) that
 *  - plays the learner's sentence on the ALARM stream: saved Gemini sound -> phone TextToSpeech -> phone alarm ringtone, so something always plays,
 *  - vibrates, keeps the phone awake, opens [AlarmActivity] over the lock screen (full-screen notification) with "Stop" and "5 minutes later".
 * It stops by itself after 3 minutes and leaves a "missed alarm" notification.
 */
class AlarmService : Service() {
    companion object {
        const val ACTION_RING = "app.learnvault.ALARM_RING"
        const val ACTION_STOP = "app.learnvault.ALARM_STOP"
        const val ACTION_SNOOZE = "app.learnvault.ALARM_SNOOZE"
        private const val CH = "lv_alarm"
        private const val CH_MISSED = "lv_alarm_missed"
        private const val NID = 4300
        private const val NID_MISSED = 4301
        private const val MAX_MS = 180_000L

        /** The open alarm screen listens here so it closes when the alarm stops. */
        @Volatile var listener: (() -> Unit)? = null
        @Volatile var active = false

        fun start(ctx: Context, title: String, text: String, speak: String) {
            val i = Intent(ctx, AlarmService::class.java).setAction(ACTION_RING)
                .putExtra("title", title).putExtra("text", text).putExtra("speak", speak)
            try { ContextCompat.startForegroundService(ctx, i) }
            catch (e: Exception) { fallback(ctx, title, text) }      // Android refused to start the service from the background
        }

        /** Last resort: a loud full-screen notification with the phone's alarm sound. */
        private fun fallback(ctx: Context, title: String, text: String) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) {
                val ch = NotificationChannel("lv_alarm_fb", "Alarm (backup)", NotificationManager.IMPORTANCE_HIGH)
                ch.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                ch.enableVibration(true); nm.createNotificationChannel(ch)
            }
            val open = PendingIntent.getActivity(ctx, 4106, Intent(ctx, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("title", title).putExtra("text", text), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, "lv_alarm_fb").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title).setContentText(text).setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
                .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)).setFullScreenIntent(open, true).setContentIntent(open).setAutoCancel(true).build()
            try { nm.notify(NID, n) } catch (e: Exception) { }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var title = ""; private var text = ""; private var speak = ""
    private var player: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var plays = 0
    private var wake: PowerManager.WakeLock? = null
    private var oldVol = -1

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) {
            ACTION_STOP -> finishAlarm(true)
            ACTION_SNOOZE -> { if (active) Alarms.snooze(this, title, speak); finishAlarm(true) }
            ACTION_RING -> ring(i)
            else -> { stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun ring(i: Intent) {
        if (active) quiet()                                   // a second alarm while one rings: start again with the new words
        title = i.getStringExtra("title").orEmpty(); text = i.getStringExtra("text").orEmpty(); speak = i.getStringExtra("speak").orEmpty()
        active = true; plays = 0
        val n = notification()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(NID, n)
        } catch (e: Exception) { active = false; fallback(this, title, text); stopSelf(); return }
        try {
            wake = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "learnvault:alarm").also { it.acquire(MAX_MS + 10_000) }
        } catch (e: Exception) { }
        raiseVolume()
        vibrate()
        startSound(false)
        handler.postDelayed({ missed() }, MAX_MS)
    }

    private fun notification(): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CH, "Alarm", NotificationManager.IMPORTANCE_HIGH)
            ch.setSound(null, null); ch.enableVibration(false); ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            nm.createNotificationChannel(ch)
        }
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val screen = PendingIntent.getActivity(this, 4106, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("title", title).putExtra("text", text), flags)
        val stop = PendingIntent.getService(this, 4107, Intent(this, AlarmService::class.java).setAction(ACTION_STOP), flags)
        val snooze = PendingIntent.getService(this, 4108, Intent(this, AlarmService::class.java).setAction(ACTION_SNOOZE), flags)
        val w = AlarmVoice.words(this)
        return NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title).setContentText(text.ifBlank { w.ringing })
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true)
            .setFullScreenIntent(screen, true).setContentIntent(screen)
            .addAction(0, w.stop, stop).addAction(0, w.snooze, snooze).build()
    }

    // ---------- sound ----------
    private fun attrs(type: Int) = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(type).build()

    /** Gemini file -> phone voice -> ringtone. [skipFile] = the file just failed. */
    private fun startSound(skipFile: Boolean) {
        if (!active) return
        val mode = AlarmVoice.mode(this)
        if (mode == "ai" && !skipFile) {
            val f = AlarmVoice.readyFile(this, speak)
            if (f != null && playFile(f.path)) return
        }
        if (mode != "ring") { speakPhone(); return }
        ringtone()
    }

    private fun stopPlayer() { try { player?.stop() } catch (e: Exception) { }; try { player?.release() } catch (e: Exception) { }; player = null }

    private fun playFile(path: String): Boolean = try {
        stopPlayer()
        val p = MediaPlayer()
        p.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SPEECH))
        p.setDataSource(path); p.prepare()
        p.setOnCompletionListener {
            stopPlayer()
            if (active) { if (++plays < 4) handler.postDelayed({ startSound(false) }, 2500) else ringtone() }
        }
        p.setOnErrorListener { _, _, _ -> stopPlayer(); handler.post { startSound(true) }; true }
        player = p; p.start(); true
    } catch (e: Exception) { stopPlayer(); false }

    private fun shutTts() { try { tts?.stop(); tts?.shutdown() } catch (e: Exception) { }; tts = null }

    /** The phone's own voice. Starts asynchronously; if it cannot speak the language, the ringtone plays. */
    private fun speakPhone() {
        shutTts()
        val loc = AlarmVoice.locale(this)
        val line = speak.ifBlank { title }
        tts = TextToSpeech(applicationContext) { st ->
            handler.post {
                val t = tts
                if (!active || t == null) return@post
                if (st != TextToSpeech.SUCCESS) { shutTts(); ringtone(); return@post }
                val r = t.setLanguage(loc)
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) { shutTts(); ringtone(); return@post }
                t.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SPEECH))
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { handler.post { if (!active) return@post; if (++plays < 4) handler.postDelayed({ say(line) }, 2000) else { shutTts(); ringtone() } } }
                    override fun onError(id: String?) { handler.post { shutTts(); ringtone() } }
                })
                say(line)
            }
        }
    }

    private fun say(line: String) {
        val t = tts ?: return
        val b = Bundle(); b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
        if (t.speak("$line   $line", TextToSpeech.QUEUE_FLUSH, b, "lv_alarm") != TextToSpeech.SUCCESS) { shutTts(); ringtone() }
    }

    private fun ringtone() {
        if (!active) return
        stopPlayer()
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val p = MediaPlayer()
            p.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SONIFICATION))
            p.setDataSource(this, uri); p.isLooping = true; p.prepare(); p.start(); player = p
        } catch (e: Exception) { /* nothing left to play; vibration and the screen still work */ }
    }

    /** If the alarm volume is low, raise it a bit while the alarm rings, and put it back afterwards. */
    private fun raiseVolume() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM); val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
            if (cur < (max * 0.6).toInt()) { oldVol = cur; am.setStreamVolume(AudioManager.STREAM_ALARM, (max * 0.7).toInt().coerceAtLeast(1), 0) }
        } catch (e: Exception) { }
    }

    @Suppress("DEPRECATION")
    private fun vibrate() {
        try {
            val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            val pat = longArrayOf(0, 800, 600)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pat, 0)) else v.vibrate(pat, 0)
        } catch (e: Exception) { }
    }

    // ---------- end ----------
    private fun quiet() {
        handler.removeCallbacksAndMessages(null)
        stopPlayer(); shutTts()
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel() } catch (e: Exception) { }
        if (oldVol >= 0) { try { (getSystemService(Context.AUDIO_SERVICE) as AudioManager).setStreamVolume(AudioManager.STREAM_ALARM, oldVol, 0) } catch (e: Exception) { }; oldVol = -1 }
        try { if (wake?.isHeld == true) wake?.release() } catch (e: Exception) { }
        wake = null
    }

    private fun finishAlarm(removeNotification: Boolean) {
        quiet(); active = false
        try { listener?.invoke() } catch (e: Exception) { }
        stopForeground(if (removeNotification) Service.STOP_FOREGROUND_REMOVE else Service.STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    /** Nobody answered for 3 minutes: stop the noise, keep a quiet "missed alarm" note. */
    private fun missed() {
        if (!active) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH_MISSED, "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(this, 4109, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, CH_MISSED).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(AlarmVoice.words(this).missed + ": " + title).setContentText(text).setContentIntent(open).setAutoCancel(true).build()
        finishAlarm(true)
        try { nm.notify(NID_MISSED, n) } catch (e: Exception) { }
    }

    override fun onDestroy() { if (active) { quiet(); active = false; try { listener?.invoke() } catch (e: Exception) { } }; super.onDestroy() }
}

/** The big screen over the lock screen: the words, "Stop" and "5 minutes later". */
class AlarmActivity : Activity() {
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun pill(label: String, bg: Int, fg: Int, stroke: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 20f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        background = GradientDrawable().apply { cornerRadius = dp(34).toFloat(); setColor(bg); if (stroke != 0) setStroke(dp(1), stroke) }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(68)).apply { topMargin = dp(14) }
        setOnClickListener { onClick() }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val w = AlarmVoice.words(this)
        val title = intent.getStringExtra("title").orEmpty().ifBlank { w.alarm }
        val text = intent.getStringExtra("text").orEmpty()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#FFF8F0")); setPadding(dp(28), dp(72), dp(28), dp(40))
        }
        root.addView(ImageView(this).apply { setImageResource(R.drawable.widget_logo); layoutParams = LinearLayout.LayoutParams(dp(96), dp(96)) })
        root.addView(TextView(this).apply {
            this.text = w.ringing; textSize = 14f; setTextColor(Color.parseColor("#8A8178")); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(18) }
        })
        root.addView(TextView(this).apply {
            this.text = title; textSize = 32f; setTextColor(Color.parseColor("#111111")); typeface = Typeface.SERIF; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
        })
        if (text.isNotBlank()) root.addView(TextView(this).apply {
            this.text = text; textSize = 18f; setTextColor(Color.parseColor("#5F5A54")); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
        })
        root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
        root.addView(pill(w.stop, Color.parseColor("#111111"), Color.WHITE, 0) { send(AlarmService.ACTION_STOP) })
        root.addView(pill(w.snooze, Color.WHITE, Color.parseColor("#111111"), Color.parseColor("#E3DAD0")) { send(AlarmService.ACTION_SNOOZE) })
        setContentView(root)

        AlarmService.listener = { runOnUiThread { finish() } }
        if (!AlarmService.active) finish()                    // the alarm was already stopped
    }

    private fun send(action: String) {
        try { startService(Intent(this, AlarmService::class.java).setAction(action)) } catch (e: Exception) { }
        finish()
    }

    override fun onDestroy() { if (AlarmService.listener != null) AlarmService.listener = null; super.onDestroy() }
}
