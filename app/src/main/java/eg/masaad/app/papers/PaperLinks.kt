package eg.masaad.app.papers

import eg.masaad.app.khallasni.AutoActionKind
import eg.masaad.app.khallasni.Consequence
import eg.masaad.app.khallasni.PendingItem
import eg.masaad.app.khallasni.PendingSource
import eg.masaad.app.khallasni.SourceKind
import eg.masaad.app.papers.store.PaperDao
import eg.masaad.app.papers.store.PaperEntity
import eg.masaad.app.prayday.model.AgendaItem
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * ربط الورق باليوم وبخلصني. الورقة اللي عليها ميعاد بتبقى حاجة في يومه،
 * ومش بنخترع ميعاد: الورقة اللي تاريخها مش متأكد بتفضل من غير ميعاد.
 */
object PaperLinks {

    /** الورقة بتبقى بند في يوم الصلاة اللي فيه ميعادها. */
    fun agendaFor(papers: List<PaperEntity>, day: LocalDate, zone: ZoneId): List<AgendaItem> =
        papers.mapNotNull { p ->
            val due = dueDate(p) ?: return@mapNotNull null
            if (due != day) return@mapNotNull null
            AgendaItem(
                id = "paper-" + p.id,
                title = p.title,
                minutes = 15,
                preferredSlot = null,
                deadline = due.atTime(18, 0).atZone(zone).toInstant(),
                done = false,
                movable = true,
                weight = if (p.amountMinor != null) 40 else 10
            )
        }

    fun dueDate(p: PaperEntity): LocalDate? {
        if (p.dueUncertain) return null
        val raw = p.dueOn ?: return null
        return runCatching { LocalDate.parse(raw) }.getOrNull()
    }

    /**
     * مصدر خلصني للورق: اللي ميعاده النهاردة أو فات.
     * ورقة فيها فلوس محتاجة موافقته، ومش بنتحرك فيها لوحدنا.
     */
    class Source(private val dao: PaperDao, private val zone: ZoneId) : PendingSource {

        override val id: String = "papers"

        override val nameAr: String = "الورق"

        override suspend fun pending(now: Instant, window: Duration): List<PendingItem> {
            val today = now.atZone(zone).toLocalDate()
            val until = today.plusDays(1)
            return dao.all().mapNotNull { p ->
                val due = dueDate(p) ?: return@mapNotNull null
                if (due.isAfter(until)) return@mapNotNull null
                PendingItem(
                    id = "paper-" + p.id,
                    sourceId = id,
                    kind = SourceKind.PAPERS,
                    titleAr = p.title,
                    detailAr = p.folder,
                    dueAt = due.atTime(18, 0).atZone(zone).toInstant(),
                    hardDeadline = due.isBefore(today),
                    consequence = if (p.amountMinor != null) Consequence.MONEY else Consequence.WORK,
                    amountEgp = p.amountMinor?.let { it / 100 },
                    effortMinutes = 15,
                    autoAction = if (p.amountMinor != null) AutoActionKind.NEEDS_APPROVAL else AutoActionKind.IMPOSSIBLE,
                    evidenceRef = "paper:" + p.id
                )
            }
        }
    }
}
