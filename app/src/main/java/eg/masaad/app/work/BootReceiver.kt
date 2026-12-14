package eg.masaad.app.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            runCatching { Scheduler.rescheduleAll(context) }
            runCatching { Scheduler.scheduleDaily(context) }
        }
    }
}
