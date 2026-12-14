package eg.masaad.app.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import eg.masaad.app.MainActivity
import eg.masaad.app.R

object Notify {

    const val CH_REMINDERS = "reminders"
    const val CH_DAILY = "daily"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDERS, "التذكيرات", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تذكيراتك بمواعيدها"
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_DAILY, "متابعة اليوم", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "ملخص الصبح والمتابعة اليومية"
            }
        )
    }

    fun show(ctx: Context, id: Int, channel: String, title: String, body: String, big: String? = null) {
        val open = PendingIntent.getActivity(
            ctx, id,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_ramzi_mosque_24)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big ?: body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(if (channel == CH_REMINDERS) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }
}
