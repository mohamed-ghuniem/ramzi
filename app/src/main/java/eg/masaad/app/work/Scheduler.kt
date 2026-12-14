package eg.masaad.app.work

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import eg.masaad.app.data.AppDb
import eg.masaad.app.data.ReminderEntity
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object Scheduler {

    fun scheduleReminder(ctx: Context, r: ReminderEntity) {
        val delay = (r.atMillis - System.currentTimeMillis()).coerceAtLeast(0)
        val req = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf("id" to r.id))
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("reminder-" + r.id, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancelReminder(ctx: Context, id: Long) {
        WorkManager.getInstance(ctx).cancelUniqueWork("reminder-$id")
    }

    fun scheduleDaily(ctx: Context) {
        val now = ZonedDateTime.now()
        var target = now.withHour(7).withMinute(0).withSecond(0).withNano(0)
        if (!target.isAfter(now)) target = target.plusDays(1)
        val delayMin = Duration.between(now, target).toMinutes().coerceAtLeast(1)
        val req = PeriodicWorkRequestBuilder<DailyWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMin, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(ctx)
            .enqueueUniquePeriodicWork("daily", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** بعد إعادة تشغيل الجهاز: نرجّع نجدول التذكيرات اللي لسه ماجتش. */
    fun rescheduleAll(ctx: Context) {
        val db = AppDb.get(ctx)
        WorkManager.getInstance(ctx).getWorkInfosForUniqueWork("noop")
        kotlinx.coroutines.runBlocking {
            db.reminders().pendingNow().forEach { r ->
                if (r.atMillis > System.currentTimeMillis()) scheduleReminder(ctx, r)
            }
        }
    }
}
