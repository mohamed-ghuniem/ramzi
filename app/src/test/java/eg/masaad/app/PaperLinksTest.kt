package eg.masaad.app

import eg.masaad.app.khallasni.AutoActionKind
import eg.masaad.app.khallasni.Consequence
import eg.masaad.app.papers.store.PaperEntity
import eg.masaad.app.papers.PaperLinks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * الورق بيوصل لليوم ولخلصني من غير ما يخترع ميعاد:
 * الورقة اللي تاريخها مش متأكد مبتدخلش اليوم.
 */
class PaperLinksTest {

    private val zone = ZoneId.of("Africa/Cairo")
    private val day = LocalDate.of(2026, 12, 14)
    private val now = day.atTime(15, 0).atZone(zone).toInstant()

    private fun paper(id: String, due: String?, amount: Long?, uncertain: Boolean = false) = PaperEntity(
        id = id, kind = "RECEIPT", title = "فاتورة الكهربا", folder = "فواتير",
        bodyText = "", searchText = "", imagePath = "", capturedAt = 0,
        issuedOn = null, issuedUncertain = false,
        dueOn = due, dueUncertain = uncertain,
        amountMinor = amount, amountUncertain = amount == null,
        currency = "EGP", ocrConfidence = 0.9f, needsReview = false, tags = ""
    )

    @Test
    fun aPaperDueTodayBecomesOneThingInTheDay() {
        val items = PaperLinks.agendaFor(
            listOf(paper("p1", "2026-12-14", 64000L), paper("p2", "2026-12-20", null)),
            day, zone
        )
        assertEquals(1, items.size)
        assertEquals("paper-p1", items[0].id)
        assertEquals(15, items[0].minutes)
        assertTrue("الورقة اللي فيها فلوس لازم تبقى أثقل", items[0].weight >= 40)
    }

    @Test
    fun anUncertainDateNeverEntersTheDay() {
        val items = PaperLinks.agendaFor(listOf(paper("p3", "2026-12-14", null, uncertain = true)), day, zone)
        assertTrue("تاريخ مش متأكد دخل اليوم", items.isEmpty())
        assertNull(PaperLinks.dueDate(paper("p4", "2026-12-14", null, uncertain = true)))
    }

    @Test
    fun thePapersSourceAsksForApprovalOnlyWhenThereIsMoney() {
        val source = PaperLinks.Source(FakeDao(listOf(paper("p1", "2026-12-14", 64000L), paper("p2", "2026-12-14", null))), zone)
        val out = kotlinx.coroutines.runBlocking { source.pending(now, java.time.Duration.ofHours(24)) }
        assertEquals(2, out.size)
        val withMoney = out.first { it.id == "paper-p1" }
        val without = out.first { it.id == "paper-p2" }
        assertEquals(AutoActionKind.NEEDS_APPROVAL, withMoney.autoAction)
        assertEquals(Consequence.MONEY, withMoney.consequence)
        assertEquals(640L, withMoney.amountEgp)
        assertEquals(AutoActionKind.IMPOSSIBLE, without.autoAction)
        assertEquals(Consequence.WORK, without.consequence)
    }

    private class FakeDao(private val rows: List<PaperEntity>) : eg.masaad.app.papers.store.PaperDao {
        override suspend fun insert(paper: PaperEntity) = Unit
        override suspend fun byId(id: String): PaperEntity? = rows.firstOrNull { it.id == id }
        override suspend fun recent(limit: Int): List<PaperEntity> = rows.take(limit)
        override suspend fun all(): List<PaperEntity> = rows
        override suspend fun forDay(day: String): List<PaperEntity> = rows.filter { it.dueOn == day }
        override suspend fun searchLike(q: String, limit: Int): List<PaperEntity> = emptyList()
        override suspend fun count(): Int = rows.size
        override fun observeAll(): kotlinx.coroutines.flow.Flow<List<PaperEntity>> =
            kotlinx.coroutines.flow.flowOf(rows)
        override suspend fun delete(paper: PaperEntity) = Unit
    }
}
