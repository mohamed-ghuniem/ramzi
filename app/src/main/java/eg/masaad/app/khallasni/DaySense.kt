package eg.masaad.app.khallasni

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Where we are in the day. prayer/PrayerSense is the app's only answer to this,
 * so the module asks instead of computing: no prayer times here, no private idea
 * of when a day ends, and gaps are named by prayers, not by hours.
 *
 * The facts this module needs from PrayerSense:
 *  - the app's zone,
 *  - which calendar day an instant belongs to (the day the receipt book keys on),
 *  - the prayer we are in, the next prayer, and the minutes between them.
 */
interface DaySense {

    val zone: ZoneId

    /** The app's day for this instant. */
    fun today(now: Instant): LocalDate

    /** Arabic name of the prayer we are in, e.g. "العصر". */
    fun currentNameAr(now: Instant): String?

    /** Arabic name of the next prayer, e.g. "المغرب". */
    fun nextNameAr(now: Instant): String?

    /** Whole minutes until the next prayer, or null when it is unknown. */
    fun minutesToNext(now: Instant): Int?
}

/**
 * Calendar-only fallback for tests and the desktop preview. The app never passes
 * this: it passes the adapter over PrayerSense.
 */
class SimpleDaySense(override val zone: ZoneId) : DaySense {
    override fun today(now: Instant): LocalDate = now.atZone(zone).toLocalDate()
    override fun currentNameAr(now: Instant): String? = null
    override fun nextNameAr(now: Instant): String? = null
    override fun minutesToNext(now: Instant): Int? = null
}

/** Fixed prayer facts, for the demo screen and the tests. */
class FixedDaySense(
    override val zone: ZoneId,
    private val current: String?,
    private val next: String?,
    private val minutes: Int?
) : DaySense {
    override fun today(now: Instant): LocalDate = now.atZone(zone).toLocalDate()
    override fun currentNameAr(now: Instant): String? = current
    override fun nextNameAr(now: Instant): String? = next
    override fun minutesToNext(now: Instant): Int? = minutes
}
