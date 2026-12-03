package app.learnvault

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

/**
 * The small orange corner ribbon on the top-left of the widget card (like a "FREE" corner banner on a poster).
 * It is drawn as a picture at run time, so any word in any of the 22 languages fits, and no layout rotation is needed (works on every Android version).
 * The widget flips between two ribbons ("Today" and the date) with a soft fade (ViewFlipper in widget_lv.xml).
 */
object WidgetRibbon {
    private const val SIZE_DP = 56f   // square that holds the corner
    private const val A_DP = 24f      // band starts where x + y = 24dp ...
    private const val B_DP = 44f      // ... and ends where x + y = 44dp (about 14dp wide band)

    const val ORANGE = 0xFFFF7A1A.toInt()
    const val GREEN = 0xFF2FA866.toInt()
    const val YELLOW = 0xFFE0A100.toInt()
    const val RED = 0xFFE5484D.toInt()
    const val BLUE = 0xFF2B7FE0.toInt()
    const val PURPLE = 0xFF8A55D6.toInt()

    /**
     * What the two ribbon pictures say (they fade into each other slowly, every 2 minutes). The first hours of the day stay as they were: "Today" and the date, orange.
     * After that the ribbon changes every hour, so it never gets boring, and only shows what matters in LearnVault:
     * the word of the day (Good / Medium / Useless, whichever count is the highest today, in its colour: green / yellow / red),
     * minutes of Focus today (blue), notes made today (purple), the learning streak in days (orange), the date, the time, "Today".
     * Things that are zero are left out. [c] = today's Good, Medium, Useless counts, [t] = widget words, [focus] = Focus minutes, [notes] = notes today, [streak] = days in a row.
     * The date and time are always in English, like the rest of the widget words.
     */
    fun frames(ctx: Context, t: Array<String>, c: IntArray, hour: Int, focus: Int = 0, notes: Int = 0, streak: Int = 0): List<Pair<String, Int>> {
        val loc = java.util.Locale.ENGLISH
        val now = java.util.Date()
        val today = Pair(t[0], ORANGE)
        val date = Pair(java.text.SimpleDateFormat("d MMM", loc).format(now), ORANGE)
        if (hour < 9) return listOf(today, date)      // start of the day: as before
        val items = ArrayList<Pair<String, Int>>()
        items.add(today)
        val total = c[0] + c[1] + c[2]
        if (total > 0) {
            val k = if (c[0] >= c[1] && c[0] >= c[2]) 0 else if (c[1] >= c[2]) 1 else 2      // a tie goes to the better word
            items.add(Pair(t[14 + k], intArrayOf(GREEN, YELLOW, RED)[k]))
        }
        items.add(date)
        if (focus > 0) items.add(Pair("Focus " + (if (focus >= 60) (focus / 60).toString() + "h" + (if (focus % 60 > 0) (focus % 60).toString() else "") else focus.toString() + "m"), BLUE))
        items.add(Pair(java.text.SimpleDateFormat("h a", loc).format(now), ORANGE))
        if (notes > 0) items.add(Pair(notes.toString() + (if (notes == 1) " Note" else " Notes"), PURPLE))
        if (streak >= 2) items.add(Pair("Streak " + streak, ORANGE))
        val n = items.size
        return listOf(items[hour % n], items[(hour + 1) % n])
    }

    fun make(ctx: Context, text: String, bandColor: Int = 0): Bitmap {
        val d = ctx.resources.displayMetrics.density
        val s = (SIZE_DP * d).toInt().coerceAtLeast(8)
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val a = A_DP * d
        val b = B_DP * d
        val band = Path().apply { moveTo(a, 0f); lineTo(b, 0f); lineTo(0f, b); lineTo(0f, a); close() }
        val bandFill = if (bandColor != 0) bandColor else ctx.resources.getColor(R.color.w_orange)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bandFill; style = Paint.Style.FILL }
        c.drawPath(band, fill)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt(); typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER; textSize = 9f * d
        }
        // shrink long words (other languages) so they stay inside the band
        val maxW = 34f * d
        while (tp.measureText(text) > maxW && tp.textSize > 6f * d) tp.textSize -= 0.5f * d
        val m = (a + b) / 4f   // middle of the band on the diagonal: x = y = (a + b) / 4
        c.save()
        c.rotate(-45f, m, m)
        c.drawText(text, m, m - (tp.ascent() + tp.descent()) / 2f, tp)
        c.restore()
        return bmp
    }
}
