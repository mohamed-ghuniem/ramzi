package eg.masaad.app

import eg.masaad.app.data.Cities
import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * التحويل مرة واحدة: الإزاحة اليدوية بتزح كل المواقيت بنفس المقدار،
 * والتوقيت الصيفي بيتحسب من المنطقة مش من رقم ثابت.
 */
class ClockShiftTest {

    private val c = Cities.byName("بلبيس")!!

    private fun at(y: Int, mo: Int, d: Int, zone: String = "Africa/Cairo"): ZonedDateTime =
        ZonedDateTime.of(y, mo, d, 12, 0, 0, 0, ZoneId.of(zone))

    @Test
    fun manualShiftMovesEverythingByTheSameAmount() {
        val base = PrayerCalc.today(at(2026, 12, 14), c.lat, c.lon, PrayerMethod.EGYPT, emptyMap(), 0)
        val plus = PrayerCalc.today(at(2026, 12, 14), c.lat, c.lon, PrayerMethod.EGYPT, emptyMap(), 60)
        listOf(base.fajr to plus.fajr, base.dhuhr to plus.dhuhr, base.isha to plus.isha).forEach { (a, b) ->
            assertEquals(60, java.time.Duration.between(a, b).toMinutes())
        }
    }

    @Test
    fun daylightSavingComesFromTheZoneNotAFixedOffset() {
        val winter = PrayerCalc.today(at(2026, 12, 14), c.lat, c.lon, PrayerMethod.EGYPT, emptyMap(), 0)
        val summer = PrayerCalc.today(at(2026, 7, 14), c.lat, c.lon, PrayerMethod.EGYPT, emptyMap(), 0)
        println("winter dhuhr=${winter.dhuhr} summer dhuhr=${summer.dhuhr}")
        /* الشتاء ١١:٤٨، الصيف ١٣:٠٠: ساعة توقيت صيفي + فرق الظهر الشمسي،
           ومش متأخر ساعتين (اللي هيبقى تحويل مزدوج) */
        assertEquals(11, winter.dhuhr.hour)
        assertEquals(13, summer.dhuhr.hour)
    }

    @Test
    fun aDateInsideDaylightSavingIsNotShiftedTwice() {
        val zone = ZoneId.of("Africa/Cairo")
        val jul = at(2026, 7, 14)
        assertEquals("+03:00", jul.offset.id)
        val t = PrayerCalc.today(jul, c.lat, c.lon, PrayerMethod.EGYPT, emptyMap(), 0)
        /* الظهر الشمسي في يوليو حول 13:00 بالتوقيت الصيفي لمصر */
        assert(t.dhuhr.hour == 12 || t.dhuhr.hour == 13) { "dhuhr=${t.dhuhr}" }
    }
}
