package eg.masaad.app.prayer

import eg.masaad.app.data.Settings
import eg.masaad.app.util.Arabic
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime

/**
 * إحساس المساعد بالوقت بشكل صلاة، مش بشكل ساعة: هو فين بين الصلاتين،
 * وفاضل قد إيه على اللي جاية، والفراغ الجاي ده بين مين ومين.
 */
data class PrayerState(
    val currentName: String,
    val nextName: String,
    val nextAt: LocalDateTime,
    val minutesLeft: Long,
    val afterName: String,
    val afterAt: LocalDateTime,
    val beforeFajr: Boolean,
    val afterIsha: Boolean
) {
    val nearlyDue: Boolean get() = minutesLeft <= PrayerSense.NEARLY_DUE
}

object PrayerSense {

    /** أقل من كده مبنبدأش حاجة طويلة */
    const val NEARLY_DUE = 10L

    fun state(now: ZonedDateTime, s: Settings): PrayerState {
        val method = PrayerMethod.byId(s.method)
        val today = PrayerCalc.today(now, s.lat, s.lon, method, s.offsets(), s.clockShift * 60)
        val n = PrayerCalc.next(now, s.lat, s.lon, method, s.offsets(), s.clockShift * 60)
        val nowLocal = now.toLocalDateTime()
        val passed = today.five().lastOrNull { it.second.isBefore(nowLocal) }
        return PrayerState(
            currentName = passed?.first ?: "العشاء",
            nextName = n.name,
            nextAt = n.at,
            minutesLeft = Duration.between(nowLocal, n.at).toMinutes(),
            afterName = n.following,
            afterAt = n.followingAt,
            beforeFajr = nowLocal.isBefore(today.fajr),
            afterIsha = nowLocal.isAfter(today.isha)
        )
    }

    /** مدة بكلام: "نص ساعة"، "٤٠ دقيقة"، "ساعتين" */
    fun span(minutes: Long): String = when {
        minutes <= 0L -> "دلوقتي"
        minutes == 30L -> "نص ساعة"
        minutes < 60L -> Arabic.digits(minutes.toString()) + " دقيقة"
        minutes == 60L -> "ساعة"
        minutes == 90L -> "ساعة ونص"
        minutes < 120L -> "ساعة و" + Arabic.digits((minutes - 60).toString()) + " دقيقة"
        minutes == 120L -> "ساعتين"
        else -> {
            val h = minutes / 60
            val m = minutes % 60
            if (m == 0L) Arabic.digits(h.toString()) + " ساعات"
            else Arabic.digits(h.toString()) + " ساعات و" + Arabic.digits(m.toString()) + " دقيقة"
        }
    }

    /**
     * السطر اللي بيقوله قبل ما يبدأ شغل طويل.
     * الحدود: قبل الفجر بيبدأ، بعد العشاء بيبدأ، وقبل الصلاة بدقايق مبيبدأش.
     */
    fun offer(now: ZonedDateTime, s: Settings): String {
        val st = state(now, s)
        return when {
            st.nearlyDue ->
                "فاضل " + span(st.minutesLeft) + " على " + st.nextName + "، مش هينفع نبدأ حاجة طويلة دلوقتي."
            st.beforeFajr ->
                "لسه على " + st.nextName + " " + span(st.minutesLeft) + "، أقدر أبدأ دلوقتي."
            st.afterIsha ->
                "خلصنا صلوات النهاردة، والجاي " + st.nextName + " بعد " + span(st.minutesLeft) + "، أقدر أبدأ دلوقتي."
            else ->
                "فاضل " + span(st.minutesLeft) + " على " + st.nextName + "، أعملها دلوقتي ولا بعدين؟"
        }
    }

    /** "فاضلك ٤٠ دقيقة بين العصر والمغرب" */
    fun gapLine(now: ZonedDateTime, s: Settings): String {
        val st = state(now, s)
        return "فاضلك " + span(st.minutesLeft) + " بين " + st.currentName + " و" + st.nextName
    }

    /** الفراغات الجاية النهاردة، اللي لسه مخلصتش. */
    fun gaps(now: ZonedDateTime, s: Settings): List<Pair<Pair<String, String>, Long>> {
        val method = PrayerMethod.byId(s.method)
        val today = PrayerCalc.today(now, s.lat, s.lon, method, s.offsets(), s.clockShift * 60)
        val tomorrow = PrayerCalc.times(
            now.toLocalDate().plusDays(1), s.lat, s.lon, now.zone, method, s.offsets(), s.clockShift * 60
        )
        val marks = today.five() + ("الفجر" to tomorrow.fajr)
        val nowLocal = now.toLocalDateTime()
        val out = ArrayList<Pair<Pair<String, String>, Long>>()
        for (i in 0 until marks.size - 1) {
            val (nameA, atA) = marks[i]
            val (nameB, atB) = marks[i + 1]
            if (!atB.isAfter(nowLocal)) continue
            val start = if (atA.isAfter(nowLocal)) atA else nowLocal
            val mins = Duration.between(start, atB).toMinutes()
            if (mins > 0) out.add((nameA to nameB) to mins)
        }
        return out
    }

    /**
     * يوم الصلاة اللي احنا فيه: من فجر اليوم لفجر اليوم اللي بعده.
     * قبل الفجر لسه في يوم الصلاة بتاع امبارح، مش النهاردة.
     */
    fun prayerDayOf(now: ZonedDateTime, s: Settings): java.time.LocalDate {
        val today = PrayerCalc.today(now, s.lat, s.lon, PrayerMethod.byId(s.method), s.offsets(), s.clockShift * 60)
        return if (now.toLocalDateTime().isBefore(today.fajr)) now.toLocalDate().minusDays(1) else now.toLocalDate()
    }

    /** سبع لحظات ليوم صلاة واحد: الخمسة + الشروق + فجر اليوم اللي بعده. */
    fun timesFor(day: java.time.LocalDate, zone: java.time.ZoneId, s: Settings): PrayerDayTimes {
        val method = PrayerMethod.byId(s.method)
        val t = PrayerCalc.times(day, s.lat, s.lon, zone, method, s.offsets(), s.clockShift * 60)
        val next = PrayerCalc.times(day.plusDays(1), s.lat, s.lon, zone, method, s.offsets(), s.clockShift * 60)
        return PrayerDayTimes(day, zone, t.fajr, t.sunrise, t.dhuhr, t.asr, t.maghrib, t.isha, next.fajr)
    }
}

/** يوم صلاة كامل زي ما الوحدات بتطلبه: سبع لحظات بترتيبها. */
data class PrayerDayTimes(
    val day: java.time.LocalDate,
    val zone: java.time.ZoneId,
    val fajr: LocalDateTime,
    val sunrise: LocalDateTime,
    val dhuhr: LocalDateTime,
    val asr: LocalDateTime,
    val maghrib: LocalDateTime,
    val isha: LocalDateTime,
    val nextFajr: LocalDateTime
) {
    fun all(): List<LocalDateTime> = listOf(fajr, sunrise, dhuhr, asr, maghrib, isha, nextFajr)

    fun isOrdered(): Boolean = all().zipWithNext().all { (a, b) -> b.isAfter(a) }

    fun contains(now: LocalDateTime): Boolean = !now.isBefore(fajr) && now.isBefore(nextFajr)
}
