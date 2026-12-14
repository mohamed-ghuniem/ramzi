package eg.masaad.app.prayday.model

import eg.masaad.app.prayday.port.DayTimes
import eg.masaad.app.prayday.port.Prayer
import java.time.Instant
import java.time.LocalDate

/** The six gaps of a prayer-day. The day is the prayers; there is no clock grid. */
enum class SlotKind(val ar: String, val shortAr: String) {
    DAWN("بين الفجر والشروق", "الفجر"),
    MORNING("من الشروق للظهر", "الضحى"),
    MIDDAY("بين الظهر والعصر", "الظهر"),
    AFTERNOON("بين العصر والمغرب", "العصر"),
    EVENING("بين المغرب والعشاء", "المغرب"),
    NIGHT("بعد العشاء", "الليل"),
}

/** What a person has to do. [minutes] is the honest estimate the app already holds. */
data class AgendaItem(
    val id: String,
    val title: String,
    val minutes: Int,
    val preferredSlot: SlotKind? = null,
    val deadline: Instant? = null,
    val done: Boolean = false,
    val movable: Boolean = true,
    /** Higher = kept in place longer when the day has to shed something. */
    val weight: Int = 0,
)

data class PlacedItem(
    val item: AgendaItem,
    /** True when the slot has room for it once the items before it are counted. */
    val fits: Boolean,
    val startsAfterMinutes: Int,
)

data class Slot(
    val kind: SlotKind,
    val start: Instant,
    val end: Instant,
    val minutes: Int,
    val opensWith: Prayer,
    val closesWith: Prayer,
    val items: List<PlacedItem>,
    val neededMinutes: Int,
) {
    val name: String get() = kind.ar
    val shortName: String get() = kind.shortAr
    val spareMinutes: Int get() = minutes - neededMinutes
    /** Too short for what is in it, with a five minute cushion so nothing is booked back to back. */
    val isShort: Boolean get() = neededMinutes > 0 && neededMinutes + SLACK_MINUTES > minutes
    val isEmpty: Boolean get() = items.isEmpty()
    val doneCount: Int get() = items.count { it.item.done }
    val leftCount: Int get() = items.count { !it.item.done }

    fun hasRoomFor(minutesToAdd: Int): Boolean = neededMinutes + minutesToAdd + SLACK_MINUTES <= minutes

    companion object { const val SLACK_MINUTES = 5 }
}

/** A concrete proposal: this item does not fit where it is, move it to [to]. */
data class MoveOffer(
    val itemId: String,
    val itemTitle: String,
    val minutes: Int,
    val from: SlotKind,
    val to: SlotKind?,
    val toDay: LocalDate,
    val toNextDay: Boolean,
    val reason: String,
)

/** Where we are in the day. He named three of these; the other two keep the edges honest. */
enum class DayMoment {
    BEFORE_FAJR,
    AFTER_ISHA,
    NEXT_PRAYER_SOON,
    PRAYER_NOW,
    IN_SLOT,
}

data class DayPlan(
    val day: LocalDate,
    val times: DayTimes,
    val items: List<AgendaItem>,
    val slots: List<Slot>,
    val unplaced: List<AgendaItem>,
    val offers: List<MoveOffer>,
    val shifts: List<PrayerShift>,
) {
    fun slotAt(now: Instant): Slot? = slots.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }

    fun slot(kind: SlotKind): Slot? = slots.firstOrNull { it.kind == kind }

    val shortSlots: List<Slot> get() = slots.filter { it.isShort }
    val totalItems: Int get() = slots.sumOf { it.items.size }
    val totalLeft: Int get() = slots.sumOf { it.leftCount }
}

/** How much this prayer moved against yesterday, in minutes. The day is never the same twice. */
data class PrayerShift(val prayer: Prayer, val minutes: Int)

data class MoveResult(
    val plan: DayPlan,
    val destination: SlotKind?,
    val nextDay: Boolean,
    val message: String,
)

data class NowView(
    val plan: DayPlan,
    val now: Instant,
    val slot: Slot,
    val nextSlot: Slot?,
    val nextSlotTomorrow: Boolean,
    val moment: DayMoment,
    val nextPrayer: Prayer,
    val nextPrayerAt: Instant,
    val minutesToNextPrayer: Int,
    val minutesLeftInSlot: Int,
    val elapsedFraction: Float,
    val headline: String,
    val subline: String,
    val itemsInSlot: List<PlacedItem>,
    val fitsNow: List<PlacedItem>,
    val wontMakeIt: List<PlacedItem>,
    val carryOver: List<AgendaItem>,
    val offer: MoveOffer?,
    val fajrTomorrow: Instant,
    val dayShiftLine: String?,
)
