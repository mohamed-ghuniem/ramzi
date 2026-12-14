package eg.masaad.app.data

import android.content.Context

/**
 * مسودة لكل محادثة على حدة: لو ساب نص وخرج ورجع، النص مستنيه،
 * ولو فتح محادثة تانية مش بيلاقي مسودة الأولى. المسودة مشفّرة زي أي نص تاني.
 */
object Drafts {

    private const val FILE = "ramzi_drafts"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(FILE, 0)

    private fun key(convId: Long) = "d$convId"

    fun save(ctx: Context, convId: Long, text: String) {
        if (convId <= 0L) return
        if (text.isBlank()) {
            prefs(ctx).edit().remove(key(convId)).apply()
        } else {
            prefs(ctx).edit().putString(key(convId), Crypto.encrypt(text)).apply()
        }
    }

    fun load(ctx: Context, convId: Long): String {
        if (convId <= 0L) return ""
        return Crypto.decrypt(prefs(ctx).getString(key(convId), "") ?: "")
    }

    fun clear(ctx: Context, convId: Long) {
        if (convId <= 0L) return
        prefs(ctx).edit().remove(key(convId)).apply()
    }
}
