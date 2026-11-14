package com.learnvault.app

/** Splits the audio stream into "videos". Replaceable later (e.g. by an Accessibility based method). */
interface ClipSegmenter {
    fun feed(pcm: ShortArray): ShortArray?   // returns a finished clip, or null
    fun flush(): ShortArray?
}

/** Cut on 1.5 s of silence or 60 s hard cap. Clips with under 4 s of speech are dropped. Audio stays in memory only. */
class SilenceSegmenter(
    private val rate: Int = 16000, private val silenceSec: Float = 1.5f, private val maxSec: Int = 60,
    private val minSpeechSec: Float = 4f, private val threshold: Double = 500.0
) : ClipSegmenter {
    private val buf = ShortArray(rate * maxSec + rate)
    private var n = 0; private var speech = 0f; private var quiet = 0f

    override fun feed(pcm: ShortArray): ShortArray? {
        val sec = pcm.size / rate.toFloat(); val loud = rms(pcm) > threshold
        if (loud) { speech += sec; quiet = 0f } else quiet += sec
        if (n == 0 && !loud) return null                 // skip leading silence
        val take = minOf(pcm.size, buf.size - n)
        System.arraycopy(pcm, 0, buf, n, take); n += take
        return if (quiet >= silenceSec || n >= rate * maxSec) cut() else null
    }
    override fun flush() = cut()
    private fun cut(): ShortArray? {
        val out = if (speech >= minSpeechSec && n > 0) buf.copyOf(n) else null
        java.util.Arrays.fill(buf, 0, n, 0); n = 0; speech = 0f; quiet = 0f
        return out
    }
    private fun rms(p: ShortArray): Double { var s = 0.0; for (v in p) s += v.toDouble() * v; return Math.sqrt(s / p.size) }
}
