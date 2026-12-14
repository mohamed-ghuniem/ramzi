package eg.masaad.app.data

import androidx.room.TypeConverter

/**
 * عمود مشفّر. النوع ده بيخلي التشفير في طبقة التخزين نفسها،
 * مش غلاف حوالينها: اللي في ملف قاعدة البيانات مشفّر فعلًا.
 */
data class Secret(val v: String = "") {
    override fun toString(): String = v
}

class Converters {
    @TypeConverter
    fun toDb(value: Secret): String = Crypto.encrypt(value.v)

    @TypeConverter
    fun fromDb(value: String): Secret = Secret(Crypto.decrypt(value))
}
