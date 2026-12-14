package eg.masaad.app

import org.junit.Test
import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

/** مسبار: التاريخ الهجري والقبلة قبل ما نبني عليهم. */
class HijriQiblaProbeTest {

    @Test
    fun hijriForToday() {
        val d = LocalDate.of(2026, 12, 14)
        val h = HijrahDate.from(d)
        val fmt = DateTimeFormatter.ofPattern("d MMMM y", Locale("ar"))
        println("HIJRI " + d + " -> " + h.format(fmt) + " | raw=" + h)
        println("variant=" + HijrahChronology.INSTANCE.calendarType)
    }

    @Test
    fun qiblaBearingForBilbeis() {
        val lat = 30.42167
        val lon = 31.55917
        val kLat = 21.4225
        val kLon = 39.8262
        val phi1 = Math.toRadians(lat)
        val phi2 = Math.toRadians(kLat)
        val dLon = Math.toRadians(kLon - lon)
        val y = sin(dLon)
        val x = cos(phi1) * tan(phi2) - sin(phi1) * cos(dLon)
        var brg = Math.toDegrees(atan2(y, x))
        if (brg < 0) brg += 360.0
        println("QIBLA bilbeis = " + String.format("%.1f", brg))
    }
}
