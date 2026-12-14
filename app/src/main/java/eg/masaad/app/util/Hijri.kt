package eg.masaad.app.util

import java.time.LocalDate
import java.time.chrono.HijrahChronology
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * التاريخ الهجري: بيتحسب بتقويم أم القرى، وبيتعرض دايمًا مع كلمة "محسوب"،
 * لأن مصر بتعتمد الرؤية. الفرق بيتظبط من الإعدادات (± يومين).
 */
object Hijri {

    private val fmt = DateTimeFormatter.ofPattern("d MMMM y", Locale("ar"))

    fun of(date: LocalDate, shiftDays: Int): HijrahDate {
        val base = HijrahDate.from(date)
        return if (shiftDays == 0) base else base.plus(shiftDays.toLong(), java.time.temporal.ChronoUnit.DAYS)
    }

    /** ٥ رجب ١٤٤٨ */
    fun label(date: LocalDate, shiftDays: Int): String =
        Arabic.digits(of(date, shiftDays).format(fmt))

    fun isUmmAlQura(): Boolean =
        HijrahChronology.INSTANCE.calendarType.contains("umalqura", ignoreCase = true)
}
