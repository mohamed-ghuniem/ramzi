package eg.masaad.app.khallasni

import eg.masaad.app.util.Numerals
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale

/**
 * الفورمات الوحيد في التطبيق، بيتركب في الوحدة مرة واحدة عند الإقلاع.
 * الوحدة مبتحسبش رقم بنفسها: كل رقم ووقت ويوم بيمر من هنا، فالإعداد بتاع الأرقام بيمشي عليه.
 */
object AppText : TextPort {

    override fun digits(value: Long): String = Numerals.format(grouped(value))

    override fun clock(time: LocalTime): String =
        Numerals.format(String.format(Locale.US, "%02d:%02d", time.hour, time.minute))

    override fun weekday(day: DayOfWeek): String = when (day) {
        DayOfWeek.SATURDAY -> "السبت"
        DayOfWeek.SUNDAY -> "الحد"
        DayOfWeek.MONDAY -> "الاتنين"
        DayOfWeek.TUESDAY -> "التلات"
        DayOfWeek.WEDNESDAY -> "الأربع"
        DayOfWeek.THURSDAY -> "الخميس"
        DayOfWeek.FRIDAY -> "الجمعة"
    }

    override fun month(month: Int): String = MONTHS[(month - 1).coerceIn(0, 11)]

    private val MONTHS = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    /** 1250 → 1,250 عشان المبالغ تتقري بسرعة */
    private fun grouped(value: Long): String {
        val negative = value < 0
        val text = kotlin.math.abs(value).toString()
        val out = StringBuilder()
        var counted = 0
        for (i in text.length - 1 downTo 0) {
            out.append(text[i])
            counted++
            if (counted % 3 == 0 && i > 0) out.append(',')
        }
        val body = out.reverse().toString()
        return if (negative) "-" + body else body
    }
}
