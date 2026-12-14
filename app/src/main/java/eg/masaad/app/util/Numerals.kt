package eg.masaad.app.util

/**
 * الأرقام: لاتينية أو هندية، في مكان واحد.
 * الافتراضي لاتيني في المواقيت لأن ٥ الهندية بتتقري صفر على الشاشة،
 * وده خطأ في وقت صلاة مش شكل.
 */
object Numerals {

    private const val AR = "\u0660\u0661\u0662\u0663\u0664\u0665\u0666\u0667\u0668\u0669"

    /**
     * Latin digits, always, and never left to the device locale.
     *
     * There is no toggle any more: the owner's rule is that every numeral in the app is
     * Latin and explicit, so anything that reaches a screen comes back as 0..9 whatever
     * it started as.
     */
    fun format(input: String): String = outgoing(input)

    /**
     * الخروج: أي نص جاي من برّه (رد الموديل، ملف، لوحة مفاتيح) بيتظبط على الإعداد
     * قبل ما يترسم. الموديل بيكتب ٩ مهما قلت له، والقرار بتاع صاحب التطبيق هو اللي بيمشي.
     */
    fun outgoing(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            sb.append(
                when {
                    c in '\u0660'..'\u0669' -> ('0' + (c - '\u0660'))
                    /* الفاصلة العشرية: ١٢٣٫٤٥ لازم تبقى 123.45 */
                    c == '\u066B' -> '.'
                    else -> c
                }
            )
        }
        return sb.toString()
    }
}
