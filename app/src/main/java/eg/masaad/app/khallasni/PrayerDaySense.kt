package eg.masaad.app.khallasni

import eg.masaad.app.data.Settings
import eg.masaad.app.prayer.PrayerSense
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * الجسر الوحيد بين الوحدة واليوم بتاع التطبيق: PrayerSense.
 * مفيش حساب مواقيت هنا، ومفيش فكرة تانية عن اليوم.
 */
class PrayerDaySense(private val settings: () -> Settings) : DaySense {

    override val zone: ZoneId get() = ZoneId.systemDefault()

    override fun today(now: Instant): LocalDate = now.atZone(zone).toLocalDate()

    private fun state(now: Instant) =
        PrayerSense.state(ZonedDateTime.ofInstant(now, zone), settings())

    override fun currentNameAr(now: Instant): String? =
        runCatching { state(now).currentName }.getOrNull()

    override fun nextNameAr(now: Instant): String? =
        runCatching { state(now).nextName }.getOrNull()

    override fun minutesToNext(now: Instant): Int? =
        runCatching { state(now).minutesLeft.toInt() }.getOrNull()
}
