package app.learnvault

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process

/**
 * "Focus sound": 13 sounds made live on the phone by [FocusBeatsEngine] (copied from Curbox): soft beats, upbeat, night drive,
 * café jazz, guitar, soft piano, calm drift, deep space, rain, ocean, forest, fireplace and brown noise. No sound files.
 * Plays while a focus block runs, fades out in breaks. [preview] lets the picker play a sound before focus starts.
 */
object FocusNoise {
    val STYLES = listOf(
        "SOFT_BEATS" to "Soft beats", "UPBEAT" to "Upbeat", "NIGHT_DRIVE" to "Night drive", "JAZZ" to "Café jazz",
        "GUITAR" to "Guitar", "SOFT_PIANO" to "Soft piano", "CALM_DRIFT" to "Calm drift", "DEEP_SPACE" to "Deep space",
        "RAIN" to "Rain", "OCEAN" to "Ocean", "FOREST" to "Forest", "FIREPLACE" to "Fireplace", "BROWN_NOISE" to "Brown noise"
    )
    private const val RATE = 24_000
    private const val FRAMES = 2048

    @Volatile private var want = false
    @Volatile private var styleName = "BROWN_NOISE"
    @Volatile private var quick = false
    private var th: Thread? = null

    fun label(name: String): String = STYLES.firstOrNull { it.first == name }?.second ?: "Brown noise"

    private fun style(name: String): FocusBeatsStyle =
        try { FocusBeatsStyle.valueOf(name) } catch (e: Throwable) { FocusBeatsStyle.BROWN_NOISE }

    fun start(name: String = "BROWN_NOISE") { quick = false; play(name) }
    fun preview(name: String) { quick = true; play(name) }

    @Synchronized private fun play(name: String) {
        styleName = name
        want = true
        if (th?.isAlive == true) return
        val t = Thread {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            var at: AudioTrack? = null
            try {
                val min = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT)
                at = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(maxOf(min, FRAMES * 2 * 4 * 2)).build()
                val buf = FloatArray(FRAMES * 2)
                var cur = styleName
                var engine = FocusBeatsEngine(style(cur), RATE)
                at.play()
                while (true) {
                    val switching = cur != styleName
                    engine.active = want && !switching
                    engine.quickFades = quick
                    if (engine.isSilent) {
                        if (!want) break
                        cur = styleName
                        engine = FocusBeatsEngine(style(cur), RATE)
                        continue
                    }
                    engine.render(buf, FRAMES)
                    if (at.write(buf, 0, buf.size, AudioTrack.WRITE_BLOCKING) < 0) break
                }
            } catch (e: Throwable) {
            } finally {
                try { at?.stop() } catch (e: Throwable) { }
                try { at?.release() } catch (e: Throwable) { }
            }
        }
        t.isDaemon = true
        th = t
        t.start()
    }

    @Synchronized fun stop() { want = false }
}
