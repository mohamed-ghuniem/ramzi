package eg.masaad.app.khallasni

import java.time.Instant

/**
 * Which part of his day an item comes from. The id is only used to route the
 * item back to the subsystem that owns it when the app tries to act.
 */
enum class SourceKind { PAPERS, MONEY, REMINDERS, PROMISES, MESSAGES, APPOINTMENTS, OTHER }

/**
 * What happens if the item is missed. The weight feeds the ordering, so a legal
 * deadline outranks a friendly chat message even when both are due today.
 */
enum class Consequence(val weight: Double) {
    LEGAL(100.0),
    /**
     * COMMITMENT — حاجة هو قالها لنفسه (تذكير عمله بنفسه، وعد قطعه على نفسه).
     * فوق أي حاجة معلوماتية، وتحت أي ميعاد نهاري صارم (فلوس، غرامة، حجز بيسقط)،
     * ومش بتضعف مع الوقت زي الزحمة القديمة.
     */
    COMMITMENT(70.0),
    HEALTH(85.0),
    MONEY(80.0),
    FAMILY(72.0),
    WORK(55.0),
    SOCIAL(34.0),
    NONE(8.0)
}

/**
 * What the app is allowed to do about an item on its own.
 * SAFE            the app acts by itself and reports a receipt.
 * NEEDS_APPROVAL  money, or words sent as him: he decides.
 * IMPOSSIBLE      nobody but him, in person.
 * NONE            the source offers no action.
 */
enum class AutoActionKind { SAFE, NEEDS_APPROVAL, IMPOSSIBLE, NONE }

/**
 * One pending thing, as a subsystem reports it. Everything the ordering needs is
 * on the item, so the page never has to go back and ask a subsystem why.
 */
data class PendingItem(
    val id: String,
    val sourceId: String,
    val kind: SourceKind,
    val titleAr: String,
    val detailAr: String? = null,
    val dueAt: Instant? = null,
    val hardDeadline: Boolean = false,
    val consequence: Consequence = Consequence.NONE,
    val personNameAr: String? = null,
    val amountEgp: Long? = null,
    val effortMinutes: Int = 10,
    val autoAction: AutoActionKind = AutoActionKind.NONE,
    val blockedReasonAr: String? = null,
    val evidenceRef: String? = null
) {
    init {
        require(id.isNotBlank()) { "id must not be blank" }
        require(sourceId.isNotBlank()) { "sourceId must not be blank" }
        require(titleAr.isNotBlank()) { "titleAr must not be blank" }
        require(effortMinutes >= 0) { "effortMinutes must not be negative" }
    }
}
