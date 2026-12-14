package eg.masaad.app

import eg.masaad.app.data.Settings
import eg.masaad.app.prayer.PrayerSense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * إحساس الوقت بالصلاة: الحالات العادية وثلاث حدود — قبل الفجر، بعد العشاء،
 * والصلاة على بعد دقايق.
 */
class PrayerSenseTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    /* بلبيس، ١٤ ديسمبر ٢٠٢٦: فجر ٠٥:٠٩ عصر ١٤:٣٦ مغرب ١٦:٥٤ عشاء ١٨:١٨ */
    private val s = Settings(city = "بلبيس", lat = 30.42167, lon = 31.55917)

    private fun at(h: Int, m: Int) = ZonedDateTime.of(2026, 12, 14, h, m, 0, 0, cairo)

    @Test
    fun inTheGapBetweenAsrAndMaghrib() {
        val st = PrayerSense.state(at(15, 0), s)
        assertEquals("العصر", st.currentName)
        assertEquals("المغرب", st.nextName)
        assertEquals(114L, st.minutesLeft)
        assertFalse(st.nearlyDue)
        assertEquals("فاضلك ساعة و54 دقيقة بين العصر والمغرب", PrayerSense.gapLine(at(15, 0), s))
        assertEquals("فاضل ساعة و54 دقيقة على المغرب، أعملها دلوقتي ولا بعدين؟", PrayerSense.offer(at(15, 0), s))
    }

    @Test
    fun halfAnHourIsSaidInWords() {
        /* ١٦:٢٤ → المغرب ١٦:٥٤ */
        assertEquals("فاضل نص ساعة على المغرب، أعملها دلوقتي ولا بعدين؟", PrayerSense.offer(at(16, 24), s))
    }

    @Test
    fun beforeFajrStartsAnyway() {
        val st = PrayerSense.state(at(4, 0), s)
        assertTrue(st.beforeFajr)
        assertFalse(st.afterIsha)
        assertEquals("الفجر", st.nextName)
        assertEquals("لسه على الفجر ساعة و9 دقيقة، أقدر أبدأ دلوقتي.", PrayerSense.offer(at(4, 0), s))
    }

    @Test
    fun afterIshaTheNextIsTomorrowsFajr() {
        val st = PrayerSense.state(at(19, 0), s)
        assertTrue(st.afterIsha)
        assertFalse(st.beforeFajr)
        assertEquals("الفجر", st.nextName)
        assertTrue("الفجر الجاي لازم يكون بكرة", st.nextAt.toLocalDate().isAfter(at(19, 0).toLocalDate()))
        assertTrue(PrayerSense.offer(at(19, 0), s).startsWith("خلصنا صلوات النهاردة"))
    }

    @Test
    fun aFewMinutesBeforeTheAdhanItRefusesToStart() {
        val st = PrayerSense.state(at(16, 50), s)
        assertTrue(st.nearlyDue)
        assertEquals(4L, st.minutesLeft)
        assertEquals("فاضل 4 دقيقة على المغرب، مش هينفع نبدأ حاجة طويلة دلوقتي.", PrayerSense.offer(at(16, 50), s))
    }

    @Test
    fun gapsAreBetweenPrayersNotHours() {
        val gaps = PrayerSense.gaps(at(15, 0), s)
        assertTrue("لازم يكون فيه فراغ واحد على الأقل", gaps.isNotEmpty())
        assertEquals("العصر" to "المغرب", gaps[0].first)
        assertEquals(114L, gaps[0].second)
        /* وبعد المغرب: المغرب → العشاء */
        assertEquals("المغرب" to "العشاء", gaps[1].first)
        assertEquals(84L, gaps[1].second)
    }

    @Test
    fun spansReadLikeSpeech() {
        assertEquals("دلوقتي", PrayerSense.span(0))
        assertEquals("7 دقيقة", PrayerSense.span(7))
        assertEquals("نص ساعة", PrayerSense.span(30))
        assertEquals("ساعة", PrayerSense.span(60))
        assertEquals("ساعة ونص", PrayerSense.span(90))
        assertEquals("ساعتين", PrayerSense.span(120))
        assertEquals("3 ساعات", PrayerSense.span(180))
    }
}
