package eg.masaad.app.khallasni

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * The app has exactly one formatter. This module never formats a digit itself:
 * every number, clock time and weekday name goes through [Nums], and at startup
 * the app installs its own implementation (Arabic.digits / Arabic.clock /
 * Arabic.weekday) with [Nums.install]. Until then [RamziText] answers, so the
 * tests and the desktop preview run with no Android code at all.
 */
interface TextPort {
    fun digits(value: Long): String
    fun clock(time: LocalTime): String
    fun weekday(day: DayOfWeek): String
    fun month(month: Int): String
}

/** Digits stay Latin (0-9) whatever the device locale is. */
object Nums {

    @Volatile
    private var port: TextPort = RamziText

    fun install(textPort: TextPort) {
        port = textPort
    }

    fun current(): TextPort = port

    fun digits(value: Long): String = port.digits(value)

    fun digits(value: Int): String = port.digits(value.toLong())

    fun clock(time: LocalTime): String = port.clock(time)

    fun weekday(day: DayOfWeek): String = port.weekday(day)

    fun month(month: Int): String = port.month(month)

    fun dayMonth(date: LocalDate): String = "${port.digits(date.dayOfMonth.toLong())} ${port.month(date.monthValue)}"

    fun fullDay(date: LocalDate): String = "${port.weekday(date.dayOfWeek)} ${dayMonth(date)}"
}

/**
 * The built-in formatter: Egyptian Arabic names, Latin digits, grouped thousands.
 * It is the preview and test implementation; the app installs its own.
 */
object RamziText : TextPort {

    private val clockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm", Locale.ROOT)

    override fun digits(value: Long): String {
        val text = abs(value).toString()
        val out = StringBuilder()
        var counted = 0
        var index = text.length - 1
        while (index >= 0) {
            out.append(text[index])
            counted++
            if (counted % 3 == 0 && index > 0) out.append(',')
            index--
        }
        val body = out.reverse().toString()
        return if (value < 0) "-$body" else body
    }

    override fun clock(time: LocalTime): String {
        val body = clockFormat.format(time)
        return if (time.hour < 12) "$body ص" else "$body م"
    }

    override fun weekday(day: DayOfWeek): String = when (day) {
        DayOfWeek.SATURDAY -> "السبت"
        DayOfWeek.SUNDAY -> "الأحد"
        DayOfWeek.MONDAY -> "الاتنين"
        DayOfWeek.TUESDAY -> "التلات"
        DayOfWeek.WEDNESDAY -> "الأربع"
        DayOfWeek.THURSDAY -> "الخميس"
        DayOfWeek.FRIDAY -> "الجمعة"
    }

    override fun month(month: Int): String = when (month) {
        1 -> "يناير"
        2 -> "فبراير"
        3 -> "مارس"
        4 -> "أبريل"
        5 -> "مايو"
        6 -> "يونيو"
        7 -> "يوليو"
        8 -> "أغسطس"
        9 -> "سبتمبر"
        10 -> "أكتوبر"
        11 -> "نوفمبر"
        else -> "ديسمبر"
    }
}
