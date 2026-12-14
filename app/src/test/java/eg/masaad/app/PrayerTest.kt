package eg.masaad.app

import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import eg.masaad.app.util.Arabic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** حساب المواقيت نفسه: أرقام معقولة لبلبيس، والطرق مختلفة، والفروق بتتطبق بالظبط. */
class PrayerTest {

    private val zone = ZoneId.of("Africa/Cairo")
    private val lat = 30.4206
    private val lon = 31.5736
    private val day = LocalDate.of(2026, 12, 14)

    @Test
    fun egyptMethodIsPlausibleForBilbeisInDecember() {
        val t = PrayerCalc.times(day, lat, lon, zone, PrayerMethod.EGYPT)
        assertTrue("fajr " + t.fajr, t.fajr.hour in 4..6)
        assertTrue("sunrise after fajr", t.sunrise.isAfter(t.fajr))
        assertTrue("dhuhr " + t.dhuhr, t.dhuhr.hour in 11..13)
        assertTrue("asr after dhuhr", t.asr.isAfter(t.dhuhr))
        assertTrue("maghrib " + t.maghrib, t.maghrib.hour in 16..19)
        assertTrue("isha after maghrib", t.isha.isAfter(t.maghrib))
        assertTrue("all five on the same day", t.five().all { it.second.toLocalDate() == day })
    }

    @Test
    fun methodsGiveDifferentFajr() {
        val egypt = PrayerCalc.times(day, lat, lon, zone, PrayerMethod.EGYPT)
        val isna = PrayerCalc.times(day, lat, lon, zone, PrayerMethod.ISNA)
        val diff = Duration.between(egypt.fajr, isna.fajr).toMinutes()
        assertTrue("egypt and ISNA fajr should differ by more than 10 minutes, was $diff", Math.abs(diff) > 10)
    }

    @Test
    fun offsetsShiftEachPrayerExactly() {
        val plain = PrayerCalc.times(day, lat, lon, zone, PrayerMethod.EGYPT)
        val shifted = PrayerCalc.times(
            day, lat, lon, zone, PrayerMethod.EGYPT,
            mapOf("fajr" to 10, "dhuhr" to -5, "asr" to 3, "maghrib" to 2, "isha" to -7)
        )
        assertEquals(10, Duration.between(plain.fajr, shifted.fajr).toMinutes())
        assertEquals(-5, Duration.between(plain.dhuhr, shifted.dhuhr).toMinutes())
        assertEquals(3, Duration.between(plain.asr, shifted.asr).toMinutes())
        assertEquals(2, Duration.between(plain.maghrib, shifted.maghrib).toMinutes())
        assertEquals(-7, Duration.between(plain.isha, shifted.isha).toMinutes())
    }

    @Test
    fun nextPrayerRollsOverMidnight() {
        val lateNight = ZonedDateTime.of(day, java.time.LocalTime.of(23, 50), zone)
        val next = PrayerCalc.next(lateNight, lat, lon, PrayerMethod.EGYPT, emptyMap())
        assertEquals("الفجر", next.name)
        assertEquals("next day", day.plusDays(1), next.at.toLocalDate())
    }

    @Test
    fun countdownTextIsArabicAndMovesDown() {
        val a = Arabic.countdown(Duration.ofMinutes(125).toMillis())
        val b = Arabic.countdown(Duration.ofMinutes(3).toMillis())
        assertTrue("countdown not Arabic: $a", a.startsWith("باقي"))
        assertTrue("hours should appear: $a", a.contains("س"))
        assertTrue("minutes should appear: $b", b.contains("د"))
        assertEquals("دلوقتي", Arabic.countdown(0))
    }
}
