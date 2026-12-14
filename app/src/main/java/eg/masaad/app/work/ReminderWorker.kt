package eg.masaad.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import eg.masaad.app.MasaadApp
import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import eg.masaad.app.util.Arabic
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? MasaadApp ?: return Result.failure()
        val id = inputData.getLong("id", -1L)
        val r = if (id > 0) app.db.reminders().byId(id) else null
        if (r == null) return Result.success()

        val s = app.settings.load()
        if (!s.notifications) return Result.success()

        /* إشعار بيقول الحاجة نفسها، مش "عندك تذكير" وبس */
        val method = PrayerMethod.byId(s.method)
        val now = ZonedDateTime.now()
        val next = PrayerCalc.next(now, s.lat, s.lon, method, s.offsets(), s.clockShift * 60)
        val pending = app.db.reminders().pendingNow().filter { it.id != r.id }
        val lines = StringBuilder()
        lines.append("الميعاد: ")
        lines.append(r.atMillis.let {
            val t = java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault())
            Arabic.digits(t.format(DateTimeFormatter.ofPattern("d/M h:mm a")))
        })
        lines.append("\nالصلاة الجاية: ").append(next.name).append(" ")
        lines.append(Arabic.clock(next.at.hour, next.at.minute))
        if (pending.isNotEmpty()) {
            lines.append("\nبعدها عندك: ").append(pending.take(3).joinToString("، ") { it.title.v })
        }
        Notify.show(applicationContext, r.id.toInt(), Notify.CH_REMINDERS, r.title.v, lines.toString())

        app.db.reminders().byId(r.id)?.let { app.db.reminders().update(it.copy(done = true)) }
        return Result.success()
    }
}
