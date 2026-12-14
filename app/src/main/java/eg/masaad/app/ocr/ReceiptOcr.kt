package eg.masaad.app.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import eg.masaad.app.data.Crypto
import eg.masaad.app.data.ReceiptEntity
import eg.masaad.app.data.Secret
import eg.masaad.app.util.Arabic
import kotlinx.coroutines.suspendCancellableCoroutine
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.coroutines.resume

/**
 * قراءة الفواتير على الجهاز نفسه.
 * محرّك القراءة اتشال من التطبيق لحد ما محرّك الورق (OCR) يتحمّل عند أول استعمال،
 * فالدالة دي بترجع نص فاضي والشاشة بتقول له بالعربي إنها مقدرتش تقرا.
 * التحليل (parse) لسه شغال زي ما هو، فالتجربة هتكتمل لما المحرّك يرجع.
 */
object ReceiptOcr {

    suspend fun textFromImage(ctx: Context, uri: Uri): String = ""

    suspend fun textFromPdf(ctx: Context, uri: Uri): String {
        val sb = StringBuilder()
        var pfd: ParcelFileDescriptor? = null
        try {
            pfd = ctx.contentResolver.openFileDescriptor(uri, "r") ?: return ""
            PdfRenderer(pfd).use { renderer ->
                val max = minOf(renderer.pageCount, 6)
                for (i in 0 until max) {
                    renderer.openPage(i).use { page ->
                        val w = page.width.coerceAtLeast(600)
                        val h = page.height.coerceAtLeast(600)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(android.graphics.Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        sb.append(textOfBitmap(bmp)).append("\n")
                        bmp.recycle()
                    }
                }
            }
        } catch (t: Throwable) {
            /* ملف تالف أو مش PDF: بنرجع اللي اتقرأ */
        } finally {
            runCatching { pfd?.close() }
        }
        return sb.toString()
    }

    private suspend fun textOfBitmap(bmp: Bitmap): String = ""

    private fun firstNumber(raw: String): Double? {
        val m = Regex("\\d{1,7}(?:[.,]\\d{1,2})?").findAll(raw)
        val values = m.mapNotNull { it.value.replace(',', '.').toDoubleOrNull() }.toList()
        return values.maxOrNull()
    }

    fun parse(raw: String): ReceiptEntity {
        val clean = raw.replace('\u066B', '.').replace('\u066C', ',')
        val amountMatch = Regex(
            "(?i)(total|الإجمالي|الاجمالي|اجمالي|المجموع|amount|المطلوب|صافي)\\D{0,14}(\\d{1,7}(?:[.,]\\d{1,2})?)"
        ).find(clean)
        val amount = amountMatch?.groupValues?.get(2)?.replace(',', '.')?.toDoubleOrNull()
            ?: firstNumber(clean)
            ?: 0.0

        val date = Regex("(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(clean)?.let {
            runCatching {
                SimpleDateFormat("yyyy-M-d", Locale.US).parse(it.value)!!.time
            }.getOrNull()
        } ?: Regex("(\\d{1,2})[/-](\\d{1,2})[/-](\\d{2,4})").find(clean)?.let { m ->
            runCatching {
                val d = m.groupValues[1]
                val mo = m.groupValues[2]
                var y = m.groupValues[3]
                if (y.length == 2) y = "20$y"
                SimpleDateFormat("d-M-yyyy", Locale.US).parse("$d-$mo-$y")!!.time
            }.getOrNull()
        } ?: System.currentTimeMillis()

        val lines = clean.lines().map { it.trim() }.filter { it.length > 2 }
        val entity = lines.firstOrNull { line ->
            !Regex("(?i)^(total|invoice|receipt|فاتورة|إيصال|رقم|date|تاريخ)").containsMatchIn(line)
        }?.take(60).orEmpty()

        val lower = clean.lowercase()
        val type = when {
            Regex("(بنزين|وقود|محطة|fuel|petrol)").containsMatchIn(lower) -> "وقود"
            Regex("(مطعم|كافيه|قهوة|restaurant|cafe|food)").containsMatchIn(lower) -> "أكل"
            Regex("(صيدلية|دواء|pharmacy)").containsMatchIn(lower) -> "دواء"
            Regex("(سوبر|بقالة|ماركت|market|grocery)").containsMatchIn(lower) -> "بقالة"
            Regex("(كهربا|غاز|مياه|فاتورة|bill|utility)").containsMatchIn(lower) -> "فاتورة خدمة"
            else -> "فاتورة"
        }

        return ReceiptEntity(
            type = type,
            amount = amount,
            currency = "EGP",
            dateMillis = date,
            entity = Secret(entity),
            raw = Secret(raw.take(4000)),
            norm = Crypto.blind("$type $entity $raw".take(4000))
        )
    }
}
