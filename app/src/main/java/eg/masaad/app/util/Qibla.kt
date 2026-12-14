package eg.masaad.app.util

import kotlin.math.*

/** اتجاه القبلة من أي نقطة على الأرض، بالدرجات من الشمال الحقيقي. */
object Qibla {

    const val KAABA_LAT = 21.4225
    const val KAABA_LON = 39.8262

    fun bearing(lat: Double, lon: Double): Double {
        val phi1 = Math.toRadians(lat)
        val phi2 = Math.toRadians(KAABA_LAT)
        val dLon = Math.toRadians(KAABA_LON - lon)
        val y = sin(dLon)
        val x = cos(phi1) * tan(phi2) - sin(phi1) * cos(dLon)
        var deg = Math.toDegrees(atan2(y, x))
        if (deg < 0) deg += 360.0
        return deg
    }

    /** أقرب اتجاه بالكلام، للشرح تحت البوصلة */
    fun directionName(deg: Double): String = when {
        deg < 22.5 || deg >= 337.5 -> "شمال"
        deg < 67.5 -> "شمال شرق"
        deg < 112.5 -> "شرق"
        deg < 157.5 -> "جنوب شرق"
        deg < 202.5 -> "جنوب"
        deg < 247.5 -> "جنوب غرب"
        deg < 292.5 -> "غرب"
        else -> "شمال غرب"
    }
}
