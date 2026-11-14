package com.learnvault.app

import java.text.SimpleDateFormat
import java.util.*

/**
 * Small Kotlin port of the ideas in the Humanizer library you shared (it is .NET, so it cannot run on Android directly).
 * Used so notes, Markdown, web pages and PDFs read like a person wrote them.
 */
object Humanize {
    fun quantity(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"
    fun ordinal(n: Int): String { val s = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }; return "$n$s" }
    fun truncate(s: String, max: Int) = if (s.length <= max) s else s.take(max - 1).trimEnd() + "…"
    fun title(s: String) = s.trim().split(Regex("\\s+")).joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
    fun duration(sec: Int) = when { sec < 45 -> "about $sec seconds"; sec < 90 -> "about a minute"; else -> "about ${(sec + 30) / 60} minutes" }
    fun dateLong(t: Long) = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.ENGLISH).format(Date(t))
    fun dateShort(t: Long) = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))
    fun clock(t: Long) = SimpleDateFormat("h:mm a", Locale.ENGLISH).format(Date(t))
    private fun dayStart(t: Long) = Calendar.getInstance().apply { timeInMillis = t; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    fun dayLabel(t: Long, now: Long = System.currentTimeMillis()): String {
        val d = ((dayStart(now) - dayStart(t)) / 86_400_000L).toInt()
        return when (d) { 0 -> "Today"; 1 -> "Yesterday"; in 2..6 -> "$d days ago"; else -> SimpleDateFormat("d MMM", Locale.ENGLISH).format(Date(t)) }
    }
    fun when_(t: Long, now: Long = System.currentTimeMillis()): String {
        val m = (now - t) / 60000
        return when { m < 1 -> "just now"; m < 60 -> quantity(m.toInt(), "minute") + " ago"; else -> dayLabel(t, now) + ", " + clock(t) }
    }
    fun tagName(tag: String, done: Boolean) = if (!done) "Waiting for AI" else when (tag) { "useful" -> "Useful"; "okay" -> "Okay"; "useless" -> "Useless"; else -> "Unsorted" }
}
