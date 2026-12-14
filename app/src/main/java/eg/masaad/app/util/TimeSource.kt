package eg.masaad.app.util

import java.time.ZonedDateTime

/**
 * مصدر الوقت في مكان واحد: بيخلي الوقت قابل للاختبار من غير ما نستنى الساعة الحقيقية،
 * وبيخلي كل الشاشات تتفق على نفس "الآن".
 */
object TimeSource {
    @Volatile
    var now: () -> ZonedDateTime = { ZonedDateTime.now() }

    fun current(): ZonedDateTime = now()
}
