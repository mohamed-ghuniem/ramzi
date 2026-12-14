package eg.masaad.app

import eg.masaad.app.khallasni.Consequence
import eg.masaad.app.khallasni.PendingItem
import eg.masaad.app.khallasni.RankPolicy
import eg.masaad.app.khallasni.SimpleDaySense
import eg.masaad.app.khallasni.SourceKind
import eg.masaad.app.khallasni.UrgencyRanker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * رتبة الوعد: الحاجة اللي هو قالها لنفسه فوق أي حاجة معلوماتية، وتحت الميعاد
 * النهاري الصارم، ومبتضعفش مع الوقت.
 */
class KhallasniCommitmentTest {

    private val zone = ZoneId.of("Africa/Cairo")
    private val now = Instant.parse("2026-12-14T13:00:00Z")
    private val ranker = UrgencyRanker(RankPolicy(zone = zone), SimpleDaySense(zone))

    private fun commitment(daysLate: Long) = PendingItem(
        id = "reminder-1",
        sourceId = "reminders",
        kind = SourceKind.REMINDERS,
        titleAr = "أدفع فاتورة النت",
        dueAt = now.minus(Duration.ofDays(daysLate)),
        consequence = Consequence.COMMITMENT,
        effortMinutes = 5
    )

    private fun informational() = PendingItem(
        id = "message-1",
        sourceId = "messages",
        kind = SourceKind.MESSAGES,
        titleAr = "رسالة من حد",
        dueAt = now.plus(Duration.ofHours(2)),
        consequence = Consequence.SOCIAL,
        effortMinutes = 5
    )

    private fun hardMoneyToday() = PendingItem(
        id = "money-power",
        sourceId = "money",
        kind = SourceKind.MONEY,
        titleAr = "فاتورة الكهربا",
        dueAt = now.plus(Duration.ofHours(4)),
        hardDeadline = true,
        consequence = Consequence.MONEY,
        amountEgp = 640,
        effortMinutes = 5
    )

    @Test
    fun hisOwnPromiseBeatsAnInformationalItem() {
        val ranked = ranker.rank(listOf(informational(), commitment(0)), now)
        assertEquals("reminder-1", ranked.first().item.id)
    }

    @Test
    fun aHardSameDayConsequenceStillBeatsIt() {
        val ranked = ranker.rank(listOf(commitment(0), hardMoneyToday()), now)
        assertEquals("money-power", ranked.first().item.id)
    }

    @Test
    fun thePromiseDoesNotDecayWithAge() {
        /* متأخر يوم: 62 + 24×0.18 = 66.32. متأخر ٣٠ يوم: الضغط بيتقفل عند ٧٢ ساعة
           = 62 + 12.96 = 74.96. الفرق هو تصعيد التأخير بس، مش خصم قدم
           (الخصم كان هيكون 20 + (30−14)×0.8 = 32.8). */
        val fresh = ranker.score(commitment(1), now).score
        val ancient = ranker.score(commitment(30), now).score
        assertTrue("الوعد ضعف مع الوقت: $fresh -> $ancient", ancient >= fresh)
        assertTrue("فيه خصم قدم اشتغل على الوعد", ancient - fresh < 20.0)
    }

    @Test
    fun anOldInformationalItemStillSinks() {
        val old = informational().copy(id = "message-old", dueAt = now.minus(Duration.ofDays(30)))
        val ranked = ranker.rank(listOf(old, commitment(0)), now)
        assertTrue("الوعد لازم يسبق رسالة قديمة", ranked.first().item.id == "reminder-1")
    }
}
