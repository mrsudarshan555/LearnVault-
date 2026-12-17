package app.learnvault

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** "Aaj 40 reel ho gayi, 3 kaam ki nikli": one soft nudge per day for each multiple of the limit the learner set. */
object ReelNudge {
    fun check(c: Context) {
        try {
            val st = Store(c)
            val lim = st.reelLimit
            if (lim <= 0) return
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            val d0 = cal.timeInMillis
            val all = st.all()
            var n = 0
            var good = 0
            for (i in 0 until all.length()) {
                val x = all.getJSONObject(i)
                if (x.optInt("kind") == 0 || x.optLong("t") < d0) continue
                n++
                if (x.optInt("ai") == 1 && x.optInt("cls", 1) == 0) good++
            }
            val level = n / lim
            if (level < 1) return
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val mark = st.nudgeMark.split(":")
            val doneLevel = if (mark.size == 2 && mark[0] == day) (mark[1].toIntOrNull() ?: 0) else 0
            if (level <= doneLevel) return
            st.nudgeMark = "$day:$level"
            val hi = st.lang == "Hindi" || st.lang == "Hinglish"
            val text = if (hi) "आज $n रील हो गईं, $good काम की निकलीं।" else "You have watched $n reels today. $good were useful."
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("lv_nudge", "Daily reel nudge", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                c, 4242, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val b = NotificationCompat.Builder(c, "lv_nudge")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(if (hi) "थोड़ा रुकें?" else "Take a short break?")
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
            LvNotif.style(c, b, if (hi) "थोड़ा रुकें? 👀" else "Take a short break? 👀", text.toString(), R.drawable.n_bg_red)
            nm.notify(4242, b.build())
        } catch (e: Throwable) { }
    }
}
