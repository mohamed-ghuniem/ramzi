package eg.masaad.app

import eg.masaad.app.data.Cities
import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import eg.masaad.app.util.Arabic
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class HomeRenderProbeTest {
    @Test
    fun whatTheTickWouldCompute() {
        println("ZONE=" + ZoneId.systemDefault())
        println("NOW=" + ZonedDateTime.now())
        val c = Cities.byName("بلبيس")!!
        for (z in listOf("Africa/Cairo", ZoneId.systemDefault().id, "UTC")) {
            val now = ZonedDateTime.now(ZoneId.of(z))
            val t = PrayerCalc.times(now.toLocalDate(), c.lat, c.lon, now.zone, PrayerMethod.EGYPT, emptyMap())
            println("zone=$z maghrib=${t.maghrib} clock=" + Arabic.clock(t.maghrib.hour, t.maghrib.minute) +
                " sunrise=" + t.sunrise + " dhuhr=" + t.dhuhr)
        }
    }
}
