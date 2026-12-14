package eg.masaad.app.papers.engine

import eg.masaad.app.papers.extract.PageText
import eg.masaad.app.papers.extract.PaperKind
import eg.masaad.app.papers.model.Field
import eg.masaad.app.papers.model.FieldStatus
import eg.masaad.app.papers.model.Uncertainty
import eg.masaad.app.papers.text.ArabicText

/**
 * A name for the paper, taken from the paper itself: the shop, the school, the
 * doctor. Falls back to the kind's own name, and says so when it had to.
 */
object TitleReader {

    private val MERCHANT = listOf("صيدليه", "صيدلية", "مطعم", "سوبر ماركت", "متجر", "مركز", "شركه", "مؤسسه", "مكتبه", "كافيه", "معرض")
    private val GENERIC = listOf("فاتوره ضريبيه", "فاتوره", "ايصال", "روشته", "اقرار ولي الامر", "عقد", "فاتورة ضريبية")

    fun read(page: PageText, kind: PaperKind): Field<String> {
        val lines = page.lines.filter { it.text.isNotBlank() }

        fun clean(s: String): String = s.trim().trim(':', '،', '.', '-', ' ').replace(Regex("\\s+"), " ")

        fun best(predicate: (String) -> Boolean): Field<String>? {
            val hit = lines.firstOrNull { predicate(it.match) } ?: return null
            val value = clean(hit.text)
            if (value.length < 3) return null
            val status = if (hit.confidence >= 0.80f) FieldStatus.CERTAIN else FieldStatus.UNCERTAIN
            return Field(
                value = value,
                raw = hit.text,
                status = status,
                confidence = hit.confidence.toDouble(),
                reasons = if (status == FieldStatus.CERTAIN) emptyList() else listOf(Uncertainty.LOW_OCR),
            )
        }

        when (kind) {
            PaperKind.RECEIPT -> best { m -> MERCHANT.any { m.contains(it) } }?.let { return it }
            PaperKind.SCHOOL_FORM -> best { m -> m.contains("مدرسه") || m.contains("مدرسة") }?.let { return it }
            PaperKind.PRESCRIPTION -> {
                val patient = best { m -> m.contains("الاسم") }
                val doctor = best { m -> m.contains("د.") || m.contains("دكتور") }
                val chosen = patient ?: doctor
                if (chosen != null) {
                    val value = if (patient != null) "روشتة ${clean(chosen.value!!.substringAfter(':').substringAfter("الاسم"))}"
                    else "روشتة ${chosen.value}"
                    return chosen.copy(value = clean(value))
                }
            }
            else -> Unit
        }

        val generic = best { m -> m.length in 8..48 && ArabicText.tokens(m).size >= 2 && GENERIC.none { g -> m.trim().startsWith(g) } }
        if (generic != null) return generic

        val anyLine = best { m -> m.length in 4..48 }
        if (anyLine != null) return anyLine

        return Field.missing(reason = Uncertainty.NOTHING_FOUND)
    }
}
