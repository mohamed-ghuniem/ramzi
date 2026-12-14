package eg.masaad.app.prayer

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

enum class PrayerMethod(
    val id: String,
    val label: String,
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaMinutesAfterMaghrib: Int = 0
) {
    EGYPT("egypt", "الهيئة المصرية العامة للمساحة", 19.5, 17.5),
    MWL("mwl", "رابطة العالم الإسلامي", 18.0, 17.0),
    UMM_AL_QURA("ummalqura", "أم القرى", 18.5, 0.0, 90),
    ISNA("isna", "ISNA", 15.0, 15.0);

    companion object {
        fun byId(id: String): PrayerMethod = entries.firstOrNull { it.id == id } ?: EGYPT
    }
}

data class PrayerTimes(
    val fajr: LocalDateTime,
    val sunrise: LocalDateTime,
    val dhuhr: LocalDateTime,
    val asr: LocalDateTime,
    val maghrib: LocalDateTime,
    val isha: LocalDateTime
) {
    /** الصلوات الخمس بس، بالترتيب. */
    fun five(): List<Pair<String, LocalDateTime>> = listOf(
        "الفجر" to fajr,
        "الظهر" to dhuhr,
        "العصر" to asr,
        "المغرب" to maghrib,
        "العشاء" to isha
    )
}

data class NextPrayer(val name: String, val at: LocalDateTime, val following: String, val followingAt: LocalDateTime)

/**
 * حساب المواقيت محليًا من غير أي شبكة: موقع الشمس + زاوية كل صلاة.
 * نفس الطريقة اللي بتستخدمها الحاسبات الفلكية المعروفة.
 */
object PrayerCalc {

    private const val DEG = Math.PI / 180.0

    private fun julianDay(date: LocalDate): Double {
        var y = date.year
        var m = date.monthValue
        val d = date.dayOfMonth
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private fun sunDeclinationAndEqTime(days: Double): Pair<Double, Double> {
        val g = (357.529 + 0.98560028 * days) * DEG
        val q = 280.459 + 0.98564736 * days
        val l = (q + 1.915 * sin(g) + 0.020 * sin(2 * g)) * DEG
        val e = (23.439 - 0.00000036 * days) * DEG
        val ra = atan2(cos(e) * sin(l), cos(l)) / DEG / 15.0
        var eq = q / 15.0 - ra
        eq = ((eq + 12.0) % 24.0 + 24.0) % 24.0 - 12.0
        val decl = asin(sin(e) * sin(l)) / DEG
        return decl to eq
    }

    private fun hourAngle(angleDeg: Double, lat: Double, decl: Double): Double {
        val cosH = (-sin(angleDeg * DEG) - sin(lat * DEG) * sin(decl * DEG)) /
            (cos(lat * DEG) * cos(decl * DEG))
        if (cosH > 1.0 || cosH < -1.0) return Double.NaN
        return acos(cosH) / DEG / 15.0
    }

    private fun asrHourAngle(lat: Double, decl: Double): Double {
        val shadow = 1.0
        val angle = atan(1.0 / (shadow + tan(abs(lat - decl) * DEG)))
        val cosH = (sin(angle) - sin(lat * DEG) * sin(decl * DEG)) /
            (cos(lat * DEG) * cos(decl * DEG))
        if (cosH > 1.0 || cosH < -1.0) return Double.NaN
        return acos(cosH) / DEG / 15.0
    }

    fun times(
        date: LocalDate,
        lat: Double,
        lon: Double,
        zone: ZoneId,
        method: PrayerMethod,
        offsets: Map<String, Int> = emptyMap(),
        shiftMinutes: Int = 0
    ): PrayerTimes {
        val jd = julianDay(date)
        val days = jd - 2451545.0
        val (decl, eq) = sunDeclinationAndEqTime(days)
        val tzHours = date.atStartOfDay(zone).offset.totalSeconds / 3600.0

        val dhuhrH = 12.0 + tzHours - lon / 15.0 - eq
        val riseH = hourAngle(0.833, lat, decl)
        val asrH = asrHourAngle(lat, decl)
        val fajrH = hourAngle(method.fajrAngle, lat, decl)

        val base = date.atStartOfDay()
        /* الإزاحة اليدوية للساعة بتتطبّق هنا مرة واحدة بس، مع فروق الصلوات،
           فمفيش فرصة إن الوقت يتزح مرتين */
        fun at(hours: Double, offsetMin: Int): LocalDateTime =
            base.plusMinutes((hours * 60.0).roundToLong() + offsetMin + shiftMinutes)

        val maghribHours = dhuhrH + riseH
        val ishaHours = if (method.ishaMinutesAfterMaghrib > 0) {
            maghribHours + method.ishaMinutesAfterMaghrib / 60.0
        } else {
            dhuhrH + hourAngle(method.ishaAngle, lat, decl)
        }

        return PrayerTimes(
            fajr = at(dhuhrH - fajrH, offsets["fajr"] ?: 0),
            sunrise = at(dhuhrH - riseH, 0),
            dhuhr = at(dhuhrH, offsets["dhuhr"] ?: 0),
            asr = at(dhuhrH + asrH, offsets["asr"] ?: 0),
            maghrib = at(maghribHours, offsets["maghrib"] ?: 0),
            isha = at(ishaHours, offsets["isha"] ?: 0)
        )
    }

    fun today(
        now: ZonedDateTime, lat: Double, lon: Double, method: PrayerMethod,
        offsets: Map<String, Int>, shiftMinutes: Int = 0
    ): PrayerTimes = times(now.toLocalDate(), lat, lon, now.zone, method, offsets, shiftMinutes)

    fun next(
        now: ZonedDateTime, lat: Double, lon: Double, method: PrayerMethod,
        offsets: Map<String, Int>, shiftMinutes: Int = 0
    ): NextPrayer {
        val todaySet = times(now.toLocalDate(), lat, lon, now.zone, method, offsets, shiftMinutes)
        val tomorrowSet = times(now.toLocalDate().plusDays(1), lat, lon, now.zone, method, offsets, shiftMinutes)
        val all = todaySet.five() + tomorrowSet.five()
        val nowLocal = now.toLocalDateTime()
        for (i in all.indices) {
            val (name, at) = all[i]
            if (at.isAfter(nowLocal)) {
                val next = all.getOrNull(i + 1) ?: (name to at)
                return NextPrayer(name, at, next.first, next.second)
            }
        }
        return NextPrayer(todaySet.five().first().first, tomorrowSet.fajr, tomorrowSet.five()[1].first, tomorrowSet.dhuhr)
    }
}
