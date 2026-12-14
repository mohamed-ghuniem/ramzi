package eg.masaad.app.papers.model

/**
 * How much the module trusts one extracted value.
 *
 * CERTAIN  - read cleanly, matches a label, no competing reading. Saved as is.
 * UNCERTAIN - there is a reading, but something about it is doubtful. It is shown
 *             on the confirm screen with a "مش متأكد" badge and is NOT saved
 *             unless the user accepts or edits it.
 * MISSING  - nothing usable was read. Never invented; the paper is saved without it.
 */
enum class FieldStatus { CERTAIN, UNCERTAIN, MISSING }

/** Why a value is not certain. Each maps to one plain Egyptian Arabic sentence. */
enum class Uncertainty {
    LOW_OCR,
    DIGITS_UNCLEAR,
    SEPARATORS_LOST,
    SHORT_YEAR,
    DAY_MONTH_ORDER,
    HIJRI_CALENDAR,
    PARTIAL_DATE,
    RELATIVE_WORD,
    TWO_VALUES,
    NO_LABEL,
    SUBTOTAL_ONLY,
    IMPOSSIBLE,
    UNKNOWN_KIND,
    NOTHING_FOUND,
}

/** A second reading the user can pick instead of the first one. */
data class Alternative<T>(val value: T, val note: Uncertainty)

/**
 * One extracted value plus everything needed to show it honestly:
 * the raw text it came from, its confidence, why it is doubtful, and the
 * other readings that are plausible.
 */
data class Field<T>(
    val value: T? = null,
    val raw: String? = null,
    val status: FieldStatus = FieldStatus.MISSING,
    val confidence: Double = 0.0,
    val reasons: List<Uncertainty> = emptyList(),
    val alternatives: List<Alternative<T>> = emptyList(),
    val acceptedByUser: Boolean = false,
) {
    /** The value that may be written down: only a certain or a user-accepted one. */
    val usable: T? get() = if (status == FieldStatus.CERTAIN || acceptedByUser) value else null

    val marked: Boolean get() = status == FieldStatus.UNCERTAIN

    fun acceptedAs(chosen: T? = value): Field<T> =
        copy(value = chosen, status = FieldStatus.CERTAIN, acceptedByUser = true)

    companion object {
        fun <T> missing(raw: String? = null, reason: Uncertainty = Uncertainty.NOTHING_FOUND): Field<T> =
            Field(value = null, raw = raw, status = FieldStatus.MISSING, confidence = 0.0, reasons = listOf(reason))
    }
}

enum class Currency(val code: String, val spoken: String) {
    EGP("EGP", "جنيه"),
    SAR("SAR", "ريال"),
    USD("USD", "دولار"),
    OTHER("XXX", ""),
}

/** Money in minor units so nothing is ever rounded away. */
data class Money(val minor: Long, val currency: Currency = Currency.EGP) {
    val pounds: Double get() = minor / 100.0
}

object Thresholds {
    /** At or above this, a value is saved without asking. */
    const val CERTAIN = 0.85

    /** Below this, nothing is offered at all. */
    const val UNCERTAIN = 0.45

    fun statusOf(score: Double): FieldStatus = when {
        score >= CERTAIN -> FieldStatus.CERTAIN
        score >= UNCERTAIN -> FieldStatus.UNCERTAIN
        else -> FieldStatus.MISSING
    }
}
