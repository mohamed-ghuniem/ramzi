package eg.masaad.app.papers.engine

import eg.masaad.app.papers.app.AppText
import eg.masaad.app.papers.app.PapersText
import eg.masaad.app.papers.extract.AmountReader
import eg.masaad.app.papers.extract.DateReader
import eg.masaad.app.papers.extract.PageText
import eg.masaad.app.papers.extract.PaperKind
import eg.masaad.app.papers.model.Field
import eg.masaad.app.papers.model.FieldStatus
import eg.masaad.app.papers.model.Money
import eg.masaad.app.papers.model.Uncertainty
import eg.masaad.app.papers.ocr.OcrLine
import eg.masaad.app.papers.ocr.OcrPage
import eg.masaad.app.papers.ocr.OcrPoint
import eg.masaad.app.papers.ocr.TextOrder
import java.time.LocalDate

/** The five things the confirm screen shows, in the order it shows them. */
enum class PaperField { KIND, TITLE, DATE, DUE, AMOUNT }

/** What the user did with one field. */
sealed interface Decision {
    data object Pending : Decision
    /** Index 0 is the reading the module suggests; 1.. are the other readings. */
    data class Accepted(val index: Int) : Decision
    data class Typed(val raw: String) : Decision
    data object Cleared : Decision
}

/** One reading the user can pick. */
data class Reading(val text: String, val isPrimary: Boolean)

/** One row of the single confirm screen. */
data class ConfirmRow(
    val field: PaperField,
    val label: String,
    val value: String?,
    val status: FieldStatus,
    /** Show the "مش متأكد" badge on this row. */
    val marked: Boolean,
    val reason: String?,
    val readings: List<Reading>,
    val placeholder: String,
    val decision: Decision,
    val invalidInput: Boolean = false,
)

/**
 * The confirm step: one screen, every extracted value on it, and the doubtful
 * ones marked with the reason they are doubtful.
 *
 * The rule the class enforces: an UNCERTAIN value is never saved unless the user
 * accepted it or typed it. If he taps save without touching it, the paper is
 * filed without that value and is flagged for review, because a wrong date is
 * worse than no date.
 */
data class PaperConfirmState(
    val draft: CaptureDraft,
    val decisions: Map<PaperField, Decision>,
    private val text: AppText,
    private val today: LocalDate,
) {

    fun accept(field: PaperField, index: Int = 0): PaperConfirmState =
        copy(decisions = decisions + (field to Decision.Accepted(index)))

    fun clear(field: PaperField): PaperConfirmState =
        copy(decisions = decisions + (field to Decision.Cleared))

    fun type(field: PaperField, raw: String): PaperConfirmState =
        copy(decisions = decisions + (field to Decision.Typed(raw)))

    /** Uncertain fields the user has not settled yet. */
    fun pendingMarked(): List<PaperField> = rows().filter { it.marked && it.decision is Decision.Pending }.map { it.field }

    fun rows(): List<ConfirmRow> = listOf(kindRow(), titleRow(), dateRow(), dueRow(), amountRow())

    // ------------------------------------------------------------------ rows

    private fun kindRow(): ConfirmRow {
        val f = draft.kind
        val readings = listOf(f.value) .filterNotNull().map { Reading(PapersText.kind(it), true) } +
            f.alternatives.map { Reading(PapersText.kind(it.value), false) }
        return ConfirmRow(
            field = PaperField.KIND,
            label = PapersText.labelKind,
            value = f.usable?.let { PapersText.kind(it) } ?: readings.firstOrNull()?.text,
            status = f.status,
            marked = f.marked,
            reason = PapersText.mainReason(f.reasons),
            readings = readings,
            placeholder = PapersText.nothingFound,
            decision = decisions[PaperField.KIND] ?: Decision.Pending,
        )
    }

    private fun titleRow(): ConfirmRow {
        val f = draft.title
        return ConfirmRow(
            field = PaperField.TITLE,
            label = PapersText.labelTitle,
            value = f.value?.let { text.outgoing(it) },
            status = f.status,
            marked = f.marked,
            reason = PapersText.mainReason(f.reasons),
            readings = emptyList(),
            placeholder = PapersText.placeholderTitle,
            decision = decisions[PaperField.TITLE] ?: Decision.Pending,
        )
    }

    private fun dateRow(): ConfirmRow = dateRowOf(PaperField.DATE, PapersText.labelDate, draft.date, PapersText.placeholderDate)

    private fun dueRow(): ConfirmRow = dateRowOf(PaperField.DUE, PapersText.labelDue, draft.due, PapersText.placeholderDue)

    private fun dateRowOf(field: PaperField, label: String, f: Field<LocalDate>, placeholder: String): ConfirmRow {
        val readings = ArrayList<Reading>()
        f.value?.let { readings += Reading(text.date(it), true) }
        f.alternatives.forEach { readings += Reading(text.date(it.value), false) }
        val decision = decisions[field] ?: Decision.Pending
        val typed = (decision as? Decision.Typed)?.raw
        val invalid = typed != null && TypedInput.date(typed, today).value == null
        return ConfirmRow(
            field = field,
            label = label,
            value = when {
                decision is Decision.Cleared -> null
                typed != null -> typed
                decision is Decision.Accepted -> readings.getOrNull(decision.index)?.text
                else -> f.value?.let { text.date(it) }
            },
            status = f.status,
            marked = f.marked && decision is Decision.Pending,
            reason = PapersText.mainReason(f.reasons),
            readings = readings,
            placeholder = placeholder,
            decision = decision,
            invalidInput = invalid,
        )
    }

    private fun amountRow(): ConfirmRow {
        val f = draft.amount
        val readings = ArrayList<Reading>()
        f.value?.let { readings += Reading(text.money(it.minor, it.currency), true) }
        f.alternatives.forEach { readings += Reading(text.money(it.value.minor, it.value.currency), false) }
        val decision = decisions[PaperField.AMOUNT] ?: Decision.Pending
        val typed = (decision as? Decision.Typed)?.raw
        val invalid = typed != null && TypedInput.amount(typed).value == null
        return ConfirmRow(
            field = PaperField.AMOUNT,
            label = PapersText.labelAmount,
            value = when {
                decision is Decision.Cleared -> null
                typed != null -> typed
                decision is Decision.Accepted -> readings.getOrNull(decision.index)?.text
                else -> f.value?.let { text.money(it.minor, it.currency) }
            },
            status = f.status,
            marked = f.marked && decision is Decision.Pending,
            reason = PapersText.mainReason(f.reasons),
            readings = readings,
            placeholder = PapersText.placeholderAmount,
            decision = decision,
            invalidInput = invalid,
        )
    }

    // --------------------------------------------------------------- resolved

    fun resolvedDate(field: PaperField): LocalDate? {
        val f = if (field == PaperField.DUE) draft.due else draft.date
        return when (val d = decisions[field] ?: Decision.Pending) {
            is Decision.Cleared -> null
            is Decision.Typed -> TypedInput.date(d.raw, today).value
            is Decision.Accepted -> if (d.index == 0) f.value else f.alternatives.getOrNull(d.index - 1)?.value
            Decision.Pending -> f.usable
        }
    }

    fun resolvedAmount(): Money? {
        val f = draft.amount
        return when (val d = decisions[PaperField.AMOUNT] ?: Decision.Pending) {
            is Decision.Cleared -> null
            is Decision.Typed -> TypedInput.amount(d.raw).value
            is Decision.Accepted -> if (d.index == 0) f.value else f.alternatives.getOrNull(d.index - 1)?.value
            Decision.Pending -> f.usable
        }
    }

    fun resolvedKind(): PaperKind {
        val f = draft.kind
        return when (val d = decisions[PaperField.KIND] ?: Decision.Pending) {
            is Decision.Accepted -> if (d.index == 0) f.value ?: PaperKind.OTHER
            else f.alternatives.getOrNull(d.index - 1)?.value ?: PaperKind.OTHER
            else -> f.value ?: PaperKind.OTHER
        }
    }

    fun resolvedTitle(): String {
        val f = draft.title
        return when (val d = decisions[PaperField.TITLE] ?: Decision.Pending) {
            is Decision.Typed -> text.outgoing(d.raw.trim())
            is Decision.Cleared -> PapersText.kind(resolvedKind())
            else -> f.value?.let { text.outgoing(it) } ?: PapersText.kind(resolvedKind())
        }
    }

    /**
     * What is still open when he taps save: every doubt he left standing, plus the
     * case of a paper with no date at all (no issue date and no deadline), which is
     * worth a second look later. A missing amount is not a problem on a paper that
     * has no amount.
     */
    fun leftUnsettled(): List<PaperField> {
        val out = ArrayList<PaperField>()
        val rows = rows()
        rows.filter { it.marked }.forEach { out += it.field }
        val noDateAtAll = draft.date.value == null && draft.due.value == null
        if (noDateAtAll) out += PaperField.DATE
        return out.distinct()
    }
}

/**
 * Parsing what the user types, with the same readers the OCR text goes through,
 * so "١٢/٣/٢٠٢٦" and "12/3/2026" and "٣٥٠" all mean what he expects.
 */
object TypedInput {

    private fun page(raw: String): PageText {
        val line = OcrLine(
            text = raw.trim(),
            confidence = 1f,
            box = listOf(OcrPoint(0f, 0f), OcrPoint(100f, 0f), OcrPoint(100f, 20f), OcrPoint(0f, 20f)),
        )
        return PageText.of(OcrPage("typed", 100, 20, listOf(line), TextOrder.LOGICAL))
    }

    fun date(raw: String, today: LocalDate): Field<LocalDate> {
        val read = DateReader.read(page(raw), today)
        val f = if (read.issue.value != null) read.issue else read.due
        return if (f.value == null) Field.missing(raw, Uncertainty.NOTHING_FOUND) else f.copy(status = FieldStatus.CERTAIN, confidence = 1.0)
    }

    fun amount(raw: String): Field<Money> {
        val f = AmountReader.read(page(raw))
        return if (f.value == null) Field.missing(raw, Uncertainty.NOTHING_FOUND) else f.copy(status = FieldStatus.CERTAIN, confidence = 1.0)
    }
}
