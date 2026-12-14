package eg.masaad.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * التشفير على الجهاز: مفتاح AES-256 جوّه Android Keystore، مش بيتسجل ومش بيتصدّر.
 * كل نص بيتشفر بـAES/GCM/NoPadding بـIV جديد، فالملف لو اتنسخ لوحده يبقى بلا معنى.
 */
object Crypto {

    private const val KEY_ALIAS = "ramzi_master_v1"
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val PREFIX = "v1:"
    private const val HMAC_PREF = "ramzi_blind_key"
    private const val HMAC_PREF_FILE = "ramzi_crypto"

    private val lock = Any()

    private fun key(): SecretKey = synchronized(lock) {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        existing?.secretKey ?: run {
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            gen.init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            gen.generateKey()
        }
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val out = ByteArray(1 + iv.size + ct.size)
        out[0] = iv.size.toByte()
        System.arraycopy(iv, 0, out, 1, iv.size)
        System.arraycopy(ct, 0, out, 1 + iv.size, ct.size)
        return PREFIX + Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decrypt(blob: String): String {
        if (blob.isEmpty()) return ""
        if (!blob.startsWith(PREFIX)) return blob
        return runCatching {
            val raw = Base64.decode(blob.substring(PREFIX.length), Base64.NO_WRAP)
            val ivLen = raw[0].toInt()
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val ct = raw.copyOfRange(1 + ivLen, raw.size)
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(c.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }

    /**
     * فهرس أعمى للبحث: بنخزّن بصمة HMAC لكل كلمة، مش الكلمة نفسها،
     * فالبحث بالعربي شغال من غير ما نص الرسالة يبقى مقروء في الملف.
     */
    private fun hmacKey(): ByteArray {
        val prefs = eg.masaad.app.MasaadApp.instance?.getSharedPreferences(HMAC_PREF_FILE, 0) ?: return ByteArray(32)
        val stored = prefs.getString(HMAC_PREF, null)
        if (stored != null) {
            val plain = decrypt(stored)
            if (plain.isNotEmpty()) return Base64.decode(plain, Base64.NO_WRAP)
        }
        val fresh = ByteArray(32).also { SecureRandom().nextBytes(it) }
        prefs.edit().putString(HMAC_PREF, encrypt(Base64.encodeToString(fresh, Base64.NO_WRAP))).apply()
        return fresh
    }

    fun blindToken(token: String): String = BlindIndex.fingerprint(token, hmacKey())

    fun blind(text: String): String = BlindIndex.entry(text, hmacKey())
}
