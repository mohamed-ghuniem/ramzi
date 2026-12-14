package eg.masaad.app.khallasni

import java.time.Duration
import java.time.Instant
import java.util.concurrent.CancellationException

/**
 * What actually happened when the app tried to handle an item.
 *
 * A [Done] outcome cannot be built without a receipt id and a receipt line: the
 * page is only allowed to say "تم" about something the subsystem confirmed. If a
 * subsystem cannot prove it, it must answer [Cant] or [Failed] with one short
 * Arabic line, and that line is what the page shows.
 */
sealed interface ActionOutcome {

    /** Finished, and here is the proof of what changed. */
    data class Done(val receiptId: String, val receiptAr: String) : ActionOutcome

    /**
     * A real step was taken and can be proven, but the item still needs him.
     * [remainingAr] is what is left after the receipt.
     */
    data class Prepared(val receiptId: String, val receiptAr: String, val remainingAr: String) : ActionOutcome

    /** The app may not do this. [reasonAr] is one short line. */
    data class Cant(val reasonAr: String) : ActionOutcome

    /** The app tried and it did not work. [reasonAr] is one short line. */
    data class Failed(val reasonAr: String) : ActionOutcome

    /** This item offers no automatic step. */
    data object NotOffered : ActionOutcome

    companion object {
        fun done(receiptId: String, receiptAr: String): ActionOutcome {
            require(receiptId.isNotBlank()) { "a done outcome needs a receipt id" }
            require(receiptAr.isNotBlank()) { "a done outcome needs a receipt line" }
            return Done(receiptId.trim(), receiptAr.trim())
        }

        fun prepared(receiptId: String, receiptAr: String, remainingAr: String): ActionOutcome {
            require(receiptId.isNotBlank()) { "a prepared outcome needs a receipt id" }
            require(receiptAr.isNotBlank()) { "a prepared outcome needs a receipt line" }
            require(remainingAr.isNotBlank()) { "a prepared outcome needs the remaining line" }
            return Prepared(receiptId.trim(), receiptAr.trim(), remainingAr.trim())
        }

        fun cant(reasonAr: String): ActionOutcome {
            require(reasonAr.isNotBlank()) { "cant needs one short reason line" }
            return Cant(reasonAr.trim())
        }

        fun failed(reasonAr: String): ActionOutcome {
            require(reasonAr.isNotBlank()) { "failed needs one short reason line" }
            return Failed(reasonAr.trim())
        }
    }
}

/**
 * Implemented by the app's engine exceptions (net/ChatEngine and friends), which
 * already map failures to Arabic. When a subsystem throws one of these, its own
 * line is what the page shows, so this module never invents an error message for
 * a failure that belongs to someone else.
 */
interface ArabicFailure {
    val userMessageAr: String
}

/**
 * The contract every subsystem implements to feed "خلصني من النهاردة".
 * Both calls are suspending: the collector runs them off the main thread.
 */
interface PendingSource {

    /** Stable id, e.g. "papers". Used to route actions back here. */
    val id: String

    /** Arabic name shown when this source cannot be read. */
    val nameAr: String

    /** Everything this source knows is still open, within the window. */
    suspend fun pending(now: Instant, window: Duration): List<PendingItem>

    /** Run the safe step for one item, if this source offers one. */
    suspend fun act(item: PendingItem): ActionOutcome = ActionOutcome.NotOffered
}

/** A source that could not be read. Never silent: the page says so in one line. */
data class SourceFailure(val sourceId: String, val nameAr: String, val lineAr: String)

data class CollectionReport(
    val items: List<PendingItem>,
    val failures: List<SourceFailure>,
    val duplicatesDropped: Int
)

/**
 * Asks every source what is pending. A source that throws becomes one line on
 * the page instead of an empty list, so a broken subsystem can never look like
 * a quiet day.
 */
class PendingCollector(private val sources: List<PendingSource>) {

    private val byId: Map<String, PendingSource> = sources.associateBy { it.id }

    fun source(id: String): PendingSource? = byId[id]

    suspend fun collect(now: Instant, window: Duration): CollectionReport {
        val items = ArrayList<PendingItem>()
        val failures = ArrayList<SourceFailure>()
        val seen = HashSet<String>()
        var duplicates = 0
        for (source in sources) {
            val batch = try {
                source.pending(now, window)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                failures += SourceFailure(source.id, source.nameAr, lineFor(error, source.nameAr))
                continue
            }
            for (item in batch) {
                if (seen.add(item.id)) items += item else duplicates++
            }
        }
        return CollectionReport(items, failures, duplicates)
    }

    /** The app's own Arabic line when it has one, this module's generic line otherwise. */
    fun lineFor(error: Exception, nameAr: String): String =
        (error as? ArabicFailure)?.userMessageAr ?: Ar.sourceUnreadable(nameAr)
}
