package eg.masaad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import eg.masaad.app.MasaadApp
import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import eg.masaad.app.util.Arabic
import java.time.ZonedDateTime

/** المتابعة اليومية: إشعار الصبح باللي ناقص، مش تنبيه فاضي. */
class DailyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MasaadApp ?: return Result.failure()
        val s = app.settings.load()
        if (!s.notifications) return Result.success()

        val method = PrayerMethod.byId(s.method)
        val now = ZonedDateTime.now()
        val next = PrayerCalc.next(now, s.lat, s.lon, method, s.offsets(), s.clockShift * 60)
        val pending = app.db.reminders().pendingNow()
        val receipts = app.db.receipts().all()

        val sb = StringBuilder()
        sb.append("النهاردة: ")
        sb.append(if (pending.isEmpty()) "مفيش تذكيرات واقفة" else pending.size.toString() + " تذكير مستني")
        sb.append("\nأول صلاة: ").append(next.name).append(" ").append(Arabic.clock(next.at.hour, next.at.minute))
        if (pending.isNotEmpty()) {
            sb.append("\nأقرب حاجة: ").append(pending.first().title.v)
        }
        Notify.show(applicationContext, 9001, Notify.CH_DAILY, "صبح النهاردة", sb.toString())
        return Result.success()
    }
}
