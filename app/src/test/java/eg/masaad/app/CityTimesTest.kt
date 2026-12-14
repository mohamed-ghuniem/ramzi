package eg.masaad.app

import eg.masaad.app.data.Cities
import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * المدينة لازم تغيّر المواقيت فعليًا: نفس اليوم، نفس الطريقة، إحداثيات مختلفة.
 */
class CityTimesTest {

    private val day = ZonedDateTime.of(2026, 12, 14, 6, 0, 0, 0, ZoneId.of("Africa/Cairo"))

    private fun times(city: String): Map<String, String> {
        val c = Cities.byName(city)!!
        val t = PrayerCalc.today(day, c.lat, c.lon, PrayerMethod.EGYPT, emptyMap())
        return listOf(
            "الفجر" to t.fajr, "الشروق" to t.sunrise, "الظهر" to t.dhuhr,
            "العصر" to t.asr, "المغرب" to t.maghrib, "العشاء" to t.isha
        ).associate { (k, v) -> k to String.format("%02d:%02d", v.hour, v.minute) }
    }

    @Test
    fun eachCityHasItsOwnTimes() {
        val bilbeis = times("بلبيس")
        val faqus = times("فاقس".replace("فاقس", "فاقوس"))
        val zagazig = times("الزقازيق")
        val cairo = times("القاهرة")
        println("بلبيس  = $bilbeis")
        println("فاقوس  = $faqus")
        println("الزقازيق = $zagazig")
        println("القاهرة = $cairo")
        assertNotEquals("فاقوس لازم تختلف عن بلبيس", bilbeis, faqus)
        assertNotEquals("الزقازيق لازم تختلف عن بلبيس", bilbeis, zagazig)
    }

    @Test
    fun coordinatesComeFromTheCityList() {
        assert(Cities.byName("فاقوس")!!.lat > 30.7)
        assert(Cities.byName("الزقازيق")!!.lon < 31.51)
    }
}
