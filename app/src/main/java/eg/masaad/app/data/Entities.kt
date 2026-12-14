package eg.masaad.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * محادثة. العنوان مشفّر زيه زي نص الرسائل، والبحث فيه بالفهرس الأعمى
 * اللي في عمود norm، فاسم المحادثة نفسه مايبقاش مقروء في الملف.
 */
@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: Secret,
    val norm: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,
    val text: Secret,
    val norm: String = "",
    val provider: String = "",
    val ts: Long = System.currentTimeMillis(),
    /* 0 = رسالة قديمة قبل ما المحادثات تبقى موجودة، والترحيل بيلزقها في محادثة */
    @ColumnInfo(defaultValue = "0") val convId: Long = 0
)

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: Secret,
    val atMillis: Long,
    val done: Boolean = false
)

@Entity(tableName = "receipts")
data class ReceiptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val amount: Double,
    val currency: String,
    val dateMillis: Long,
    val entity: Secret,
    val raw: Secret,
    val norm: String = "",
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: Secret,
    val ts: Long = System.currentTimeMillis()
)

@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: Secret
)
