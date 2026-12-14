package eg.masaad.app.util

import eg.masaad.app.net.ProviderError
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * أي خطأ بيوصل للشاشة بيتحوّل لجملة عربي كتبناها.
 * نص المكتبة بيفضل في اللوج، مش في وش المستخدم.
 */
object Errors {

    fun arabic(t: Throwable): String = when {
        t is UnknownHostException -> "مفيش نت. جرّب لما الاتصال يرجع."
        t is SocketTimeoutException -> "الخدمة اتأخرت عن الرد. جرّب تاني."
        t is ProviderError && t.code == 429 -> "الخدمات مشغولة دلوقتي. استنى شوية وجرّب تاني."
        t is ProviderError && t.code == 402 -> "الخدمة دي طلبت فلوس. شلناها من الطابور."
        t is ProviderError && t.code >= 500 -> "خدمة الموديل واقعة. جرّب تاني بعد شوية."
        t is ProviderError -> "الخدمة رفضت الطلب. جرّب تاني."
        t is IOException && (t.message ?: "").contains("اتوقف") -> "اتوقف"
        t is IOException -> "الاتصال اتقطع في النص. جرّب تاني."
        t is SecurityException -> "التطبيق مش مسموح له يعمل الحاجة دي."
        else -> "حصلت مشكلة. جرّب تاني."
    }
}
