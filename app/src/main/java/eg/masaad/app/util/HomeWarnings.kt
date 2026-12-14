package eg.masaad.app.util

/**
 * نص التحذير اللي بيظهر على الرئيسية. دالة صافية عشان تتختبر لوحدها،
 * والقاعدة إن أي فشل في الجدولة أو الإشعارات يبان للمستخدم، مايتخفيش.
 */
object HomeWarnings {
    fun text(scheduleError: String?, notificationsEnabled: Boolean): String {
        val lines = ArrayList<String>()
        if (!scheduleError.isNullOrBlank()) lines.add("· " + scheduleError)
        if (!notificationsEnabled) lines.add("الإشعارات مقفولة من إعدادات التطبيق، فالتذكيرات مش هتوصل")
        return lines.joinToString("\n")
    }
}
