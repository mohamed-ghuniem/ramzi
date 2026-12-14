package eg.masaad.app.khallasni.store

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import eg.masaad.app.khallasni.DoneRecord
import eg.masaad.app.khallasni.LedgerStore
import java.time.Instant
import java.time.LocalDate

/**
 * The receipt book's rows. This is the module's only table, and it goes into the
 * app's one database (AppDb): the integrator registers the entity and owns the
 * migration. No second database, no file of structured data.
 */
@Entity(
    tableName = "khallasni_receipts",
    indices = [
        Index(value = ["item_id", "day"]),
        Index(value = ["day"])
    ]
)
data class KhallasniReceiptEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,

    /** The subsystem's item id, e.g. "money-power". */
    @ColumnInfo(name = "item_id")
    val itemId: String,

    /** The line shown under the receipt. */
    @ColumnInfo(name = "title_ar")
    val titleAr: String,

    /** Proof id returned by the subsystem, e.g. "bill-power-9931". */
    @ColumnInfo(name = "receipt_id")
    val receiptId: String,

    /** What was done, in Arabic, as the subsystem reported it. */
    @ColumnInfo(name = "receipt_ar")
    val receiptAr: String,

    /** Null when the item is finished; otherwise what is still on him. */
    @ColumnInfo(name = "remaining_ar")
    val remainingAr: String?,

    /** When it happened, epoch millis (UTC). */
    @ColumnInfo(name = "at_epoch_ms")
    val atEpochMs: Long,

    /** The app day it counts against, ISO yyyy-MM-dd, from PrayerSense. */
    @ColumnInfo(name = "day")
    val day: String
)

@Dao
interface KhallasniReceiptDao {

    @Insert
    suspend fun insert(row: KhallasniReceiptEntity): Long

    @Query(
        "SELECT * FROM khallasni_receipts WHERE item_id = :itemId AND day = :day " +
            "AND remaining_ar IS NULL ORDER BY at_epoch_ms DESC LIMIT 1"
    )
    suspend fun resolved(itemId: String, day: String): KhallasniReceiptEntity?

    @Query(
        "SELECT * FROM khallasni_receipts WHERE item_id = :itemId AND day = :day " +
            "AND remaining_ar IS NOT NULL ORDER BY at_epoch_ms DESC LIMIT 1"
    )
    suspend fun prepared(itemId: String, day: String): KhallasniReceiptEntity?

    @Query("SELECT * FROM khallasni_receipts WHERE day = :day ORDER BY at_epoch_ms ASC")
    suspend fun forDay(day: String): List<KhallasniReceiptEntity>

    @Query("DELETE FROM khallasni_receipts WHERE day < :before")
    suspend fun pruneBefore(before: String): Int
}

/** The LedgerStore the app uses: Room, inside AppDb. */
class KhallasniRoomStore(private val dao: KhallasniReceiptDao) : LedgerStore {

    override suspend fun resolved(itemId: String, day: LocalDate): DoneRecord? =
        dao.resolved(itemId, day.toString())?.toRecord()

    override suspend fun prepared(itemId: String, day: LocalDate): DoneRecord? =
        dao.prepared(itemId, day.toString())?.toRecord()

    override suspend fun forDay(day: LocalDate): List<DoneRecord> =
        dao.forDay(day.toString()).map { it.toRecord() }.distinctBy { it.itemId }

    override suspend fun append(record: DoneRecord) {
        dao.insert(record.toEntity())
    }
}

internal fun KhallasniReceiptEntity.toRecord(): DoneRecord = DoneRecord(
    itemId = itemId,
    titleAr = titleAr,
    receiptId = receiptId,
    receiptAr = receiptAr,
    at = Instant.ofEpochMilli(atEpochMs),
    day = LocalDate.parse(day),
    remainingAr = remainingAr
)

internal fun DoneRecord.toEntity(): KhallasniReceiptEntity = KhallasniReceiptEntity(
    itemId = itemId,
    titleAr = titleAr,
    receiptId = receiptId,
    receiptAr = receiptAr,
    remainingAr = remainingAr,
    atEpochMs = at.toEpochMilli(),
    day = day.toString()
)
