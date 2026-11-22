package app.learnvault

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool

/** Focus-mode sounds (start, break, end, lock snap / unlock). Short ones are preloaded so they play with no delay. */
object FocusSfx {
    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private val shortRes = mapOf(
        "snap" to R.raw.wf_lock_snap, "unlock" to R.raw.wf_lock_unlock, "tick" to R.raw.free_pass_tick,
        "pop" to R.raw.study_ring_start_pop, "chime" to R.raw.study_ring_land_chime
    )
    private val longRes = mapOf(
        "start" to R.raw.focus_session_start, "end" to R.raw.focus_timer_end, "done" to R.raw.focus_mode_end_sound,
        "break" to R.raw.focus_break_start
    )

    @Synchronized private fun init(ctx: Context) {
        if (pool != null) return
        val p = SoundPool.Builder().setMaxStreams(3).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        ).build()
        for ((k, r) in shortRes) { try { ids[k] = p.load(ctx.applicationContext, r, 1) } catch (e: Throwable) { } }
        pool = p
    }

    /** Loads the short sounds ahead of time (call once at start-up). */
    fun warm(ctx: Context) { try { init(ctx) } catch (e: Throwable) { } }

    fun play(ctx: Context, name: String) {
        try {
            init(ctx)
            val sid = ids[name]
            if (sid != null) { pool?.play(sid, 1f, 1f, 1, 0, 1f); return }
            val res = longRes[name] ?: return
            val mp = MediaPlayer.create(ctx.applicationContext, res) ?: return
            mp.setOnCompletionListener { try { it.release() } catch (e: Throwable) { } }
            mp.start()
        } catch (e: Throwable) { }
    }
}
