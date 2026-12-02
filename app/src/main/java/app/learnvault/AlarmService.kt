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
import android.os.SystemClock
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
        private const val MAX_MS_QUIZ = 900_000L
        /** The ringtone only fills the background (about 10 %); the voice is always the louder one. */
        private const val RING_UNDER = 0.10f
        private const val RING_ALONE = 1.0f

        /** The open alarm screen listens here so it closes when the alarm stops. */
        @Volatile var listener: (() -> Unit)? = null
        @Volatile var active = false
        /** True while this alarm can only be stopped by answering the quiz. */
        @Volatile var quizOn = false
        const val EXTRA_SOLVED = "solved"

        /** [rise] = seconds of soft start (15, 30, 60), 0 = full volume at once. */
        fun start(ctx: Context, title: String, text: String, speak: String, rise: Int = 0) {
            val i = Intent(ctx, AlarmService::class.java).setAction(ACTION_RING)
                .putExtra("title", title).putExtra("text", text).putExtra("speak", speak).putExtra("rise", rise)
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
    private var player: MediaPlayer? = null          // the spoken sentence (Gemini sound file)
    private var ringPlayer: MediaPlayer? = null      // the ringtone: very quiet under the voice
    private var tts: TextToSpeech? = null
    private var maxMs = MAX_MS
    private var wake: PowerManager.WakeLock? = null
    private var oldVol = -1
    private var riseSec = 0                          // soft start: seconds until full volume (0 = at once)
    private var rampStart = 0L                       // SystemClock.elapsedRealtime() when this ring started
    private var ringBase = RING_UNDER                // how loud the ringtone is compared with the voice

    /** 0.1 .. 1.0 now; always 1.0 when there is no soft start. */
    private fun level(): Float = AlarmRamp.level(SystemClock.elapsedRealtime() - rampStart, riseSec)

    /** Every 500 ms while the sound is still growing: set the voice and the ringtone to the new level. Stops by itself at full volume. */
    private val rampTick = object : Runnable {
        override fun run() {
            if (!active || riseSec <= 0) return
            val lv = level()
            try { player?.setVolume(lv, lv) } catch (e: Exception) { }
            val rv = AlarmRamp.ringLevel(lv, ringBase)
            try { ringPlayer?.setVolume(rv, rv) } catch (e: Exception) { }
            if (lv < 1f) handler.postDelayed(this, AlarmRamp.TICK_MS)
        }
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) {
            ACTION_STOP -> { if (!quizOn || i.getBooleanExtra(EXTRA_SOLVED, false)) finishAlarm(true) }          // with the quiz on, only a solved quiz stops it
            ACTION_SNOOZE -> { if (!quizOn) { if (active) Alarms.snooze(this, title, speak, 5, riseSec); finishAlarm(true) } }
            ACTION_RING -> ring(i)
            else -> { stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun ring(i: Intent) {
        if (active) quiet()                                   // a second alarm while one rings: start again with the new words
        title = i.getStringExtra("title").orEmpty(); text = i.getStringExtra("text").orEmpty(); speak = i.getStringExtra("speak").orEmpty()
        riseSec = i.getIntExtra("rise", 0).let { if (AlarmRamp.CHOICES.contains(it)) it else 0 }
        rampStart = SystemClock.elapsedRealtime()
        quizOn = try { AlarmQuiz.active(this) } catch (e: Throwable) { false }
        maxMs = if (quizOn) MAX_MS_QUIZ else MAX_MS
        active = true
        val n = notification()
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) else startForeground(NID, n)
        } catch (e: Exception) { active = false; fallback(this, title, text); stopSelf(); return }
        try {
            wake = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "learnvault:alarm").also { it.acquire(maxMs + 10_000) }
        } catch (e: Exception) { }
        raiseVolume()
        vibrate()
        startSound()
        if (riseSec > 0) handler.postDelayed(rampTick, AlarmRamp.TICK_MS)
        handler.postDelayed({ missed() }, maxMs)
        if (quizOn) handler.postDelayed(nag, 6000)
    }

    /** Quiz alarm: if the learner leaves the quiz screen (Home, another app), bring it back. */
    private val nag = object : Runnable {
        override fun run() {
            if (!active || !quizOn) return
            if (!AlarmActivity.visible) {
                try {
                    startActivity(Intent(this@AlarmService, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        .putExtra("title", title).putExtra("text", text))
                } catch (e: Exception) { }
                try { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(NID, notification()) } catch (e: Exception) { }
            }
            handler.postDelayed(this, 5000)
        }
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
        val b = NotificationCompat.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title).setContentText(text.ifBlank { w.ringing })
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true)
            .setFullScreenIntent(screen, true).setContentIntent(screen)
        if (quizOn) b.setContentText(String.format(w.quizHead, AlarmQuiz.need(this)))
        else b.addAction(0, w.stop, stop).addAction(0, w.snooze, snooze)
        return b.build()
    }

    // ---------- sound ----------
    private fun attrs(type: Int) = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(type).build()

    /** The ringtone only fills the background (about 10 %); the voice is always the louder one. */
    /** Starts the quiet ringtone, then the voice, which keeps speaking again and again until the alarm stops. */
    private fun startSound() {
        if (!active) return
        val mode = AlarmVoice.mode(this)
        if (mode == "ring") { playRing(RING_ALONE); return }
        playRing(RING_UNDER)
        startVoice(false)
    }

    /** Gemini file -> phone voice. If neither can speak, the ringtone is made loud. [skipFile] = the file just failed. */
    private fun startVoice(skipFile: Boolean) {
        if (!active) return
        if (AlarmVoice.mode(this) == "ai" && !skipFile) {
            val f = AlarmVoice.readyFile(this, speak)
            if (f != null && playFile(f.path)) return
        }
        speakPhone()
    }

    private fun stopPlayer() { try { player?.stop() } catch (e: Exception) { }; try { player?.release() } catch (e: Exception) { }; player = null }
    private fun stopRing() { try { ringPlayer?.stop() } catch (e: Exception) { }; try { ringPlayer?.release() } catch (e: Exception) { }; ringPlayer = null }

    private fun playFile(path: String): Boolean = try {
        stopPlayer()
        val p = MediaPlayer()
        p.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SPEECH))
        p.setDataSource(path); p.prepare()
        val lv = level(); p.setVolume(lv, lv)
        p.setOnCompletionListener {
            stopPlayer()
            if (active) handler.postDelayed({ startVoice(false) }, 600)       // says it again, no limit
        }
        p.setOnErrorListener { _, _, _ -> stopPlayer(); handler.post { startVoice(true) }; true }
        player = p; p.start(); true
    } catch (e: Exception) { stopPlayer(); false }

    private fun shutTts() { try { tts?.stop(); tts?.shutdown() } catch (e: Exception) { }; tts = null }

    /** The phone's own voice. Starts asynchronously; if it cannot speak the language, the ringtone gets loud. */
    private fun speakPhone() {
        shutTts()
        val loc = AlarmVoice.locale(this)
        val line = speak.ifBlank { title }
        tts = TextToSpeech(applicationContext) { st ->
            handler.post {
                val t = tts
                if (!active || t == null) return@post
                if (st != TextToSpeech.SUCCESS) { shutTts(); playRing(RING_ALONE); return@post }
                val r = t.setLanguage(loc)
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) { shutTts(); playRing(RING_ALONE); return@post }
                t.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SPEECH))
                t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { handler.post { if (active) handler.postDelayed({ say(line) }, 700) } }
                    override fun onError(id: String?) { handler.post { shutTts(); playRing(RING_ALONE) } }
                })
                say(line)
            }
        }
    }

    private fun say(line: String) {
        val t = tts ?: return
        val b = Bundle(); b.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
        b.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, level())     // each sentence starts at the level reached so far
        if (t.speak(line, TextToSpeech.QUEUE_FLUSH, b, "lv_alarm") != TextToSpeech.SUCCESS) { shutTts(); playRing(RING_ALONE) }
    }

    /** The phone's alarm ringtone on a loop at [vol] (0..1). */
    private fun playRing(vol: Float) {
        if (!active) return
        stopRing()
        ringBase = vol
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val p = MediaPlayer()
            p.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SONIFICATION))
            p.setDataSource(this, uri); p.isLooping = true; val rv = AlarmRamp.ringLevel(level(), vol); p.setVolume(rv, rv); p.prepare(); p.start(); ringPlayer = p
        } catch (e: Exception) { /* nothing left to play; vibration and the screen still work */ }
    }

    /**
     * Full-volume alarm: if the alarm volume is low, raise it to 90 % while it rings, and put it back afterwards (as before).
     * Soft-start alarm: the learner's own alarm volume is the ceiling, so it is NOT raised. Only when it is 0 (it would ring in silence) it is lifted to half, and put back afterwards.
     */
    private fun raiseVolume() {
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM); val cur = am.getStreamVolume(AudioManager.STREAM_ALARM)
            if (riseSec > 0) {
                if (cur == 0) { oldVol = 0; am.setStreamVolume(AudioManager.STREAM_ALARM, (max / 2).coerceAtLeast(1), 0) }
                return
            }
            if (cur < (max * 0.9).toInt()) { oldVol = cur; am.setStreamVolume(AudioManager.STREAM_ALARM, (max * 0.9).toInt().coerceAtLeast(1), 0) }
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
        stopPlayer(); stopRing(); shutTts()
        try { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel() } catch (e: Exception) { }
        if (oldVol >= 0) { try { (getSystemService(Context.AUDIO_SERVICE) as AudioManager).setStreamVolume(AudioManager.STREAM_ALARM, oldVol, 0) } catch (e: Exception) { }; oldVol = -1 }
        try { if (wake?.isHeld == true) wake?.release() } catch (e: Exception) { }
        wake = null
    }

    private fun finishAlarm(removeNotification: Boolean) {
        quiet(); active = false; quizOn = false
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

    override fun onDestroy() { if (active) { quiet(); active = false; quizOn = false; try { listener?.invoke() } catch (e: Exception) { } }; super.onDestroy() }
}

/** The big screen over the lock screen: the words, and either "Stop" + "5 minutes later", or (alarm quiz on) the questions to answer. */
class AlarmActivity : Activity() {
    companion object { @Volatile var visible = false }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val h = Handler(Looper.getMainLooper())

    private fun pill(label: String, bg: Int, fg: Int, stroke: Int, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 20f; setTextColor(fg); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        background = GradientDrawable().apply { cornerRadius = dp(34).toFloat(); setColor(bg); if (stroke != 0) setStroke(dp(1), stroke) }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(68)).apply { topMargin = dp(14) }
        setOnClickListener { onClick() }
    }

    // ----- quiz state -----
    private var need = 0
    private var right = 0
    private var busy = false
    private val order = ArrayList<AlarmQuiz.Q>()
    private var idx = 0
    private lateinit var words: AlarmVoice.Words
    private lateinit var progress: TextView
    private lateinit var qText: TextView
    private lateinit var optBox: LinearLayout
    private lateinit var note: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val w = AlarmVoice.words(this); words = w
        val title = intent.getStringExtra("title").orEmpty().ifBlank { w.alarm }
        val text = intent.getStringExtra("text").orEmpty()
        val quiz = AlarmService.quizOn && AlarmQuiz.active(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Color.parseColor("#FFF8F0")); setPadding(dp(24), dp(if (quiz) 40 else 72), dp(24), dp(28))
        }
        val logo = if (quiz) 56 else 96
        root.addView(ImageView(this).apply { setImageResource(R.drawable.ai_assistant_icon); layoutParams = LinearLayout.LayoutParams(dp(logo), dp(logo)) })
        root.addView(TextView(this).apply {
            this.text = w.ringing; textSize = 14f; setTextColor(Color.parseColor("#8A8178")); gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(if (quiz) 8 else 18) }
        })
        root.addView(TextView(this).apply {
            this.text = title; textSize = if (quiz) 24f else 32f; setTextColor(Color.parseColor("#111111")); typeface = Typeface.SERIF; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) }
        })

        if (quiz) {
            need = AlarmQuiz.need(this)
            order.addAll(AlarmQuiz.bank(this).shuffled())
            root.addView(TextView(this).apply {
                this.text = String.format(w.quizHead, need); textSize = 14f; setTextColor(Color.parseColor("#5F5A54")); gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
            })
            progress = TextView(this).apply {
                textSize = 18f; setTextColor(Color.parseColor("#111111")); typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }
            }
            root.addView(progress)
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            qText = TextView(this).apply {
                textSize = 20f; setTextColor(Color.parseColor("#111111")); typeface = Typeface.SERIF
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(16) }
            }
            optBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            note = TextView(this).apply {
                textSize = 14f; setTextColor(Color.parseColor("#5F5A54"))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12) }
            }
            box.addView(qText); box.addView(optBox); box.addView(note)
            root.addView(android.widget.ScrollView(this).apply { addView(box) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
            updateProgress(); nextQuestion()
        } else {
            if (text.isNotBlank()) root.addView(TextView(this).apply {
                this.text = text; textSize = 18f; setTextColor(Color.parseColor("#5F5A54")); gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
            })
            root.addView(View(this), LinearLayout.LayoutParams(1, 0, 1f))
            root.addView(pill(w.stop, Color.parseColor("#111111"), Color.WHITE, 0) { send(AlarmService.ACTION_STOP, false) })
            root.addView(pill(w.snooze, Color.WHITE, Color.parseColor("#111111"), Color.parseColor("#E3DAD0")) { send(AlarmService.ACTION_SNOOZE, false) })
        }
        setContentView(root)

        AlarmService.listener = { runOnUiThread { finish() } }
        if (!AlarmService.active) finish()                    // the alarm was already stopped
    }

    private fun updateProgress() { progress.text = String.format(words.quizCount, right, need) }

    private fun nextQuestion() {
        if (order.isEmpty()) return
        if (idx >= order.size) { order.shuffle(); idx = 0 }
        val q = order[idx++]
        busy = false; note.text = ""
        qText.text = q.q
        optBox.removeAllViews()
        val pos = (0..3).shuffled()                                 // show the four answers in a new order every time
        val views = ArrayList<TextView>()
        for (k in pos) {
            val v = TextView(this).apply {
                text = q.o[k]; textSize = 17f; setTextColor(Color.parseColor("#111111")); gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14)); minHeight = dp(56)
                background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(Color.WHITE); setStroke(dp(1), Color.parseColor("#E3DAD0")) }
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(10) }
            }
            views.add(v); optBox.addView(v)
            v.setOnClickListener {
                if (busy) return@setOnClickListener
                busy = true
                if (k == q.a) {
                    paint(v, "#2E7D32"); right++; updateProgress()
                    if (right >= need) h.postDelayed({ send(AlarmService.ACTION_STOP, true) }, 500) else h.postDelayed({ nextQuestion() }, 700)
                } else {
                    paint(v, "#C62828"); paint(views[pos.indexOf(q.a)], "#2E7D32")
                    note.text = (words.quizWrong + if (q.e.isNotBlank()) "\n" + q.e else "")
                    h.postDelayed({ nextQuestion() }, 1800)
                }
            }
        }
    }

    private fun paint(v: TextView, color: String) {
        v.setTextColor(Color.WHITE)
        v.background = GradientDrawable().apply { cornerRadius = dp(18).toFloat(); setColor(Color.parseColor(color)) }
    }

    private fun send(action: String, solved: Boolean) {
        try { startService(Intent(this, AlarmService::class.java).setAction(action).putExtra(AlarmService.EXTRA_SOLVED, solved)) } catch (e: Exception) { }
        if (!AlarmService.quizOn || solved) finish()
    }

    /** A quiz alarm cannot be left with Back. */
    @Suppress("DEPRECATION")
    override fun onBackPressed() { if (!(AlarmService.quizOn && AlarmService.active)) super.onBackPressed() }

    override fun onResume() { super.onResume(); visible = true }
    override fun onPause() { visible = false; super.onPause() }

    override fun onDestroy() { h.removeCallbacksAndMessages(null); visible = false; if (AlarmService.listener != null) AlarmService.listener = null; super.onDestroy() }
}
