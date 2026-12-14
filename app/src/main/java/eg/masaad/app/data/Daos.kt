package eg.masaad.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
    @Insert
    suspend fun insert(c: ConversationEntity): Long

    @Update
    suspend fun update(c: ConversationEntity)

    @Delete
    suspend fun delete(c: ConversationEntity)

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC, id DESC")
    fun all(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC, id DESC")
    suspend fun allNow(): List<ConversationEntity>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun byId(id: Long): ConversationEntity?

    @Query("SELECT COUNT(*) FROM conversations")
    suspend fun count(): Int

    @Query("UPDATE conversations SET updatedAt = :ts WHERE id = :id")
    suspend fun touch(id: Long, ts: Long)

    @Query("SELECT * FROM conversations WHERE norm LIKE '%' || :hash || '%'")
    suspend fun searchToken(hash: String): List<ConversationEntity>
}

@Dao
interface MessageDao {
    @Insert
    suspend fun insert(m: MessageEntity): Long

    @Query("SELECT * FROM messages ORDER BY ts ASC, id ASC")
    fun all(): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE convId = :convId ORDER BY ts ASC, id ASC")
    fun byConversation(convId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages ORDER BY ts DESC, id DESC LIMIT :n")
    suspend fun recent(n: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE convId = :convId ORDER BY ts DESC, id DESC LIMIT :n")
    suspend fun recentIn(convId: Long, n: Int): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE norm LIKE '%' || :hash || '%' ORDER BY ts DESC LIMIT 300")
    suspend fun searchToken(hash: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE ts <= :beforeTs ORDER BY ts DESC LIMIT 1")
    suspend fun lastBefore(beforeTs: Long): MessageEntity?

    /** آخر رسالة في كل محادثة، عشان قايمة المحادثات تتعرض من غير ما نسأل عن كل واحدة لوحدها. */
    @Query(
        "SELECT m.* FROM messages m INNER JOIN " +
            "(SELECT convId AS c, MAX(ts) AS mx FROM messages GROUP BY convId) g " +
            "ON g.c = m.convId AND g.mx = m.ts GROUP BY m.convId"
    )
    suspend fun lastPerConversation(): List<MessageEntity>

    @Query("DELETE FROM messages WHERE convId = :convId")
    suspend fun deleteIn(convId: Long)

    @Query("SELECT COUNT(*) FROM messages WHERE convId = :convId")
    suspend fun countIn(convId: Long): Int

    @Query("DELETE FROM messages")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM messages")
    suspend fun count(): Int
}

@Dao
interface ReminderDao {
    @Insert
    suspend fun insert(r: ReminderEntity): Long

    @Update
    suspend fun update(r: ReminderEntity)

    @Delete
    suspend fun delete(r: ReminderEntity)

    @Query("SELECT * FROM reminders WHERE done = 0 ORDER BY atMillis ASC")
    fun pending(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE done = 0 ORDER BY atMillis ASC")
    suspend fun pendingNow(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun byId(id: Long): ReminderEntity?
}

@Dao
interface ReceiptDao {
    @Insert
    suspend fun insert(r: ReceiptEntity): Long

    @Query("SELECT * FROM receipts ORDER BY ts DESC")
    fun all(): Flow<List<ReceiptEntity>>

    @Query("SELECT * FROM receipts WHERE norm LIKE '%' || :hash || '%' ORDER BY ts DESC")
    suspend fun searchToken(hash: String): List<ReceiptEntity>

    @Delete
    suspend fun delete(r: ReceiptEntity)
}

@Dao
interface MemoryDao {
    @Insert
    suspend fun insert(m: MemoryEntity): Long

    @Query("SELECT * FROM memories ORDER BY ts DESC LIMIT :n")
    suspend fun recent(n: Int): List<MemoryEntity>
}

@Dao
interface TemplateDao {
    @Insert
    suspend fun insert(t: TemplateEntity): Long

    @Query("SELECT * FROM templates ORDER BY id ASC")
    fun all(): Flow<List<TemplateEntity>>

    @Query("SELECT COUNT(*) FROM templates")
    suspend fun count(): Int
}
