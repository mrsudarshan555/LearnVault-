package app.learnvault

/** Cuts the phone's audio stream into pieces (one piece = what was said between two pauses). Audio stays in memory only. */
class SilenceSegmenter(
    private val rate: Int = 16000, private val silenceSec: Float = 1.5f, private val maxSec: Int = 60,
    private val minSpeechSec: Float = 4f, private val threshold: Double = 500.0
) {
    private val buf = ShortArray(rate * maxSec + rate)
    private var n = 0; private var speech = 0f; private var quiet = 0f

    /** True when the last piece ended because it hit the length cap (so the video probably goes on). */
    @Volatile var lastWasCapped = false

    /** Returns a finished piece, or null while still collecting. */
    fun feed(pcm: ShortArray): ShortArray? {
        val sec = pcm.size / rate.toFloat(); val loud = rms(pcm) > threshold
        if (loud) { speech += sec; quiet = 0f } else quiet += sec
        if (n == 0 && !loud) return null                       // skip leading silence
        val take = minOf(pcm.size, buf.size - n)
        System.arraycopy(pcm, 0, buf, n, take); n += take
        val capped = n >= rate * maxSec
        return if (quiet >= silenceSec || capped) cut(capped) else null
    }
    fun flush(): ShortArray? = cut(false)
    private fun cut(capped: Boolean): ShortArray? {
        val out = if (speech >= minSpeechSec && n > 0) buf.copyOf(n) else null
        lastWasCapped = capped && out != null
        java.util.Arrays.fill(buf, 0, n, 0); n = 0; speech = 0f; quiet = 0f
        return out
    }
    private fun rms(p: ShortArray): Double { var s = 0.0; for (v in p) s += v.toDouble() * v; return Math.sqrt(s / p.size) }
}
