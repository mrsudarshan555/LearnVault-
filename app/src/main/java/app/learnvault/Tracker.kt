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
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import org.json.JSONObject
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Audio tracking in one place: capture -> pieces -> text on the phone -> a counted item.
 * The audio itself is never saved: it lives in memory, is turned into text, then zeroed.
 */
object Tracker {
    @Volatile var on = false
    @Volatile var msg = "Idle"
    @Volatile var skipped = 0
    /** The page is told whenever the state changes (set by MainActivity while it is open). */
    @Volatile var onChange: (() -> Unit)? = null
    /** Called with the id of a new or extended item, so the app can ask Gemini for the note. */
    @Volatile var onItem: ((String) -> Unit)? = null

    /** The floating panel is told about every change worth redrawing (set by the overlay while it is shown). */
    @Volatile var onOverlay: (() -> Unit)? = null

    /** The home-screen widget is told about every change (set by the widget itself). */
    @Volatile var onWidget: (() -> Unit)? = null

    fun set(isOn: Boolean, m: String) { on = isOn; msg = m; onChange?.invoke(); onOverlay?.invoke(); onWidget?.invoke() }
    fun stateJson(): String = JSONObject().put("on", on).put("msg", msg).put("skipped", skipped).toString()

    private val q = ArrayBlockingQueue<Triple<ShortArray, Long, Boolean>>(3)   // audio, middle time, "this piece filled the 60 s cap"
    private var worker: Thread? = null
    private var tr: VoskTranscriber? = null
    private var trLang = ""
    private var lastId = ""; private var lastEnd = 0L; private var lastCapped = false
    /** A long piece that was skipped (its kind is switched off): the pieces that follow it belong to it too. */
    private var skipEnd = 0L; private var skipCapped = false

    fun submit(app: Context, pcm: ShortArray, capped: Boolean) {
        // middle of the piece in time (it ended about 0.75 s before it was handed over), to match it to the reel on screen
        val mid = System.currentTimeMillis() - 750 - pcm.size / 32
        val job = Triple(pcm, mid, capped)   // the flag travels with its own audio; a shared field was overwritten by the next piece while this one was still being turned into text
        if (!q.offer(job)) { q.poll()?.first?.let { java.util.Arrays.fill(it, 0) }; skipped++; q.offer(job) }
        ensureWorker(app.applicationContext)
    }

    @Synchronized private fun ensureWorker(app: Context) {
        if (worker?.isAlive == true) return
        worker = Thread {
            val st = Store(app)
            try {
                while (true) {
                    val job = q.poll(60, TimeUnit.SECONDS) ?: if (on) continue else break
                    val pcm = job.first; val mid = job.second; val capped = job.third
                    try {
                        val lang = st.speechLang
                        if (tr == null || trLang != lang) {
                            tr?.close(); tr = null; trLang = ""
                            Models.existing(app, lang)?.let { tr = VoskTranscriber(it); trLang = lang }
                        }
                        val t = tr
                        if (t == null) { msg = "Download the speech model first"; onChange?.invoke(); java.util.Arrays.fill(pcm, 0); continue }
                        val seconds = pcm.size / 16000
                        val text = t.transcribe(pcm, 16000).trim()
                        if (text.length >= 8 && text.split(Regex("\\s+")).size >= 3) record(app, st, text, seconds, mid, capped)
                    } catch (e: Throwable) { msg = "Could not turn speech into text"; onChange?.invoke() }
                    finally { java.util.Arrays.fill(pcm, 0) }   // the audio is never kept: zeroed whatever happened
                }
            } finally {
                // only one speech model stays in memory, and it is freed when tracking stops
                try { tr?.close() } catch (e: Throwable) { }
                tr = null; trLang = ""
            }
        }.also { it.isDaemon = true; it.start() }
    }

    /** A piece that follows a capped (60 s) piece within a few seconds is the same video, so it is added to it. */
    private fun record(app: Context, st: Store, text: String, seconds: Int, mid: Long, capped: Boolean) {
        if (ReelSessions.attachAudio(app, text, mid)) return      // a reel was on screen: the words belong to that one reel
        val now = System.currentTimeMillis()
        val prev = if (lastId.isNotEmpty() && lastCapped && now - lastEnd < 100_000L) st.get(lastId) else null
        // Tracking hears sound only, so "video or reel" is a guess by length: a piece that fills the 60 s cap
        // (or continues one) is a video, a short piece on its own is a reel / short.
        val skipping = skipCapped && now - skipEnd < 100_000L
        val isVideo = capped || prev != null || skipping
        if ((isVideo && !st.trkVideos) || (!isVideo && !st.trkReels)) {
            skipCapped = capped; skipEnd = now
            if (!skipping) lastId = ""      // a skipped piece must not be glued onto an older counted one
            lastCapped = false
            return
        }
        skipCapped = false
        val id: String
        if (prev != null) {
            id = lastId
            val tx = (prev.optString("tx") + " " + text).takeLast(24000)
            st.update(id, JSONObject().put("tx", tx).put("ai", 0).put("aiErr", 0).put("dur", prev.optInt("dur") + seconds).put("kind", 0))
        } else {
            id = "a$now"
            st.add(JSONObject().put("id", id).put("t", now).put("url", "").put("platform", "Phone audio").put("kind", 2)
                .put("title", "").put("cls", 1).put("aud", 1).put("tx", text).put("dur", seconds))
        }
        lastId = id; lastEnd = now; lastCapped = capped
        val total = (prev?.optInt("dur") ?: 0) + seconds
        NoteProgress.heard(id, if (isVideo) 0 else 1, total)
        onChange?.invoke(); onItem?.invoke(id)
    }

    fun resetMerge() { lastId = ""; lastCapped = false; skipCapped = false }
}

/**
 * What the floating panel shows in its NOW row. Gemini does not report how far a note is, so the bar moves in
 * real steps: heard (15) -> details fetched (35) -> sent to AI (60) -> note ready (100).
 */
object NoteProgress {
    const val IDLE = 0; const val WRITING = 1; const val DONE = 2; const val PROBLEM = 3
    @Volatile var id = ""
    @Volatile var kind = 0          // 0 video, 1 reel / short
    @Volatile var seconds = 0
    @Volatile var title = ""
    @Volatile var state = IDLE
    @Volatile var pct = 0
    @Volatile var text = ""
    @Volatile var doneAt = 0L

    private fun ping() { Tracker.onOverlay?.invoke() }

    fun heard(itemId: String, k: Int, sec: Int) { id = itemId; kind = k; seconds = sec; title = ""; state = WRITING; pct = 15; text = "Writing note"; ping() }
    fun step(itemId: String, p: Int, t: String = "Writing note") { if (itemId != id) return; state = WRITING; pct = p; text = t; ping() }
    fun title(itemId: String, t: String) { if (itemId == id && t.isNotBlank()) { title = t; ping() } }
    fun done(itemId: String, t: String) { if (itemId != id) return; state = DONE; pct = 100; text = "Note ready"; if (t.isNotBlank()) title = t; doneAt = System.currentTimeMillis(); ping() }
    fun problem(itemId: String, why: String) { if (itemId != id) return; state = PROBLEM; text = why; doneAt = System.currentTimeMillis(); ping() }
    fun clear() { id = ""; state = IDLE; pct = 0; text = ""; title = ""; ping() }
}

/** Foreground service (type mediaProjection). Listens to phone PLAYBACK only (media), never calls and never your own voice. */
@SuppressLint("NewApi")
class CaptureService : Service() {
    companion object {
        /** The projection of the running tracker. Shots uses it for the small reel picture on Android 10, where accessibility cannot take one. */
        @Volatile var projection: MediaProjection? = null
    }
    private var proj: MediaProjection? = null
    private var rec: AudioRecord? = null
    private var thread: Thread? = null
    @Volatile private var paused = false
    @Volatile private var alive = false
    private var overlay: TrackOverlay? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) {
            "STOP" -> { stopAll(); return START_NOT_STICKY }
            "PAUSE" -> { paused = !paused; Tracker.set(true, if (paused) "Paused" else "Listening"); notifyNow(); return START_NOT_STICKY }
        }
        val code = i?.getIntExtra("code", 0) ?: 0
        @Suppress("DEPRECATION")
        val data: Intent? = if (Build.VERSION.SDK_INT >= 33) i?.getParcelableExtra("data", Intent::class.java) else i?.getParcelableExtra("data")
        if (data == null) { stopSelf(); return START_NOT_STICKY }
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("lvtrack", "Tracking", NotificationManager.IMPORTANCE_LOW))
        startForeground(1, notif(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)   // before getMediaProjection (Android 14)
        proj = getSystemService(MediaProjectionManager::class.java).getMediaProjection(code, data)
        proj?.registerCallback(object : MediaProjection.Callback() { override fun onStop() { stopAll() } }, null)
        projection = proj
        try { startCapture() } catch (e: Exception) { Tracker.set(false, "Could not start: " + (e.message ?: "error")); stopAll(); return START_NOT_STICKY }
        return START_NOT_STICKY
    }

    private fun startCapture() {
        val cb = AudioPlaybackCaptureConfiguration.Builder(proj!!).addMatchingUsage(AudioAttributes.USAGE_MEDIA)
        // the learner can choose which apps are heard; none chosen = every app that plays media
        var chosenButGone = false
        try {
            val arr = org.json.JSONArray(Store(applicationContext).trkApps)
            var n = 0
            for (i in 0 until arr.length()) {
                try { cb.addMatchingUid(packageManager.getApplicationInfo(arr.getString(i), 0).uid); n++ } catch (e: Throwable) { }
            }
            chosenButGone = n == 0 && arr.length() > 0
        } catch (e: Throwable) { }
        // The learner chose which apps may be heard. If none of them can be found (uninstalled), do NOT fall back to hearing every app.
        if (chosenButGone) throw IllegalStateException("the apps you chose are not installed")
        val cfg = cb.build()
        val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord.Builder().setAudioFormat(fmt).setBufferSizeInBytes(maxOf(min, 32000)).setAudioPlaybackCaptureConfig(cfg).build()
        rec = r; r.startRecording(); alive = true
        Tracker.resetMerge(); NoteProgress.clear(); Tracker.set(true, "Listening")
        showOverlay()
        val app = applicationContext
        thread = Thread {
            val seg = SilenceSegmenter(); val buf = ShortArray(1600); var zeroSec = 0f
            val am = getSystemService(AudioManager::class.java)
            while (alive) {
                val n = r.read(buf, 0, buf.size)
                if (n <= 0) { if (n < 0) break else continue }
                if (paused) continue
                val chunk = buf.copyOf(n)
                zeroSec = if (chunk.all { it.toInt() == 0 }) zeroSec + n / 16000f else 0f
                // only silence for 20 s while media plays: the other app blocks audio capture
                val m = if (zeroSec >= 20f && am.isMusicActive) "This app may be blocking audio capture" else "Listening"
                if (m != Tracker.msg) { Tracker.set(true, m); notifyNow() }
                seg.feed(chunk)?.let { Tracker.submit(app, it, seg.lastWasCapped); notifyNow() }
                java.util.Arrays.fill(chunk, 0)
            }
            seg.flush()?.let { Tracker.submit(app, it, false) }
        }.also { it.start() }
    }

    /** Floating panel: only when the learner allowed "Display over other apps". Tracking works without it. */
    private fun showOverlay() {
        try {
            if (Build.VERSION.SDK_INT >= 23 && !android.provider.Settings.canDrawOverlays(this)) return
            if (overlay == null) overlay = TrackOverlay(applicationContext) { stopAll() }
            overlay?.show()
        } catch (e: Throwable) { overlay = null }      // a phone that refuses the window must never stop tracking
    }

    private fun todayCount(): Int {
        val d = java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
        val a = Store(this).all(); var c = 0
        for (i in 0 until a.length()) if (a.getJSONObject(i).optLong("t") >= d) c++
        return c
    }
    private fun act(a: String, label: String): Notification.Action {
        val pi = PendingIntent.getService(this, a.hashCode(), Intent(this, CaptureService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Action.Builder(null, label, pi).build()
    }
    private fun notif(): Notification {
        val open = PendingIntent.getActivity(this, 5, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return Notification.Builder(this, "lvtrack").setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("LearnVault is tracking · " + todayCount() + " counted today").setContentText(if (paused) "Paused" else Tracker.msg)
            .setContentIntent(open).setOngoing(true).addAction(act("PAUSE", if (paused) "Resume" else "Pause")).addAction(act("STOP", "Stop")).build()
    }
    private fun notifyNow() { try { getSystemService(NotificationManager::class.java).notify(1, notif()) } catch (e: Exception) { } }

    private fun stopAll() {
        alive = false
        try { overlay?.remove() } catch (_: Throwable) { }; overlay = null
        NoteProgress.clear()
        try { rec?.stop() } catch (_: Exception) { }
        thread?.join(1500)
        rec?.release(); rec = null
        projection = null
        try { proj?.stop() } catch (_: Exception) { }; proj = null
        Tracker.set(false, "Idle")
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() { if (alive) stopAll(); super.onDestroy() }
}
