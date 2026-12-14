package eg.masaad.app.ui

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import eg.masaad.app.MasaadApp
import eg.masaad.app.R
import eg.masaad.app.prayer.PrayerCalc
import eg.masaad.app.prayer.PrayerMethod
import eg.masaad.app.util.Arabic
import eg.masaad.app.util.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.time.Duration
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

class HomeFragment : Fragment(R.layout.fragment_home) {

    private val app by lazy { requireActivity().application as MasaadApp }
    private val handler = Handler(Looper.getMainLooper())

    /** كل اللي الشاشة بتعرضه في مكان واحد، عشان الرسم يبقى دالة نقيّة في الحالة. */
    data class HomeState(
        val greeting: String = "",
        val prayerLabel: String = "",
        val prayerName: String = "",
        val prayerTime: String = "",
        val countdown: String = "",
        val following: String = "",
        val weather: String = "الجو: بجيب",
        val reminder: String = "",
        val memory: String = "",
        val last: String = "",
        val morning: String = "",
        val warning: String = "",
        val arcProgress: Float = 0f,
        val sunProgress: Float = 0f
    )

    private val tick = object : Runnable {
        override fun run() {
            refreshTime()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        handler.post(tick)
        lifecycleScope.launch { load() }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { load() }
    }

    override fun onDestroyView() {
        handler.removeCallbacks(tick)
        super.onDestroyView()
    }

    /* ---------- الرسم ---------- */

    private fun render(s: HomeState) {
        val v = view ?: return
        v.findViewById<TextView>(R.id.greet).text = s.greeting
        v.findViewById<TextView>(R.id.prayer_label).text = s.prayerLabel
        v.findViewById<TextView>(R.id.prayer_name).text = s.prayerName
        v.findViewById<TextView>(R.id.prayer_time).text = s.prayerTime
        v.findViewById<TextView>(R.id.countdown).text = s.countdown
        v.findViewById<TextView>(R.id.prayer_after).text = s.following
        v.findViewById<TextView>(R.id.knows_weather).text = s.weather
        v.findViewById<TextView>(R.id.knows_reminder).text = s.reminder
        v.findViewById<TextView>(R.id.knows_memory).text = s.memory
        v.findViewById<TextView>(R.id.knows_last).text = s.last
        v.findViewById<PrayerArcView>(R.id.arc).animateTo(s.arcProgress)
        v.findViewById<PrayerArcView>(R.id.arc).setOnClickListener { showQibla() }
        v.findViewById<SunDayBar>(R.id.daybar).progress = s.sunProgress
        val warn = v.findViewById<TextView>(R.id.knows_warning)
        warn.text = s.warning
        warn.visibility = if (s.warning.isBlank()) View.GONE else View.VISIBLE
    }

    /** البوصلة: بتقرأ الحساس وهي مفتوحة بس، وبتقف أول ما تتقفل. */
    private fun showQibla() {
        val st = app.settings.cached
        val panel = QiblaPanel(requireContext(), st.lat, st.lon)
        val d = androidx.appcompat.app.AlertDialog.Builder(requireContext(), R.style.RamziDialog)
            .setTitle("القبلة")
            .setView(panel.view)
            .setPositiveButton("تمام") { _, _ -> panel.stop() }
            .setOnDismissListener { panel.stop() }
            .create()
        d.setOnShowListener { panel.start() }
        d.show()
    }

    /** بيتنادى كل ثانية: الوقت والعدّاد والقوس بس. */
    private fun refreshTime() {
        val v = view ?: return
        val s = app.settings.cached
        val now = TimeSource.current()
        val method = PrayerMethod.byId(s.method)
        val times = PrayerCalc.times(now.toLocalDate(), s.lat, s.lon, now.zone, method, s.offsets(), s.clockShift * 60)
        val next = PrayerCalc.next(now, s.lat, s.lon, method, s.offsets(), s.clockShift * 60)
        val nowLocal = now.toLocalDateTime()

        val five = times.five()
        val prev = five.lastOrNull { it.second.isBefore(nowLocal) }?.second ?: times.isha.minusDays(1)
        val span = Duration.between(prev, next.at).toMillis().coerceAtLeast(1L)
        val done = Duration.between(prev, nowLocal).toMillis().coerceAtLeast(0L)
        val arc = (done.toFloat() / span).coerceIn(0f, 1f)

        val dayLen = Duration.between(times.sunrise, times.maghrib).toMillis().coerceAtLeast(1L)
        val sunElapsed = Duration.between(times.sunrise, nowLocal).toMillis()
        val sun = (sunElapsed.toFloat() / dayLen).coerceIn(0f, 1f)

        v.findViewById<PrayerArcView>(R.id.arc).animateTo(arc)
        v.findViewById<SunDayBar>(R.id.daybar).progress = sun
        v.findViewById<TextView>(R.id.prayer_label).text = "الصلاة الجاية في " + s.city
        v.findViewById<TextView>(R.id.prayer_name).text = next.name
        v.findViewById<TextView>(R.id.prayer_time).text = Arabic.clock(next.at.hour, next.at.minute)
        v.findViewById<TextView>(R.id.countdown).text =
            Arabic.countdown(Duration.between(now, next.at.atZone(now.zone)).toMillis())
        v.findViewById<TextView>(R.id.prayer_after).text =
            "بعدها " + next.following + " " + Arabic.clock(next.followingAt.hour, next.followingAt.minute) +
                " · " + method.label
        v.findViewById<TextView>(R.id.greet).text = greeting(now.hour)
        /* أسماء الأيام بالإملاء المصري، مش اللي بيطلع من الـlocale */
        val dayName = when (now.dayOfWeek.value) {
            1 -> "الاتنين"; 2 -> "التلات"; 3 -> "الأربع"; 4 -> "الخميس"
            5 -> "الجمعة"; 6 -> "السبت"; else -> "الحد"
        }
        val monthName = now.format(DateTimeFormatter.ofPattern("MMMM", Locale("ar")))
        v.findViewById<TextView>(R.id.today).text =
            "$dayName ${Arabic.digits(now.dayOfMonth.toString())} $monthName" +
            " · " + eg.masaad.app.util.Hijri.label(now.toLocalDate(), s.hijriShift) + "هـ، محسوب"
        v.findViewById<TextView>(R.id.sunrise_label).text = "الشروق " + Arabic.clock(times.sunrise.hour, times.sunrise.minute)
        v.findViewById<TextView>(R.id.sunset_label).text = "المغرب " + Arabic.clock(times.maghrib.hour, times.maghrib.minute)
    }

    private fun greeting(hour: Int): String = when {
        hour < 12 -> "صباح الفل يا محمد"
        hour < 18 -> "مساء الخير يا محمد"
        else -> "مسا النور يا محمد"
    }

    /* ---------- التحميل ---------- */

    private suspend fun load() {
        val s = app.settings.cached
        val pending = runCatching { app.db.reminders().pendingNow() }.getOrDefault(emptyList())
        val last = runCatching { app.db.messages().recent(1) }.getOrDefault(emptyList()).firstOrNull()
        val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        val old = runCatching { app.db.messages().lastBefore(weekAgo) }.getOrNull()

        val now = TimeSource.current()
        val next = PrayerCalc.next(now, s.lat, s.lon, PrayerMethod.byId(s.method), s.offsets(), s.clockShift * 60)

        val morning = StringBuilder().apply {
            append("النهاردة ")
            append(Arabic.digits(now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale("ar")))))
            append("\nأول صلاة: ").append(next.name).append(" ").append(Arabic.clock(next.at.hour, next.at.minute))
            if (pending.isNotEmpty()) {
                append("\nمستني منك: ").append(pending.take(3).joinToString("، ") { it.title.v })
            }
            if (old != null) append("\nافتكرت: ").append(old.text.v.take(70))
        }.toString()

        val enabled = runCatching {
            requireContext().getSystemService(android.app.NotificationManager::class.java)?.areNotificationsEnabled() ?: true
        }.getOrDefault(true)
        val warning = eg.masaad.app.util.HomeWarnings.text(MasaadApp.scheduleError, enabled)

        val st = HomeState(
            greeting = greeting(now.hour),
            prayerLabel = "الصلاة الجاية في " + s.city,
            prayerName = next.name,
            prayerTime = Arabic.clock(next.at.hour, next.at.minute),
            countdown = Arabic.countdown(Duration.between(now, next.at.atZone(now.zone)).toMillis()),
            following = "بعدها " + next.following + " " + Arabic.clock(next.followingAt.hour, next.followingAt.minute) +
                " · " + PrayerMethod.byId(s.method).label,
            weather = "بجيب",
            reminder = if (pending.isEmpty()) "مفيش تذكير واقف"
            else pending.first().title.v + " — " + whenText(pending.first().atMillis),
            memory = if (old == null) "لسه مفيش كلام قديم أرجع له" else old.text.v.take(90),
            last = if (last == null) "لسه مفيش محادثة" else last.text.v.take(90),
            morning = morning,
            warning = warning
        )
        withContext(Dispatchers.Main) {
            render(st)
            refreshTime()
        }

        /* الطقس لوحده: الشاشة مابتفضلش مستنية شبكة */
        viewLifecycleOwner.lifecycleScope.launch {
            val weather = fetchWeather(s.lat, s.lon)
            withContext(Dispatchers.Main) {
                view?.findViewById<TextView>(R.id.knows_weather)?.text =
                    weather ?: "محتاج نت عشان أعرف"
            }
        }
    }

    /** للتصوير في الهارنس: نفس دالة الرسم ببيانات معروفة، لأن الـsuspend load مش بيتشغّل هناك. */
    internal fun renderFixture() {
        /* الأرقام في اللقطة بتيجي من نفس الحساب الحقيقي، مش مكتوبة بالإيد:
           أي خطأ في المواقيت لازم يبان في الصورة بدل ما يتخبى ورا أرقام ثابتة. */
        val now = java.time.ZonedDateTime.of(2026, 12, 14, 12, 0, 0, 0, java.time.ZoneId.of("Africa/Cairo"))
        val st = app.settings.cached
        val method = PrayerMethod.byId(st.method)
        val t = PrayerCalc.today(now, st.lat, st.lon, method, st.offsets(), st.clockShift * 60)
        val next = PrayerCalc.next(now, st.lat, st.lon, method, st.offsets(), st.clockShift * 60)
        val after = PrayerCalc.today(now, st.lat, st.lon, method, st.offsets(), st.clockShift * 60)
        val afterName = if (next.name == "العصر") "المغرب" else "العصر"
        val afterTime = if (afterName == "المغرب") after.maghrib else after.asr
        render(
            HomeState(
                greeting = greeting(now.hour),
                prayerLabel = "الصلاة الجاية في " + st.city,
                prayerName = next.name,
                prayerTime = Arabic.clock(next.at.hour, next.at.minute),
                countdown = Arabic.countdown(java.time.Duration.between(now.toLocalDateTime(), next.at).toMillis()),
                following = "بعدها " + afterName + " " + Arabic.clock(afterTime.hour, afterTime.minute) + " · " + method.label,
                weather = "13 درجة غايم",
                reminder = "دوا الساعة 8 الصبح",
                memory = "أخلص ورق الشغل قبل الخميس",
                last = "أسرع طريق للمعادي",
                morning = "",
                warning = "",
                arcProgress = 0.62f,
                sunProgress = 0.45f
            )
        )
    }

    private fun whenText(ms: Long): String {
        val t = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
        return Arabic.digits(t.format(DateTimeFormatter.ofPattern("d/M h:mm a")))
    }

    private suspend fun fetchWeather(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        runCatching {
            val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code"
            OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { r ->
                val cur = JSONObject(r.body?.string().orEmpty()).getJSONObject("current")
                val t = cur.getDouble("temperature_2m").roundToInt()
                Arabic.digits("$t") + "° " + sky(cur.optInt("weather_code", 0))
            }
        }.getOrNull()
    }

    private fun sky(code: Int): String = when (code) {
        0 -> "صافي"
        1, 2 -> "شوية سحاب"
        3 -> "غايم"
        45, 48 -> "شبورة"
        in 51..67 -> "مطر خفيف"
        in 71..77 -> "تلج"
        in 80..82 -> "مطر"
        in 95..99 -> "رعد"
        else -> ""
    }
}
