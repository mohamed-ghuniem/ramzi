package eg.masaad.app

import eg.masaad.app.voice.Spoken
import org.junit.Assert.assertEquals
import org.junit.Test

/** الجمل اللي اتفقت عليها مع الصوت، حرف بحرف. */
class SpokenTest {

    @Test
    fun countdownIsWords() {
        assertEquals("فاضل ساعتين وأربعتاشر دقايق", Spoken.countdown(2, 14))
        assertEquals("فاضل خمس دقايق", Spoken.countdown(0, 5))
        assertEquals("فاضل تلات دقايق", Spoken.countdown(0, 3))
        assertEquals("فاضل ساعة", Spoken.countdown(1, 0))
    }

    @Test
    fun timesAreWords() {
        assertEquals("الشروق الساعة ستة واتنين وأربعين", Spoken.sunrise(6, 42))
        assertEquals("المغرب الساعة أربعة وخمسة", Spoken.sunset(16, 5))
    }

    @Test
    fun followingPrayerDropsMethodName() {
        assertEquals("بعدها العصر الساعة اتنين وتلاتين", Spoken.followingPrayer("العصر", 14, 30))
        assertEquals("بعدها العصر الساعة اتنين واتنين وتلاتين", Spoken.followingPrayer("العصر", 14, 32))
    }

    @Test
    fun greetingsAreEgyptian() {
        assertEquals("صباح الفل، يا محمد", Spoken.greeting(8))
        assertEquals("مساء الخير، يا محمد", Spoken.greeting(14))
        assertEquals("مسا النور، يا محمد", Spoken.greeting(21))
    }

    @Test
    fun spokenLinesCarryNoArabicIndicDigits() {
        val lines = listOf(
            Spoken.countdown(2, 14), Spoken.sunrise(6, 42), Spoken.sunset(16, 5),
            Spoken.followingPrayer("العصر", 14, 32), Spoken.errorLine(), Spoken.offlineLine()
        )
        lines.forEach { line ->
            assert(!line.any { it in '\u0660'..'\u0669' }) { "digits in spoken line: $line" }
        }
    }
}
