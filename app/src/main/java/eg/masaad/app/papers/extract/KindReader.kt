package eg.masaad.app.papers.extract

import eg.masaad.app.papers.model.Field
import eg.masaad.app.papers.model.FieldStatus
import eg.masaad.app.papers.model.Thresholds
import eg.masaad.app.papers.model.Uncertainty
import eg.masaad.app.papers.text.ArabicText

/** The kinds of paper the app files. */
enum class PaperKind {
    RECEIPT,
    PRESCRIPTION,
    CONTRACT,
    SCHOOL_FORM,
    NOTE,
    OTHER,
}

/**
 * Which kind of paper this is, from the words on it. Egyptian vocabulary, because
 * that is what is printed on his papers.
 */
object KindReader {

    private val KEYWORDS: Map<PaperKind, List<Pair<String, Double>>> = mapOf(
        PaperKind.RECEIPT to listOf(
            "فاتوره" to 1.6, "فاتورة" to 1.6, "ايصال" to 1.6, "ضريبيه" to 1.0, "ضريبة" to 1.0,
            "كاشير" to 0.6, "الاجمالي" to 0.6, "المجموع" to 0.4, "صيدليه" to 0.5,
            "مطعم" to 0.5, "سوبر ماركت" to 0.5, "خصم" to 0.3,
        ),
        PaperKind.PRESCRIPTION to listOf(
            "روشته" to 1.2, "روشتة" to 1.2, "مجم" to 0.6, "جرعه" to 0.6, "جرعة" to 0.6,
            "كل ٨ ساعات" to 0.4, "كل 8 ساعات" to 0.6, "كبسول" to 0.5, "لبوس" to 0.6,
            "نقط" to 0.4, "شراب" to 0.4, "دكتور" to 0.4, "د." to 0.3, "تشخيص" to 0.5,
        ),
        PaperKind.CONTRACT to listOf(
            "عقد" to 1.2, "اتفاقيه" to 1.2, "اتفاقية" to 1.2, "بند" to 0.6,
            "الطرف الاول" to 1.0, "الطرف الثاني" to 1.0, "التزام" to 0.5,
            "ايجار" to 0.8, "ايجار" to 0.8, "مده العقد" to 0.8, "توقيع الطرفين" to 0.8,
        ),
        PaperKind.SCHOOL_FORM to listOf(
            "مدرسه" to 1.2, "مدرسة" to 1.2, "اداره تعليميه" to 0.8, "ادارة تعليمية" to 0.8,
            "طالب" to 0.7, "ولي الامر" to 0.9, "ولي الأمر" to 0.9, "فصل" to 0.4,
            "الصف" to 0.5, "مصروفات دراسيه" to 0.8, "مصروفات دراسية" to 0.8,
            "اقرار" to 0.5, "إقرار" to 0.5, "غياب" to 0.4,
        ),
        PaperKind.NOTE to listOf(
            "ملاحظه" to 0.8, "ملاحظة" to 0.8, "افتكر" to 0.5, "مطلوب مني" to 0.5,
        ),
    )

    fun read(page: PageText): Field<PaperKind> {
        val all = page.lines.joinToString("\n") { it.match }
        val scores = LinkedHashMap<PaperKind, Double>()
        for ((kind, words) in KEYWORDS) {
            var total = 0.0
            for ((word, weight) in words) {
                if (all.contains(ArabicText.normalizeForMatch(word))) total += weight
            }
            if (total > 0) scores[kind] = total
        }
        if (scores.isEmpty()) {
            return Field(
                value = PaperKind.OTHER,
                raw = null,
                status = FieldStatus.UNCERTAIN,
                confidence = 0.3,
                reasons = listOf(Uncertainty.UNKNOWN_KIND),
            )
        }
        val ranked = scores.entries.sortedByDescending { it.value }
        val top = ranked.first()
        val runnerUp = ranked.drop(1).firstOrNull()
        val clear = runnerUp == null || top.value >= runnerUp.value * 1.3
        val score = if (clear) 0.90 else 0.62
        return Field(
            value = top.key,
            raw = null,
            status = if (clear) FieldStatus.CERTAIN else FieldStatus.UNCERTAIN,
            confidence = if (clear) 0.90 else Thresholds.UNCERTAIN,
            reasons = if (clear) emptyList() else listOf(Uncertainty.UNKNOWN_KIND),
            alternatives = runnerUp?.let {
                listOf(eg.masaad.app.papers.model.Alternative(it.key, Uncertainty.UNKNOWN_KIND))
            } ?: emptyList(),
        )
    }
}
