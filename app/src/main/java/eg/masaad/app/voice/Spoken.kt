package eg.masaad.app.voice

/**
 * الشكل المنطوق، مكان واحد. اللي على الشاشة بيفضل زي ما هو بالأرقام العربية،
 * واللي بيتقال بيتحوّل لكلام: الأرقام الهندية بتتشال من محرّك النطق فبتضيع الأرقام كلها.
 * القواعد دي مأخوذة من قياس فعلي على الصوت الرجالي، مش تخمين.
 */
object Spoken {

    private val ones = arrayOf(
        "صفر", "واحد", "اتنين", "تلاتة", "أربعة", "خمسة", "ستة", "سبعة", "تمانية", "تسعة",
        "عشرة", "حداشر", "اتناشر", "تلتاشر", "أربعتاشر", "خمستاشر", "ستاشر", "سبعتاشر",
        "تمنتاشر", "تسعتاشر"
    )
    private val tens = arrayOf("", "", "عشرين", "تلاتين", "أربعين", "خمسين")

    /* من ٣ لـ١٠ قبل الاسم بنقول: تلات دقايق، مش تلاتة دقايق */
    private val construct = arrayOf("", "واحد", "اتنين", "تلات", "أربع", "خمس", "ست", "سبع", "تمان", "تسع", "عشر")

    /** 0..59 بالكلام: ٢٢ → اتنين وعشرين */
    fun number(n: Int): String {
        val v = ((n % 60) + 60) % 60
        if (v < 20) return ones[v]
        val t = tens[v / 10]
        val u = v % 10
        return if (u == 0) t else ones[u] + " و" + t
    }

    private fun unit(n: Int, noun: String): String =
        if (n in 3..10) construct[n] + " " + noun else number(n) + " " + noun

    /** ٢ س ١٤ د → "ساعتين وأربعتاشر دقايق" */
    fun duration(hours: Int, minutes: Int): String {
        val parts = ArrayList<String>(2)
        when {
            hours == 1 -> parts.add("ساعة")
            hours == 2 -> parts.add("ساعتين")
            hours > 2 -> parts.add(unit(hours, "ساعات"))
        }
        when {
            minutes == 1 -> parts.add("دقيقة")
            minutes == 2 -> parts.add("دقيقتين")
            minutes > 2 -> parts.add(unit(minutes, "دقايق"))
        }
        return parts.joinToString(" و")
    }

    /** "باقي ٢ س ١٤ د" على الشاشة → "فاضل ساعتين وأربعتاشر دقايق" للسمع */
    fun countdown(hours: Int, minutes: Int): String {
        val d = duration(hours, minutes)
        return if (d.isEmpty()) "الوقت جه" else "فاضل $d"
    }

    /** ٦:٤٢ → "ستة واتنين وأربعين" (بنظام ١٢ ساعة) */
    fun clock(hour24: Int, minute: Int): String {
        val h = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val hh = when (h) {
            1 -> "واحدة"
            2 -> "اتنين"
            else -> number(h)
        }
        return if (minute == 0) hh else "$hh و${number(minute)}"
    }

    fun sunrise(hour24: Int, minute: Int): String = "الشروق الساعة " + clock(hour24, minute)

    fun sunset(hour24: Int, minute: Int): String = "المغرب الساعة " + clock(hour24, minute)

    /** بعدها العصر ١٤:٣٢ · الهيئة المصرية → "بعدها العصر الساعة اتنين وتلاتين" (اسم الهيئة بيتشال) */
    fun followingPrayer(name: String, hour24: Int, minute: Int): String =
        "بعدها $name الساعة " + clock(hour24, minute)

    fun prayerNow(name: String, hour24: Int, minute: Int): String =
        "دخل وقت $name، الساعة " + clock(hour24, minute)

    /** الفاصلة بعد الفل بتصلّح نطق النداء في الصوت الرجالي */
    fun greeting(hour: Int): String = when {
        hour < 12 -> "صباح الفل، يا محمد"
        hour < 18 -> "مساء الخير، يا محمد"
        else -> "مسا النور، يا محمد"
    }

    fun errorLine(): String = "معلش، مقدرتش أرد عليك."

    fun offlineLine(): String = "مفيش اتصال دلوقتي، بس المواقيت والفواتير والذاكرة شغالين."

    /** أول كلمة في أي جملة من التطبيق بالمصري المذكر */
    fun firstPerson(text: String): String = text.replace("عايز", "عاوز")
}
