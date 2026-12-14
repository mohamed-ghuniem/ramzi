package eg.masaad.app.util

object Arabic {

    private val TASHKEEL = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")

    /** توحيد الحروف عشان البحث بالعربي يلاقي الشكلين. */
    fun normalize(input: String): String {
        var s = input.lowercase()
        s = TASHKEEL.replace(s, "")
        s = s.replace('\u0623', '\u0627').replace('\u0625', '\u0627').replace('\u0622', '\u0627')
        s = s.replace('\u0649', '\u064A').replace('\u0626', '\u064A').replace('\u0624', '\u0648')
        s = s.replace('\u0629', '\u0647')
        s = s.replace('\u0660', '0').replace('\u0661', '1').replace('\u0662', '2')
            .replace('\u0663', '3').replace('\u0664', '4').replace('\u0665', '5')
            .replace('\u0666', '6').replace('\u0667', '7').replace('\u0668', '8').replace('\u0669', '9')
        s = s.replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        return s.trim().replace(Regex("\\s+"), " ")
    }

    /* الأرقام بتتعزل بـFSI/PDI: علامة الوقف بعد الوقت تفضل في اتجاه العربي
       بدل ما تقفز على الناحية التانية من الرقم. */
    private val NUM_RUN = Regex("([0-9\u0660-\u0669]+(?::[0-9\u0660-\u0669]+)*)")

    fun isolateNumbers(input: String): String =
        NUM_RUN.replace(input) { "\u2068" + it.value + "\u2069" }

    /** بتحترم إعداد الأرقام: لاتيني (افتراضي) أو هندي */
    fun digits(input: String): String = Numerals.format(input)

    /** الجنيه المصري: ١٢٣٫٤٥ ج.م */
    fun egp(amount: Double): String {
        val rounded = String.format(java.util.Locale.US, "%.2f", amount)
        return digits(rounded) + " ج.م"
    }

    /** "باقي ٢ س ١٤ د" */
    fun countdown(millis: Long): String {
        if (millis <= 0) return "دلوقتي"
        val totalMin = millis / 60000
        val h = totalMin / 60
        val m = totalMin % 60
        val s = (millis / 1000) % 60
        val text = when {
            h > 0 -> "$h س $m د"
            m > 0 -> "$m د $s ث"
            else -> "$s ث"
        }
        return "باقي " + digits(text)
    }

    /** أسماء الأيام بالمصري */
    fun weekdayShort(day: Int): String = when (day) {
        1 -> "الاتنين"; 2 -> "التلات"; 3 -> "الأربع"; 4 -> "الخميس"
        5 -> "الجمعة"; 6 -> "السبت"; else -> "الحد"
    }

    fun clock(hour: Int, minute: Int): String =
        digits(String.format(java.util.Locale.US, "%d:%02d", hour, minute))
}
