package app.learnvault

import android.content.Context
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat

/** LearnVault's own notification look: the flower mascot on a coloured card, so it stands out in the list. */
object LvNotif {
    fun style(ctx: Context, b: NotificationCompat.Builder, title: String, body: String, bg: Int = R.drawable.n_bg_orange) {
        val v = RemoteViews(ctx.packageName, R.layout.notif_lv)
        v.setInt(R.id.n_root, "setBackgroundResource", bg)
        v.setTextViewText(R.id.n_title, title)
        v.setTextViewText(R.id.n_body, body)
        b.setStyle(NotificationCompat.DecoratedCustomViewStyle()).setCustomContentView(v).setCustomBigContentView(v)
    }
}
