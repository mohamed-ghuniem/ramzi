package eg.masaad.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eg.masaad.app.data.AppDb
import eg.masaad.app.papers.store.PaperEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * جدول الورق جوه قاعدة التطبيق نفسها: الكتابة والقراءة والبحث والدَّين.
 * الاختبار ده على قاعدة حقيقية، مش على mock.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = MasaadApp::class)
class PaperStoreTest {

    private fun paper(id: String, title: String, due: String?, amount: Long?, search: String = "صيدليه النور") = PaperEntity(
        id = id,
        kind = "RECEIPT",
        title = title,
        folder = "أوراق المدرسة",
        bodyText = "صيدلية النور 302.50",
        searchText = search,
        imagePath = "papers/$id.jpg",
        capturedAt = 1_766_000_000_000,
        issuedOn = "2026-03-12",
        issuedUncertain = false,
        dueOn = due,
        dueUncertain = due == null,
        amountMinor = amount,
        amountUncertain = amount == null,
        currency = "EGP",
        ocrConfidence = 0.91f,
        needsReview = due == null || amount == null,
        tags = "صيدليه النور فاتوره"
    )

    @Test
    fun aPaperRoundTripsAndIsFoundBySearch() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dao = AppDb.get(ctx).papers()

        dao.insert(paper("p1", "فاتورة صيدلية النور", "2026-12-20", 30250L))
        dao.insert(paper("p2", "ورقة مدرسة", null, null, search = "ورقه مدرسه"))

        assertEquals(2, dao.count())
        val back = dao.byId("p1")
        assertEquals("فاتورة صيدلية النور", back?.title)
        assertEquals(30250L, back?.amountMinor)
        assertEquals("2026-12-20", back?.dueOn)
        assertEquals(0.91f, back?.ocrConfidence ?: 0f, 0.0001f)

        /* اللي مش متأكد منه بيتخزن null، مش تاريخ مخترع */
        val unsure = dao.byId("p2")
        assertNull("التاريخ الوهمي اتحفظ", unsure?.dueOn)
        assertNull(unsure?.amountMinor)
        assertTrue("لازم يتعلّم إنه محتاج مراجعة", unsure?.needsReview == true)

        val hits = dao.searchLike("صيدليه", 10)
        assertEquals(1, hits.size)
        assertEquals("p1", hits[0].id)

        val day = dao.forDay("2026-12-20")
        assertEquals(1, day.size)
    }
}
