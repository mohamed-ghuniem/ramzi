package eg.masaad.app

import eg.masaad.app.util.Arabic
import eg.masaad.app.util.Numerals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * الأرقام في التطبيق: لاتينية دايماً، ومكتوبة صريح، ومش سايبة الجهاز يقرر.
 * مفيش إعداد يقلبها هندي، وأي رقم هندي جاي من برّه بيترجع لاتيني قبل ما يترسم.
 */
class NumeralsOutTest {

    @Test
    fun modelDigitsComeBackLatin() {
        assertEquals("حطيت تذكير بكرة 9 الصبح", Numerals.outgoing("حطيت تذكير بكرة ٩ الصبح"))
        assertEquals("من 14:36 لـ16:54", Numerals.outgoing("من ١٤:٣٦ لـ١٦:٥٤"))
        assertEquals("فاتورة 123.45 جنيه", Numerals.outgoing("فاتورة ١٢٣٫٤٥ جنيه"))
    }

    @Test
    fun latinDigitsAreLeftAlone() {
        assertEquals("الساعة 16:54", Numerals.outgoing("الساعة 16:54"))
        assertEquals("الساعة 16:54", Numerals.format("الساعة 16:54"))
    }

    @Test
    fun theClockNeverLeaksArabicIndicDigits() {
        val shown = Arabic.clock(16, 54)
        assertEquals("16:54", shown)
        assertFalse("الساعة بالهندي", Regex("[\\u0660-\\u0669]").containsMatchIn(shown))
        assertFalse("عدّاد بالهندي", Regex("[\\u0660-\\u0669]").containsMatchIn(Arabic.countdown(45 * 60 * 1000L)))
        assertFalse("جنيه بالهندي", Regex("[\\u0660-\\u0669]").containsMatchIn(Arabic.egp(123.45)))
    }

    @Test
    fun aWholeReplyIsNormalisedBeforeDrawing() {
        val reply = "فاضل ٤٠ دقيقة على العصر، وأول صلاة ١٤:٣٦"
        val shown = Numerals.outgoing(reply)
        assertFalse("رد فيه أرقام هندية: " + shown, Regex("[\\u0660-\\u0669]").containsMatchIn(shown))
    }
}
