package eg.masaad.app.net

import android.content.Context

/**
 * صحة الخدمات محفوظة على الجهاز: الخدمة اللي قالت "استنى" بتفضل مستنية
 * حتى لو التطبيق اتقفل واتفتح تاني، ومش بنحاول نضربها من جديد.
 */
class ProviderHealth(ctx: Context) {

    private val prefs = ctx.getSharedPreferences("provider_health", Context.MODE_PRIVATE)

    fun until(pid: String): Long = prefs.getLong("until_" + pid, 0L)

    fun isCooling(pid: String): Boolean = until(pid) > System.currentTimeMillis()

    fun cool(pid: String, seconds: Int) {
        val secs = seconds.coerceIn(1, 3600)
        prefs.edit().putLong("until_" + pid, System.currentTimeMillis() + secs * 1000L).apply()
    }

    fun clear(pid: String) {
        prefs.edit().remove("until_" + pid).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    /** الخدمات المتاحة دلوقتي من غير تهدئة. */
    fun usableCount(ids: List<String>): Int = ids.count { !isCooling(it) }
}
