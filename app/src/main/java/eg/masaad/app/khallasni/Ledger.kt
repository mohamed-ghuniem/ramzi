package eg.masaad.app.khallasni

import java.time.Instant
import java.time.LocalDate

/**
 * One thing the app really did, with the proof the subsystem returned. Nothing
 * reaches the page's "خلصتهالك" section without one of these.
 */
data class DoneRecord(
    val itemId: String,
    val titleAr: String,
    val receiptId: String,
    val receiptAr: String,
    val at: Instant,
    val day: LocalDate,
    /** Null when the item is finished. Otherwise what is still on him. */
    val remainingAr: String? = null
) {
    val resolved: Boolean get() = remainingAr == null
}

/**
 * The receipt book's storage seam. The app implements this with the Room DAO in
 * store/KhallasniRoomStore.kt (one database: AppDb); tests use memory.
 */
interface LedgerStore {
    suspend fun resolved(itemId: String, day: LocalDate): DoneRecord?
    suspend fun prepared(itemId: String, day: LocalDate): DoneRecord?
    suspend fun forDay(day: LocalDate): List<DoneRecord>
    suspend fun append(record: DoneRecord)
}

class InMemoryLedgerStore : LedgerStore {

    private val records = ArrayList<DoneRecord>()

    override suspend fun resolved(itemId: String, day: LocalDate): DoneRecord? = synchronized(records) {
        records.lastOrNull { it.itemId == itemId && it.day == day && it.resolved }
    }

    override suspend fun prepared(itemId: String, day: LocalDate): DoneRecord? = synchronized(records) {
        records.lastOrNull { it.itemId == itemId && it.day == day && !it.resolved }
    }

    override suspend fun forDay(day: LocalDate): List<DoneRecord> = synchronized(records) {
        records.filter { it.day == day }.distinctBy { it.itemId }
    }

    override suspend fun append(record: DoneRecord) {
        synchronized(records) { records += record }
    }
}

/**
 * The receipt book. It keeps the app honest in both directions: an item that was
 * finished today is not offered again, and the page can only claim work that has
 * a record behind it.
 */
class ActionLedger(private val store: LedgerStore) {

    suspend fun doneFor(itemId: String, day: LocalDate): DoneRecord? = store.resolved(itemId, day)

    suspend fun preparedFor(itemId: String, day: LocalDate): DoneRecord? = store.prepared(itemId, day)

    /** Everything finished today, one line per item. */
    suspend fun doneOn(day: LocalDate): List<DoneRecord> = store.forDay(day).filter { it.resolved }

    suspend fun record(item: PendingItem, outcome: ActionOutcome.Done, at: Instant, day: LocalDate) {
        store.append(
            DoneRecord(
                itemId = item.id,
                titleAr = item.titleAr,
                receiptId = outcome.receiptId,
                receiptAr = outcome.receiptAr,
                at = at,
                day = day
            )
        )
    }

    suspend fun recordPrepared(item: PendingItem, outcome: ActionOutcome.Prepared, at: Instant, day: LocalDate) {
        store.append(
            DoneRecord(
                itemId = item.id,
                titleAr = item.titleAr,
                receiptId = outcome.receiptId,
                receiptAr = outcome.receiptAr,
                at = at,
                day = day,
                remainingAr = outcome.remainingAr
            )
        )
    }
}
