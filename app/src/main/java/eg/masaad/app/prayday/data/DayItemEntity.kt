package eg.masaad.app.prayday.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import eg.masaad.app.prayday.model.AgendaItem
import eg.masaad.app.prayday.model.SlotKind
import kotlinx.coroutines.flow.Flow

/**
 * The module's only storage: one table in the app's Room AppDb. The integrator registers the
 * entity and DAO and owns the migration; this module opens no database of its own.
 */
@Entity(tableName = "day_items", indices = [Index("slotKind"), Index("dueAt")])
data class DayItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val minutes: Int,
    /** SlotKind name, or null to let the engine place it in the first gap with room. */
    val slotKind: String?,
    /** Epoch millis, or null. */
    val dueAt: Long?,
    val done: Boolean,
    val movable: Boolean,
    val weight: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

fun DayItemEntity.toAgendaItem(): AgendaItem = AgendaItem(
    id = id,
    title = title,
    minutes = minutes,
    preferredSlot = slotKind?.let { runCatching { SlotKind.valueOf(it) }.getOrNull() },
    deadline = dueAt?.let { java.time.Instant.ofEpochMilli(it) },
    done = done,
    movable = movable,
    weight = weight,
)

fun AgendaItem.toEntity(now: Long, createdAt: Long = now): DayItemEntity = DayItemEntity(
    id = id,
    title = title,
    minutes = minutes,
    slotKind = preferredSlot?.name,
    dueAt = deadline?.toEpochMilli(),
    done = done,
    movable = movable,
    weight = weight,
    createdAt = createdAt,
    updatedAt = now,
)

@Dao
interface DayItemDao {
    @Query("SELECT * FROM day_items WHERE done = 0 ORDER BY weight DESC, createdAt ASC")
    fun observePending(): Flow<List<DayItemEntity>>

    @Query("SELECT * FROM day_items ORDER BY weight DESC, createdAt ASC")
    suspend fun all(): List<DayItemEntity>

    @Query("SELECT * FROM day_items WHERE done = 0")
    suspend fun pending(): List<DayItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DayItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<DayItemEntity>)

    @Query("UPDATE day_items SET slotKind = :slot, dueAt = NULL, updatedAt = :now WHERE id = :id")
    suspend fun moveToSlot(id: String, slot: String, now: Long)

    @Query("UPDATE day_items SET done = :done, updatedAt = :now WHERE id = :id")
    suspend fun setDone(id: String, done: Boolean, now: Long)

    @Query("DELETE FROM day_items WHERE id = :id")
    suspend fun deleteById(id: String)

    @Delete
    suspend fun delete(item: DayItemEntity)
}
