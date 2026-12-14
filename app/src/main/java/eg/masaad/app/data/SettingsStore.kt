package eg.masaad.app.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/* الإعدادات في SharedPreferences: ملف صغير، قراءة فورية، ومن غير DataStore
   وprotobuf اللي كانوا بياخدوا ٢ ميجا من حجم التطبيق. */
private const val SETTINGS_PREFS = "masaad_settings"
private const val UI_PREFS = "ramzi_ui"
private const val UI_THEME = "theme"
private const val UI_SCALE = "text_scale"

/** نوع الصوت اللي بيتكلم: رجل أو امرأة. الافتراضي رجل. */
enum class VoiceGender(val id: String, val label: String) {
    MALE("male", "صوت راجل"),
    FEMALE("female", "صوت ست");

    companion object {
        fun byId(id: String?): VoiceGender = entries.firstOrNull { it.id == id } ?: MALE
    }
}

data class Settings(
    val city: String = "بلبيس",
    val lat: Double = 30.4206,
    val lon: Double = 31.5736,
    val method: String = "egypt",
    val theme: String = "dark",
    val textScale: Float = 1.0f,
    val voice: Boolean = true,
    val voiceGender: String = VoiceGender.MALE.id,
    val adhanOn: Boolean = false,
    /* مصدر المكان: مدينة مختارة بإيده، ولا موقع التليفون */
    val citySource: String = "fixed",
    /* 0 = تلقائي من التليفون، ±1 = تصحيح يدوي للساعة، بيطبّق على كل حاجة وقتية */
    val clockShift: Int = 0,
    /* تصحيح التاريخ الهجري لمطابقة الرؤية: من -٢ لـ+٢ يوم */
    val hijriShift: Int = 0,
    /* "latin" أو "arabic" — بيطبّق على كل وقت وتاريخ في التطبيق */
    val numerals: String = "latin",
    /* آخر مدينة اختارها بنفسه، بنرجع لها لو مفيش تحديد موقع */
    val lastFixedCity: String = "بلبيس",
    val notifications: Boolean = true,
    val mode: String = "speed",
    val provider: String = "auto",
    val keyGroq: String = "",
    val keyCohere: String = "",
    val keyNvidia: String = "",
    val samples: String = "",
    val offFajr: Int = 0,
    val offDhuhr: Int = 0,
    val offAsr: Int = 0,
    val offMaghrib: Int = 0,
    val offIsha: Int = 0
) {
    fun offsets(): Map<String, Int> = mapOf(
        "fajr" to offFajr, "dhuhr" to offDhuhr, "asr" to offAsr,
        "maghrib" to offMaghrib, "isha" to offIsha
    )
}

class SettingsStore(private val ctx: Context) {

    @Volatile
    var cached: Settings = Settings()
        private set

    private val prefs by lazy { ctx.getSharedPreferences(SETTINGS_PREFS, 0) }

    private val state = MutableStateFlow(cached)

    /** نفس الواجهة القديمة: أي حد بيلاحظ الإعدادات بيلاحظها من هنا. */
    val flow: Flow<Settings> = state.asStateFlow()

    /**
     * قراءة سريعة قبل ما الواجهة تترسم: من SharedPreferences (ملف صغير) مش من DataStore،
     * عشان مايبقاش فيه قراءة تمنع الـmain thread وقت الإقلاع.
     */
    fun uiPrefs(): Pair<String, Float> {
        val p = ctx.getSharedPreferences(UI_PREFS, 0)
        return (p.getString(UI_THEME, "dark") ?: "dark") to p.getFloat(UI_SCALE, 1.0f)
    }

    private fun mirrorUi(s: Settings) {
        ctx.getSharedPreferences(UI_PREFS, 0).edit()
            .putString(UI_THEME, s.theme)
            .putFloat(UI_SCALE, s.textScale)
            .apply()
    }

    suspend fun load(): Settings {
        val s = materialize()
        cached = s
        state.value = s
        return s
    }

    /**
     * المخرج الوحيد لنوع الصوت: أي حاجة بتتكلم تقرا من هنا،
     * مش من التفضيلات كل مرة، فالتغيير بيوصل لكل مكان في نفس اللحظة.
     */
    fun voiceGender(): VoiceGender = VoiceGender.byId(cached.voiceGender)

    suspend fun save(s: Settings) {
        prefs.edit()
            .putString("city", s.city)
            .putFloat("lat", s.lat.toFloat())
            .putFloat("lon", s.lon.toFloat())
            .putString("method", s.method)
            .putString("theme", s.theme)
            .putFloat("textScale", s.textScale)
            .putBoolean("voice", s.voice)
            .putString("voiceGender", s.voiceGender)
            .putBoolean("notifications", s.notifications)
            .putString("mode", s.mode)
            .putString("provider", s.provider)
            .putString("keyGroq", Crypto.encrypt(s.keyGroq))
            .putString("keyCohere", Crypto.encrypt(s.keyCohere))
            .putString("keyNvidia", Crypto.encrypt(s.keyNvidia))
            .putString("samples", s.samples)
            .putInt("offFajr", s.offFajr)
            .putInt("offDhuhr", s.offDhuhr)
            .putInt("offAsr", s.offAsr)
            .putInt("offMaghrib", s.offMaghrib)
            .putInt("offIsha", s.offIsha)
            .putInt("clockShift", s.clockShift)
            .putInt("hijriShift", s.hijriShift)
            .putString("numerals", s.numerals)
            .putString("citySource", s.citySource)
            .putString("lastFixedCity", s.lastFixedCity)
            .apply()
        cached = s
        state.value = s
        mirrorUi(s)
    }

    private fun materialize() = Settings(
        city = prefs.getString("city", null) ?: "بلبيس",
        lat = prefs.getFloat("lat", 30.4206f).toDouble(),
        lon = prefs.getFloat("lon", 31.5736f).toDouble(),
        method = prefs.getString("method", null) ?: "egypt",
        theme = prefs.getString("theme", null) ?: "dark",
        textScale = prefs.getFloat("textScale", 1.0f),
        voice = prefs.getBoolean("voice", true),
        voiceGender = prefs.getString("voiceGender", null) ?: VoiceGender.MALE.id,
        adhanOn = prefs.getBoolean("adhanOn", false),
        citySource = prefs.getString("citySource", null) ?: "fixed",
        clockShift = prefs.getInt("clockShift", 0),
        hijriShift = prefs.getInt("hijriShift", 0),
        numerals = prefs.getString("numerals", null) ?: "latin",
        lastFixedCity = prefs.getString("lastFixedCity", null) ?: "بلبيس",
        notifications = prefs.getBoolean("notifications", true),
        mode = prefs.getString("mode", null) ?: "speed",
        provider = prefs.getString("provider", null) ?: "auto",
        keyGroq = Crypto.decrypt(prefs.getString("keyGroq", "") ?: ""),
        keyCohere = Crypto.decrypt(prefs.getString("keyCohere", "") ?: ""),
        keyNvidia = Crypto.decrypt(prefs.getString("keyNvidia", "") ?: ""),
        samples = prefs.getString("samples", "") ?: "",
        offFajr = prefs.getInt("offFajr", 0),
        offDhuhr = prefs.getInt("offDhuhr", 0),
        offAsr = prefs.getInt("offAsr", 0),
        offMaghrib = prefs.getInt("offMaghrib", 0),
        offIsha = prefs.getInt("offIsha", 0)
    )
}
