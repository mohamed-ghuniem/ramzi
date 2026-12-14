package eg.masaad.app.prayday.port

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The app's single day model (prayer/PrayerSense), narrowed to the four facts this module needs.
 * The integrator implements this with a one-line delegation to PrayerSense. This module never
 * computes prayer times on the app path.
 */
interface PrayerSensePort {
    /** The prayer-day (fajr -> next fajr) that contains [now]. */
    fun dayContaining(now: Instant): LocalDate
    /** Prayer times for the prayer-day that starts at fajr on [day]. */
    fun timesFor(day: LocalDate): DayTimes
}

/** The app's single formatter (Arabic.clock / Arabic.digits). Nothing here formats digits locally. */
interface ArabicPort {
    fun digits(value: Int): String
    fun clock(at: Instant, zone: ZoneId): String
}

/** Six prayer events plus the next fajr, as absolute instants. Produced by PrayerSense. */
data class DayTimes(
    val day: LocalDate,
    val zone: ZoneId,
    val fajr: Instant,
    val sunrise: Instant,
    val dhuhr: Instant,
    val asr: Instant,
    val maghrib: Instant,
    val isha: Instant,
    val nextFajr: Instant,
) {
    fun at(prayer: Prayer): Instant = when (prayer) {
        Prayer.FAJR -> fajr
        Prayer.SUNRISE -> sunrise
        Prayer.DHUHR -> dhuhr
        Prayer.ASR -> asr
        Prayer.MAGHRIB -> maghrib
        Prayer.ISHA -> isha
    }

    fun timeline(): List<Instant> = listOf(fajr, sunrise, dhuhr, asr, maghrib, isha, nextFajr)

    fun isOrdered(): Boolean = timeline().zipWithNext().all { (a, b) -> a.isBefore(b) }

    fun contains(now: Instant): Boolean = !now.isBefore(fajr) && now.isBefore(nextFajr)
}

enum class Prayer(val ar: String) {
    FAJR("الفجر"),
    SUNRISE("الشروق"),
    DHUHR("الظهر"),
    ASR("العصر"),
    MAGHRIB("المغرب"),
    ISHA("العشاء"),
}
