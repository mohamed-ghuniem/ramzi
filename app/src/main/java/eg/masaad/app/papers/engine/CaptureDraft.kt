package eg.masaad.app.papers.engine

import eg.masaad.app.papers.extract.PaperKind
import eg.masaad.app.papers.model.Field
import eg.masaad.app.papers.model.Money
import eg.masaad.app.papers.ocr.OcrPage
import java.time.Instant
import java.time.LocalDate

/**
 * What one photograph produced, before the user has confirmed anything.
 *
 * Nothing here is filed yet. Every field carries its own doubt, and only the
 * fields marked CERTAIN (or that the user accepts on the confirm screen) are
 * ever written down.
 */
data class CaptureDraft(
    val id: String,
    val capturedAt: Instant,
    val imagePath: String,
    val page: OcrPage,
    /** The page in reading order, one line per line. */
    val text: String,
    val kind: Field<PaperKind>,
    val title: Field<String>,
    val date: Field<LocalDate>,
    val due: Field<LocalDate>,
    val amount: Field<Money>,
    val confidence: Double,
    /** True when the page could not be read at all: nothing is offered. */
    val unreadable: Boolean,
) {
    val markedCount: Int
        get() = listOf(kind, title, date, due, amount).count { it.marked }
}
