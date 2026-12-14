package eg.masaad.app

import eg.masaad.app.data.Settings
import eg.masaad.app.prayer.PrayerSense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * يوم الصلاة اللي الوحدات هتقراه: من فجر لفجر، سبع لحظات بترتيبها،
 * وقبل الفجر لسه في اليوم اللي فات.
 */
class PrayerDayTimesTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val s = Settings(city = "بلبيس", lat = 30.42167, lon = 31.55917)

    private fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 14, h, m, 0, 0, cairo)

    @Test
    fun afterFajrTheDayIsToday() {
        assertEquals(LocalDate.of(2026, 12, 14), PrayerSense.prayerDayOf(at(5, 30), s))
        assertEquals(LocalDate.of(2026, 12, 14), PrayerSense.prayerDayOf(at(15, 0), s))
        assertEquals(LocalDate.of(2026, 12, 14), PrayerSense.prayerDayOf(at(23, 59), s))
    }

    @Test
    fun beforeFajrItIsStillYesterdaysPrayerDay() {
        assertEquals(LocalDate.of(2026, 12, 13), PrayerSense.prayerDayOf(at(3, 0), s))
        assertEquals(LocalDate.of(2026, 12, 13), PrayerSense.prayerDayOf(at(0, 30), s))
    }

    @Test
    fun sevenOrderedMomentsMatchingThePublishedTimes() {
        val t = PrayerSense.timesFor(LocalDate.of(2026, 12, 14), cairo, s)
        assertTrue("اللحظات مش بترتيبها", t.isOrdered())
        assertEquals(7, t.all().size)
        assertEquals("05:09", String.format("%02d:%02d", t.fajr.hour, t.fajr.minute))
        assertEquals("06:42", String.format("%02d:%02d", t.sunrise.hour, t.sunrise.minute))
        assertEquals("11:48", String.format("%02d:%02d", t.dhuhr.hour, t.dhuhr.minute))
        assertEquals("14:36", String.format("%02d:%02d", t.asr.hour, t.asr.minute))
        assertEquals("16:54", String.format("%02d:%02d", t.maghrib.hour, t.maghrib.minute))
        assertEquals("18:18", String.format("%02d:%02d", t.isha.hour, t.isha.minute))
        assertEquals("فجر بكرة", LocalDate.of(2026, 12, 15), t.nextFajr.toLocalDate())
    }

    @Test
    fun theDayContainsItsOwnMomentsAndNotTheNeighbours() {
        val t = PrayerSense.timesFor(LocalDate.of(2026, 12, 14), cairo, s)
        assertTrue(t.contains(t.fajr))
        assertTrue(t.contains(t.isha))
        assertFalse("فجر بكرة مش من النهاردة", t.contains(t.nextFajr))
        assertFalse("فجر امبارح مش من النهاردة", t.contains(t.fajr.minusMinutes(1)))
    }
}
