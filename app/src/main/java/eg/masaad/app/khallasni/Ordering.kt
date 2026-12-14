package eg.masaad.app.khallasni

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.min

enum class Urgency { OVERDUE, TODAY, TOMORROW, THIS_WEEK, LATER, UNDATED }

/**
 * The knobs of the ordering. The defaults are the shipped behaviour; tests move
 * them to prove a rule holds for a reason, not by luck.
 */
data class RankPolicy(
    val zone: ZoneId = ZoneId.of("Africa/Cairo"),
    /** How far ahead "soon" reaches. Inside it, the deadline curve is live. */
    val horizonHours: Double = 72.0,
    /** An overdue item stops escalating past this many hours late. */
    val overdueCapHours: Double = 72.0,
    /** Where "already late" starts. Slightly above "due right now". */
    val overdueBase: Double = 62.0,
    /** Each hour late adds this, up to the cap. Late is worse, but not endlessly. */
    val overduePerHour: Double = 0.18,
    /** Past this, an overdue item that can still be done starts losing rank. */
    val staleAfterDays: Long = 14,
    val stalePenalty: Double = 20.0,
    /** Every further day of being late costs this much, up to the cap. */
    val staleGrowthPerDay: Double = 0.8,
    val stalePenaltyCap: Double = 70.0,
    /** Beyond the horizon, consequence still counts, but it does not shout. */
    val farDamp: Double = 0.6,
    /** A thing that takes five minutes should not wait behind a two hour one. */
    val quickWinBonus: Double = 4.0
)

data class RankedItem(
    val item: PendingItem,
    val score: Double,
    val urgency: Urgency,
    val reasonAr: String
)

/**
 * The ordering, in one place and with no I/O, so it can be read, argued with and
 * tested. Score = consequence + deadline pressure + irreversibility + money at
 * stake + someone waiting + a small nudge for quick wins, minus a damping
 * penalty for old noise. The day comes from [DaySense], never from a local guess.
 */
class UrgencyRanker(
    private val policy: RankPolicy = RankPolicy(),
    private val day: DaySense = SimpleDaySense(policy.zone)
) {

    val zone: ZoneId get() = day.zone

    private val order: Comparator<RankedItem> =
        compareByDescending<RankedItem> { it.score }
            .thenBy { it.item.dueAt ?: Instant.MAX }
            .thenBy { it.item.id }

    fun rank(items: List<PendingItem>, now: Instant): List<RankedItem> =
        items.map { score(it, now) }.sortedWith(order)

    fun score(item: PendingItem, now: Instant): RankedItem {
        val hoursLeft: Double? = item.dueAt?.let {
            Duration.between(now, it).toMillis().toDouble() / 3_600_000.0
        }

        val beyondHorizon = hoursLeft != null && hoursLeft > policy.horizonHours
        var total = if (beyondHorizon) item.consequence.weight * policy.farDamp else item.consequence.weight

        if (hoursLeft != null) {
            total += when {
                hoursLeft < 0.0 -> policy.overdueBase + min(-hoursLeft, policy.overdueCapHours) * policy.overduePerHour
                hoursLeft <= policy.horizonHours -> 60.0 * (1.0 - hoursLeft / policy.horizonHours)
                else -> 0.0
            }
        }

        // A hard deadline cannot be done later, so it beats a soft one due at the
        // same hour. This is the "consequence, not just time" part.
        if (item.hardDeadline) total += 25.0

        val amount = item.amountEgp
        if (amount != null && amount > 0L) {
            total += min(30.0, 12.0 * log10(1.0 + amount.toDouble() / 100.0))
        }

        val personWaiting = item.personNameAr != null &&
            (item.kind == SourceKind.PROMISES || item.kind == SourceKind.MESSAGES)
        if (personWaiting) total += 18.0

        /* الوعد اللي قطعه على نفسه مبيضعفش مع الوقت: اللي قاله لنفسه لسه قاله */
        if (hoursLeft != null && !item.hardDeadline && item.consequence != Consequence.COMMITMENT) {
            val daysLate = -hoursLeft / 24.0
            if (daysLate > policy.staleAfterDays) {
                val growth = min(policy.stalePenaltyCap, (daysLate - policy.staleAfterDays) * policy.staleGrowthPerDay)
                total -= policy.stalePenalty + growth
            }
        }

        if (item.effortMinutes in 1..5) total += policy.quickWinBonus

        val urgency = urgencyOf(item, hoursLeft, now)
        return RankedItem(item, round2(total), urgency, reasonOf(item, hoursLeft, urgency))
    }

    private fun urgencyOf(item: PendingItem, hoursLeft: Double?, now: Instant): Urgency {
        val dueAt = item.dueAt
        if (dueAt == null || hoursLeft == null) return Urgency.UNDATED
        if (hoursLeft < 0.0) return Urgency.OVERDUE
        val today = day.today(now)
        val dueDate = dueAt.atZone(day.zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(today, dueDate)
        return when {
            days <= 0L -> Urgency.TODAY
            days == 1L -> Urgency.TOMORROW
            days <= 7L -> Urgency.THIS_WEEK
            else -> Urgency.LATER
        }
    }

    private fun reasonOf(item: PendingItem, hoursLeft: Double?, urgency: Urgency): String {
        val daysLate = if (hoursLeft != null && hoursLeft < 0.0) {
            ceil(-hoursLeft / 24.0).toLong().coerceAtLeast(1L)
        } else 0L
        val dueDay = item.dueAt?.atZone(day.zone)?.dayOfWeek
        val amount = item.amountEgp
        return when {
            urgency == Urgency.OVERDUE && item.hardDeadline -> Ar.reasonOverdueHard(daysLate)
            urgency == Urgency.OVERDUE && item.consequence == Consequence.MONEY -> Ar.reasonOverdueMoney(daysLate)
            urgency == Urgency.OVERDUE -> Ar.reasonOverdueDays(daysLate)
            urgency == Urgency.TODAY -> Ar.REASON_TODAY
            item.kind == SourceKind.PROMISES && item.personNameAr != null ->
                Ar.reasonPromise(item.personNameAr)
            urgency == Urgency.TOMORROW -> Ar.REASON_TOMORROW
            amount != null && amount > 0L -> Ar.reasonMoney(amount)
            item.hardDeadline -> Ar.REASON_HARD_LATER
            urgency == Urgency.THIS_WEEK && dueDay != null -> Ar.reasonWeekday(dueDay)
            else -> Ar.REASON_LATER
        }
    }

    private fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0
}
