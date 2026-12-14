package eg.masaad.app.prayday

import eg.masaad.app.data.Settings
import eg.masaad.app.prayday.port.ArabicPort
import eg.masaad.app.prayday.port.DayTimes
import eg.masaad.app.prayday.port.PrayerSensePort
import eg.masaad.app.prayer.PrayerSense
import eg.masaad.app.util.Arabic
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * الجسر الوحيد بين الوحدة والتطبيق: يوم الصلاة من PrayerSense، والأرقام من الفورمات الوحيد.
 * الوحدة مبتحسبش مواقيت ومبتنسّقش أرقام بنفسها.
 */
class AppDayPorts(private val settings: () -> Settings) : PrayerSensePort, ArabicPort {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    override fun dayContaining(now: Instant): LocalDate =
        PrayerSense.prayerDayOf(now.atZone(zone), settings())

    override fun timesFor(day: LocalDate): DayTimes {
        val t = PrayerSense.timesFor(day, zone, settings())
        return DayTimes(
            day = day,
            zone = zone,
            fajr = t.fajr.atZone(zone).toInstant(),
            sunrise = t.sunrise.atZone(zone).toInstant(),
            dhuhr = t.dhuhr.atZone(zone).toInstant(),
            asr = t.asr.atZone(zone).toInstant(),
            maghrib = t.maghrib.atZone(zone).toInstant(),
            isha = t.isha.atZone(zone).toInstant(),
            nextFajr = t.nextFajr.atZone(zone).toInstant()
        )
    }

    override fun digits(value: Int): String = Arabic.digits(value.toString())

    override fun clock(at: Instant, zone: ZoneId): String {
        val t = at.atZone(zone).toLocalTime()
        return Arabic.clock(t.hour, t.minute)
    }
}
