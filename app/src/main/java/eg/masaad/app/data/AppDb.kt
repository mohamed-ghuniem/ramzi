package eg.masaad.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ConversationEntity::class, MessageEntity::class, ReminderEntity::class,
        ReceiptEntity::class, MemoryEntity::class, TemplateEntity::class,
        eg.masaad.app.khallasni.store.KhallasniReceiptEntity::class,
        eg.masaad.app.prayday.data.DayItemEntity::class,
        eg.masaad.app.papers.store.PaperEntity::class
    ],
    version = 6,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDb : RoomDatabase() {
    abstract fun conversations(): ConversationDao
    abstract fun messages(): MessageDao
    abstract fun reminders(): ReminderDao
    abstract fun receipts(): ReceiptDao
    abstract fun memories(): MemoryDao
    abstract fun templates(): TemplateDao

    abstract fun khallasniReceipts(): eg.masaad.app.khallasni.store.KhallasniReceiptDao

    abstract fun dayItems(): eg.masaad.app.prayday.data.DayItemDao

    abstract fun papers(): eg.masaad.app.papers.store.PaperDao

    companion object {
        @Volatile
        private var inst: AppDb? = null

        /**
         * من غير محادثات لمحادثات: بنعمل جدول المحادثات، وبنحط كل الرسايل القديمة
         * في محادثة واحدة بدل ما نمسحها. العنوان سايبه فاضي في الـSQL لأن
         * العناوين مشفّرة، والتطبيق بيعرض "محادثة" لحد ما تتسمى.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `conversations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `norm` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `convId` INTEGER NOT NULL DEFAULT 0")
                val now = System.currentTimeMillis()
                db.execSQL(
                    "INSERT INTO `conversations` (`id`, `title`, `norm`, `createdAt`, `updatedAt`) " +
                        "VALUES (1, '', '', $now, $now)"
                )
                db.execSQL("UPDATE `messages` SET `convId` = 1")
            }
        }

        /** من ٣ لـ٤: دفتر إيصالات "خلصني من النهاردة". */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `khallasni_receipts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`item_id` TEXT NOT NULL, `title_ar` TEXT NOT NULL, `receipt_id` TEXT NOT NULL, " +
                        "`receipt_ar` TEXT NOT NULL, `remaining_ar` TEXT, `at_epoch_ms` INTEGER NOT NULL, " +
                        "`day` TEXT NOT NULL)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_khallasni_receipts_item_id_day` " +
                        "ON `khallasni_receipts` (`item_id`, `day`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_khallasni_receipts_day` ON `khallasni_receipts` (`day`)"
                )
            }
        }

        /** من ٤ لـ٥: جدول يوم الصلاة (day_items). */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `day_items` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`minutes` INTEGER NOT NULL, `slotKind` TEXT, `dueAt` INTEGER, `done` INTEGER NOT NULL, " +
                        "`movable` INTEGER NOT NULL, `weight` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_items_slotKind` ON `day_items` (`slotKind`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_day_items_dueAt` ON `day_items` (`dueAt`)")
            }
        }

        /** من ٥ لـ٦: جدول الورق (papers). */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `papers` (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `folder` TEXT NOT NULL, `bodyText` TEXT NOT NULL, " +
                        "`searchText` TEXT NOT NULL, `imagePath` TEXT NOT NULL, `capturedAt` INTEGER NOT NULL, " +
                        "`issuedOn` TEXT, `issuedUncertain` INTEGER NOT NULL, `dueOn` TEXT, " +
                        "`dueUncertain` INTEGER NOT NULL, `amountMinor` INTEGER, `amountUncertain` INTEGER NOT NULL, " +
                        "`currency` TEXT NOT NULL, `ocrConfidence` REAL NOT NULL, `needsReview` INTEGER NOT NULL, " +
                        "`tags` TEXT NOT NULL, PRIMARY KEY(`id`))"
                )
            }
        }

        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "masaad.db")
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                .also { inst = it }
        }
    }
}
