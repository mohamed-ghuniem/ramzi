package eg.masaad.app

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eg.masaad.app.data.AppDb
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * الترقية من غير محادثات لمحادثات: الرسايل اللي عنده في النسخة القديمة
 * لازم تفضل موجودة وتتنقل لمحادثة واحدة، مش تتمسح.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = MasaadApp::class)
class MigrationTest {

    private fun open(ctx: Context, name: String, version: Int, migrate: ((SupportSQLiteDatabase, Int, Int) -> Unit)?): SupportSQLiteOpenHelper =
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(ctx)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        /* مخطط النسخة ٢ زي ما كان بالحرف */
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `messages` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`role` TEXT NOT NULL, `text` TEXT NOT NULL, `norm` TEXT NOT NULL, " +
                                "`provider` TEXT NOT NULL, `ts` INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `reminders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`title` TEXT NOT NULL, `atMillis` INTEGER NOT NULL, `done` INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `receipts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`type` TEXT NOT NULL, `amount` REAL NOT NULL, `currency` TEXT NOT NULL, " +
                                "`dateMillis` INTEGER NOT NULL, `entity` TEXT NOT NULL, `raw` TEXT NOT NULL, " +
                                "`norm` TEXT NOT NULL, `ts` INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `memories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`text` TEXT NOT NULL, `ts` INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS `templates` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`text` TEXT NOT NULL)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
                        migrate?.invoke(db, oldVersion, newVersion)
                    }
                }).build()
        )

    @Test
    fun upgradeFromTwoKeepsMessagesInOneConversation() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-test.db"
        ctx.deleteDatabase(name)

        val v2 = open(ctx, name, 2, null)
        v2.writableDatabase.use { db ->
            db.execSQL("INSERT INTO messages (role, text, norm, provider, ts) VALUES ('user', 'فاتورة النت', 'n1', '', 1000)")
            db.execSQL("INSERT INTO messages (role, text, norm, provider, ts) VALUES ('assistant', 'تمام', 'n2', 'p', 2000)")
            db.execSQL("INSERT INTO memories (text, ts) VALUES ('ذكرى', 1500)")
        }
        v2.close()

        val v3 = open(ctx, name, 3) { db, _, _ -> AppDb.MIGRATION_2_3.migrate(db) }
        val db = v3.writableDatabase

        val convs = db.query("SELECT id, title FROM conversations").use { c ->
            val rows = ArrayList<Pair<Long, String>>()
            while (c.moveToNext()) rows.add(c.getLong(0) to c.getString(1))
            rows
        }
        assertEquals("لازم تبقى محادثة واحدة", 1, convs.size)
        assertEquals(1L, convs[0].first)
        assertEquals("عنوان فاضي لحد ما يتسمى", "", convs[0].second)

        val moved = db.query("SELECT COUNT(*) FROM messages WHERE convId = 1").use { c ->
            c.moveToFirst()
            c.getInt(0)
        }
        assertEquals("الرسايل القديمة كلها في المحادثة", 2, moved)

        val total = db.query("SELECT COUNT(*) FROM messages").use { c ->
            c.moveToFirst()
            c.getInt(0)
        }
        assertEquals("مفيش رسالة ضاعت", 2, total)

        val memories = db.query("SELECT COUNT(*) FROM memories").use { c ->
            c.moveToFirst()
            c.getInt(0)
        }
        assertEquals("الذاكرة ما اتلمستش", 1, memories)

        v3.close()
        ctx.deleteDatabase(name)
    }
}
