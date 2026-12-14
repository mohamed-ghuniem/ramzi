package eg.masaad.app

import eg.masaad.app.data.BlindIndex
import eg.masaad.app.util.Arabic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * توحيد العربي والفهرس الأعمى: بنأكد النص الناتج نفسه، مش بس إن البصمات متساوية،
 * عشان أي قاعدة تتكسر يقولنا هي إيه.
 */
class ArabicIndexTest {

    private val key = ByteArray(32) { (it * 7).toByte() }

    @Test
    fun alefFormsFoldToTheSameWord() {
        val hamzaAbove = Arabic.normalize("أحمد")
        val hamzaBelow = Arabic.normalize("إحمد")
        val plain = Arabic.normalize("احمد")
        val madda = Arabic.normalize("آحمد")

        assertEquals("احمد", hamzaAbove)
        assertEquals("احمد", hamzaBelow)
        assertEquals("احمد", plain)
        assertEquals("احمد", madda)

        val fp = BlindIndex.fingerprint(plain, key)
        assertEquals(fp, BlindIndex.fingerprint(hamzaAbove, key))
        assertEquals(fp, BlindIndex.fingerprint(hamzaBelow, key))
        assertEquals(fp, BlindIndex.fingerprint(madda, key))
    }

    @Test
    fun tatweelIsRemoved() {
        assertEquals("محمد", Arabic.normalize("محمـــد"))
        assertEquals("محمد", Arabic.normalize("محمـد"))
        assertEquals(
            BlindIndex.fingerprint("محمد", key),
            BlindIndex.fingerprint(Arabic.normalize("محمـــد"), key)
        )
    }

    @Test
    fun harakatAreStripped() {
        assertEquals("محمد", Arabic.normalize("مُحَمَّد"))
        assertEquals("كتب", Arabic.normalize("كَتَبَ"))
        assertEquals(
            BlindIndex.fingerprint("كتب", key),
            BlindIndex.fingerprint(Arabic.normalize("كَتَبَ"), key)
        )
    }

    @Test
    fun taMarbutaAndAlefMaksuraFold() {
        assertEquals("مدرسه", Arabic.normalize("مدرسة"))
        assertEquals("علي", Arabic.normalize("على"))
        assertEquals(
            BlindIndex.fingerprint("مدرسه", key),
            BlindIndex.fingerprint(Arabic.normalize("مدرسة"), key)
        )
    }

    @Test
    fun differentWordsDoNotCollide() {
        val a = BlindIndex.fingerprint("كتب", key)
        val b = BlindIndex.fingerprint("كتم", key)
        val c = BlindIndex.fingerprint("سفر", key)
        assertNotEquals(a, b)
        assertNotEquals(a, c)
        assertNotEquals(b, c)
        assertEquals("بصمة قصيرة ثابتة", 16, a.length)
    }

    @Test
    fun storedEntryIsFoundByEveryVariantTheUserMightType() {
        val stored = BlindIndex.entry("أحمد قال لي بكرة الصبح", key)

        val variants = listOf("احمد", "أحمد", "إحمد", "اَحْمَد", "احمـــد")
        variants.forEach { typed ->
            val fp = BlindIndex.fingerprint(Arabic.normalize(typed), key)
            assertTrue("entry did not contain fingerprint of '$typed' (fp=$fp, entry=$stored)", stored.contains(fp))
        }

        /* كلمة مش موجودة لازم ماتلاقيش */
        val missing = BlindIndex.fingerprint(Arabic.normalize("سيارة"), key)
        assertTrue("false positive for a word that was never stored", !stored.contains(missing))
    }

    @Test
    fun tokensDropOneLetterNoiseAndDuplicates() {
        val tokens = BlindIndex.tokens("أحمد أحمد و أحمد")
        /* حرف واحد زي "و" مش بيدخل الفهرس، والتكرار بيتشال */
        assertEquals(listOf("احمد"), tokens)
    }
}
