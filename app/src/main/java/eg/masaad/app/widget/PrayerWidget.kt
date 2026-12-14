package eg.masaad.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import eg.masaad.app.util.Arabic
import java.time.ZonedDateTime

class PrayerWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> render(context, manager, id) }
    }

    companion object {
        fun refresh(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx) ?: return
            val comp = ComponentName(ctx, PrayerWidget::class.java)
            val ids = mgr.getAppWidgetIds(comp) ?: return
            ids.forEach { id -> render(ctx, mgr, id) }
        }

        private fun render(ctx: Context, mgr: AppWidgetManager, widgetId: Int) {
            val app = ctx.applicationContext as? MasaadApp ?: return
            val s = app.settings.cached
            val now = ZonedDateTime.now()
            val next = PrayerCalc.next(now, s.lat, s.lon, PrayerMethod.byId(s.method), s.offsets(), s.clockShift * 60)
            val views = RemoteViews(ctx.packageName, R.layout.widget_prayer)
            views.setTextViewText(R.id.widget_prayer_name, next.name + " " + Arabic.clock(next.at.hour, next.at.minute))
            views.setTextViewText(R.id.widget_prayer_time, s.city)
            val remain = java.time.Duration.between(now, next.at.atZone(now.zone)).toMillis()
            views.setTextViewText(R.id.widget_countdown, Arabic.countdown(remain))
            mgr.updateAppWidget(widgetId, views)
        }
    }
}
