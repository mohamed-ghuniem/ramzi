package eg.masaad.app.khallasni

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.CancellationException

/** How many lines the one page shows before it folds the rest into one line. */
data class PagePolicy(val maxLines: Int = 5, val maxAutoActions: Int = 12)

data class DoneLine(val itemId: String, val titleAr: String, val receiptAr: String)

data class MustDoLine(
    val rank: Int,
    val itemId: String,
    val titleAr: String,
    val detailAr: String?,
    /** What the app already did and what is left, or why it is his: one short line. */
    val whyYouAr: String,
    /** Why it sits where it sits, in one short line. */
    val reasonAr: String,
    val metaAr: String?,
    val urgency: Urgency
)

/**
 * The one page. Everything the app did, everything that is left, and every
 * subsystem it could not read. No task list, no board: an ordered page that
 * answers "what now".
 */
data class KhallasniPage(
    val generatedAt: Instant,
    val headlineAr: String,
    val sublineAr: String,
    /** Where we are in the day, in prayer names, from PrayerSense. */
    val prayerLineAr: String?,
    val done: List<DoneLine>,
    val mustDo: List<MustDoLine>,
    val tailAr: String?,
    /** How many ordered items did not fit on the page. */
    val hiddenCount: Int,
    val unreadable: List<String>,
    val allClear: Boolean
) {
    val totalMustDo: Int get() = mustDo.size + hiddenCount
}

/**
 * "خلصني من النهاردة" in one call: collect, do what the app may do, order what is
 * left, and build the page.
 */
class Khallasni(
    private val collector: PendingCollector,
    private val ledger: ActionLedger,
    private val ranker: UrgencyRanker = UrgencyRanker(),
    private val day: DaySense = SimpleDaySense(ranker.zone),
    private val policy: PagePolicy = PagePolicy()
) {

    val zone: ZoneId get() = day.zone

    suspend fun run(now: Instant, window: Duration = Duration.ofHours(72)): KhallasniPage {
        val today = day.today(now)
        val report = collector.collect(now, window)

        val why = HashMap<String, String>()
        val remaining = ArrayList<PendingItem>()
        var acted = 0

        for (item in report.items) {
            // Finished today: it is in the receipt book, not on the page.
            if (ledger.doneFor(item.id, today) != null) continue

            val preparedEarlier = ledger.preparedFor(item.id, today)
            if (preparedEarlier != null) {
                // The app already did its part today; do not do it twice.
                why[item.id] = Ar.preparedLine(preparedEarlier.receiptAr, preparedEarlier.remainingAr ?: "")
                remaining += item
                continue
            }

            if (item.autoAction != AutoActionKind.SAFE || acted >= policy.maxAutoActions) {
                why[item.id] = Ar.whyYou(item)
                remaining += item
                continue
            }

            acted++
            when (val outcome = attempt(item)) {
                is ActionOutcome.Done -> {
                    ledger.record(item, outcome, now, today)
                }
                is ActionOutcome.Prepared -> {
                    ledger.recordPrepared(item, outcome, now, today)
                    why[item.id] = Ar.preparedLine(outcome.receiptAr, outcome.remainingAr)
                    remaining += item
                }
                is ActionOutcome.Cant -> {
                    why[item.id] = outcome.reasonAr
                    remaining += item
                }
                is ActionOutcome.Failed -> {
                    why[item.id] = outcome.reasonAr
                    remaining += item
                }
                ActionOutcome.NotOffered -> {
                    why[item.id] = Ar.whyYou(item)
                    remaining += item
                }
            }
        }

        val ranked = ranker.rank(remaining, now)
        val shown = ranked.take(policy.maxLines)
        val mustDo = shown.mapIndexed { index, rankedItem ->
            val item = rankedItem.item
            MustDoLine(
                rank = index + 1,
                itemId = item.id,
                titleAr = item.titleAr,
                detailAr = item.detailAr,
                whyYouAr = why[item.id] ?: Ar.whyYou(item),
                reasonAr = rankedItem.reasonAr,
                metaAr = Ar.meta(item, now, zone),
                urgency = rankedItem.urgency
            )
        }

        val done = ledger.doneOn(today).map { DoneLine(it.itemId, it.titleAr, it.receiptAr) }
        val unreadable = report.failures.map { it.lineAr }
        val tail = if (ranked.size > shown.size) Ar.tail(ranked.size - shown.size) else null

        return KhallasniPage(
            generatedAt = now,
            headlineAr = Ar.headline(done.size, ranked.size),
            sublineAr = Ar.subline(now, zone),
            prayerLineAr = Ar.prayerLine(day, now),
            done = done,
            mustDo = mustDo,
            tailAr = tail,
            hiddenCount = ranked.size - shown.size,
            unreadable = unreadable,
            allClear = ranked.isEmpty() && unreadable.isEmpty()
        )
    }

    private suspend fun attempt(item: PendingItem): ActionOutcome {
        val source = collector.source(item.sourceId) ?: return ActionOutcome.Cant(Ar.NO_SOURCE)
        return try {
            source.act(item)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val arabic = (error as? ArabicFailure)?.userMessageAr
            ActionOutcome.Failed(arabic ?: Ar.ACTION_BROKE)
        }
    }
}
