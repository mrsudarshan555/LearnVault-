package app.learnvault

import org.json.JSONObject

/**
 * The soft start of a ringing alarm ("rise"): the sound starts quiet and grows to full over 15, 30 or 60 seconds.
 * Plain maths only (no Android), so the same numbers are checked by tests/alarm_ramp_check.py.
 *  - rise 0 (the default, also for every alarm saved before this feature) = full volume at once, exactly as before.
 *  - The voice and the ringtone both follow [level]. The ringtone under the voice is [RING_UNDER] of it, so the voice is always louder.
 *  - [level] goes from [START] to 1.0 in a straight line and then stays at 1.0. The phone's own alarm volume stays the ceiling.
 */
object AlarmRamp {
    const val START = 0.10f
    const val DEFAULT_RISE = 30
    const val TICK_MS = 500L
    val CHOICES = intArrayOf(15, 30, 60)

    /** [jsonRise] results */
    const val NOT_GIVEN = -2
    const val INVALID = -1

    /** 0..1 volume factor [elapsedMs] after the alarm started ringing. */
    fun level(elapsedMs: Long, riseSec: Int): Float {
        if (riseSec <= 0) return 1f
        val f = (elapsedMs.toFloat() / (riseSec * 1000f)).coerceIn(0f, 1f)
        return START + (1f - START) * f
    }

    /** The background ringtone under the spoken voice: [base] (0.10) of the voice level, so it can never be louder than the voice. */
    fun ringLevel(level: Float, base: Float): Float = (base * level).coerceIn(0f, 1f)

    /** How many steps of [TICK_MS] until full volume. */
    fun steps(riseSec: Int): Int = if (riseSec <= 0) 0 else Math.ceil(riseSec * 1000.0 / TICK_MS).toInt()

    /**
     * What a tool or the page said: {gentle?:bool, rise_seconds?:15|30|60}.
     * Nothing given -> [NOT_GIVEN]. gentle false -> 0. gentle true (or only rise_seconds) -> the seconds (30 when not given).
     * Any other number of seconds -> [INVALID].
     */
    fun jsonRise(j: JSONObject): Int {
        val hasG = j.has("gentle"); val hasR = j.has("rise_seconds")
        if (!hasG && !hasR) return NOT_GIVEN
        val g = if (hasG) j.optBoolean("gentle") else true
        if (!g) return 0
        val r = if (hasR) j.optInt("rise_seconds", -1) else DEFAULT_RISE
        return if (CHOICES.contains(r)) r else INVALID
    }
}
