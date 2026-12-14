package eg.masaad.app.data

import eg.masaad.app.util.Arabic
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * فهرس البحث الأعمى: بنخزّن بصمة HMAC لكل كلمة بعد التوحيد، مش الكلمة نفسها.
 * الجزء ده صافي (مابيحتاجش Keystore) عشان يتختبر لوحده، والمفتاح بييجي من Crypto.
 */
object BlindIndex {

    /** الكلمات بعد التوحيد: من غير تشكيل، ولا تطويل، والحروف المتشابهة متوحّدة. */
    fun tokens(text: String): List<String> =
        Arabic.normalize(text).split(' ').filter { it.length > 1 }.distinct()

    fun fingerprint(token: String, key: ByteArray): String {
        if (token.isEmpty()) return ""
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        val digest = mac.doFinal(token.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        for (i in 0 until 8) sb.append(String.format("%02x", digest[i]))
        return sb.toString()
    }

    /** مدخل الفهرس المخزَّن لمجموعة نص. */
    fun entry(text: String, key: ByteArray): String =
        tokens(text).joinToString(" ") { fingerprint(it, key) }
}
