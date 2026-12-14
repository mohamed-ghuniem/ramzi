package eg.masaad.app.prayday.engine

import eg.masaad.app.prayday.model.AgendaItem
import eg.masaad.app.prayday.model.DayMoment
import eg.masaad.app.prayday.model.DayPlan
import eg.masaad.app.prayday.model.MoveOffer
import eg.masaad.app.prayday.model.MoveResult
import eg.masaad.app.prayday.model.NowView
import eg.masaad.app.prayday.model.PrayerShift
import eg.masaad.app.prayday.model.Slot
import eg.masaad.app.prayday.model.SlotKind
import eg.masaad.app.prayday.port.ArabicPort
import eg.masaad.app.prayday.port.DayTimes
import eg.masaad.app.prayday.port.Prayer
import eg.masaad.app.prayday.port.PrayerSensePort
import java.time.Instant
import kotlin.math.abs

/**
 * The prayer-shaped day. Ask it for the day, ask it where we are in it, ask it to move something.
 * It holds no state and never reads a clock: the caller passes [now].
 */
class DayEngine(
    private val sense: PrayerSensePort,
    private val ar: ArabicPort,
    private val soonMinutes: Int = SOON_MINUTES,
    private val prayerNowMinutes: Int = PRAYER_NOW_MINUTES,
) {

    fun planFor(now: Instant, items: List<AgendaItem>): DayPlan {
        val day = sense.dayContaining(now)
        return planForDay(day, items)
    }

    fun planForDay(day: java.time.LocalDate, items: List<AgendaItem>): DayPlan {
        val times = sense.timesFor(day)
        val yesterday = runCatching { sense.timesFor(day.minusDays(1)) }.getOrNull()
        return Planner.plan(day, times, items, shifts(times, yesterday), ar)
    }

    fun now(now: Instant, items: List<AgendaItem>): NowView = viewOf(planFor(now, items), now)

    fun viewOf(plan: DayPlan, now: Instant): NowView {
        val slot = plan.slotAt(now) ?: plan.slots.last()
        val minutesToNext = SlotShaper.minutesBetween(now, slot.end)
        val elapsed = SlotShaper.minutesBetween(slot.start, now)
        val moment = momentFor(slot, now, elapsed, minutesToNext, plan)
        val leftInSlot = slot.items.filter { !it.item.done }
        var cursor = 0
        val fits = mutableListOf<eg.masaad.app.prayday.model.PlacedItem>()
        val wont = mutableListOf<eg.masaad.app.prayday.model.PlacedItem>()
        for (p in leftInSlot) {
            if (cursor + p.item.minutes <= minutesToNext) {
                fits += p
                cursor += p.item.minutes
            } else {
                wont += p
            }
        }
        val carryOver = plan.slots.takeWhile { it.kind != slot.kind }
            .flatMap { s -> s.items.filter { !it.item.done }.map { it.item } }

        val laterToday = plan.slots.dropWhile { it.kind != slot.kind }.drop(1).firstOrNull()
        // The night gap is the last one: what comes next is the first gap of the next prayer day.
        val nextSlot = laterToday ?: SlotShaper.shape(sense.timesFor(plan.day.plusDays(1))).first()
        val soonOffer = plan.offers.firstOrNull { it.from == slot.kind }
            ?: wont.firstOrNull()?.let { offerFor(plan, it, slot) }

        return NowView(
            plan = plan,
            now = now,
            slot = slot,
            nextSlot = nextSlot,
            nextSlotTomorrow = laterToday == null,
            moment = moment,
            nextPrayer = slot.closesWith,
            nextPrayerAt = slot.end,
            minutesToNextPrayer = minutesToNext,
            minutesLeftInSlot = minutesToNext,
            elapsedFraction = if (slot.minutes == 0) 1f else (elapsed.toFloat() / slot.minutes).coerceIn(0f, 1f),
            headline = headline(moment, slot, minutesToNext),
            subline = subline(moment, slot),
            itemsInSlot = leftInSlot,
            fitsNow = fits,
            wontMakeIt = wont,
            carryOver = carryOver,
            offer = soonOffer,
            fajrTomorrow = plan.times.nextFajr,
            dayShiftLine = plan.shifts.maxByOrNull { abs(it.minutes) }
                ?.takeIf { it.minutes != 0 }
                ?.let { Copy.shiftLine(it.prayer, it.minutes, ar) },
        )
    }

    /** Something that will not fit in the minutes left gets its own way out. */
    private fun offerFor(plan: DayPlan, placed: eg.masaad.app.prayday.model.PlacedItem, slot: Slot): MoveOffer? {
        if (placed.item.done || !placed.item.movable) return null
        val target = plan.slots.dropWhile { it.kind != slot.kind }.drop(1)
            .firstOrNull { it.neededMinutes + placed.item.minutes + Slot.SLACK_MINUTES <= it.minutes }
        return MoveOffer(
            itemId = placed.item.id,
            itemTitle = placed.item.title,
            minutes = placed.item.minutes,
            from = slot.kind,
            to = target?.kind ?: SlotKind.DAWN,
            toDay = slot.start.atZone(plan.times.zone).toLocalDate().plusDays(if (target == null) 1 else 0),
            toNextDay = target == null,
            reason = if (target != null) Copy.offerToSlot(placed.item.title, target.kind)
            else Copy.offerToTomorrow(placed.item.title),
        )
    }

    fun move(plan: DayPlan, offer: MoveOffer): MoveResult {
        val moved = plan.items.map {
            if (it.id == offer.itemId) {
                if (offer.toNextDay) it.copy(preferredSlot = null) else it.copy(preferredSlot = offer.to, deadline = null)
            } else it
        }.let { all -> if (offer.toNextDay) all.filterNot { it.id == offer.itemId } else all }
        val next = Planner.plan(plan.day, plan.times, moved, plan.shifts, ar)
        val message = if (offer.toNextDay) Copy.movedToTomorrow(offer.itemTitle)
        else Copy.movedToSlot(offer.itemTitle, offer.to ?: SlotKind.DAWN)
        return MoveResult(plan = next, destination = if (offer.toNextDay) null else offer.to, nextDay = offer.toNextDay, message = message)
    }

    private fun momentFor(slot: Slot, now: Instant, elapsed: Int, minutesToNext: Int, plan: DayPlan): DayMoment = when {
        elapsed <= prayerNowMinutes -> DayMoment.PRAYER_NOW
        minutesToNext <= soonMinutes -> DayMoment.NEXT_PRAYER_SOON
        slot.kind == SlotKind.NIGHT && now.atZone(plan.times.zone).toLocalDate().isAfter(plan.day) -> DayMoment.BEFORE_FAJR
        slot.kind == SlotKind.NIGHT -> DayMoment.AFTER_ISHA
        else -> DayMoment.IN_SLOT
    }

    private fun headline(moment: DayMoment, slot: Slot, minutesToNext: Int): String = when (moment) {
        DayMoment.PRAYER_NOW -> Copy.prayerNow(slot.opensWith)
        DayMoment.NEXT_PRAYER_SOON -> Copy.prayerSoon(slot.closesWith, minutesToNext, ar)
        DayMoment.BEFORE_FAJR -> Copy.beforeFajrHeadline()
        DayMoment.AFTER_ISHA -> Copy.afterIshaHeadline()
        DayMoment.IN_SLOT -> Copy.slotHeadline(slot.kind)
    }

    private fun subline(moment: DayMoment, slot: Slot): String = when (moment) {
        DayMoment.PRAYER_NOW -> Copy.sublinePrayerNow()
        DayMoment.NEXT_PRAYER_SOON -> Copy.sublineSoon()
        DayMoment.BEFORE_FAJR -> Copy.sublineBeforeFajr()
        DayMoment.AFTER_ISHA -> Copy.sublineAfterIsha()
        DayMoment.IN_SLOT -> Copy.sublineInSlot(slot.kind)
    }

    private fun shifts(times: DayTimes, yesterday: DayTimes?): List<PrayerShift> {
        if (yesterday == null) return emptyList()
        // Compare the wall clock, not the instant: on a DST change the clock is what moves.
        return Prayer.entries.map { p ->
            val before = yesterday.at(p).atZone(times.zone).toLocalTime()
            val now = times.at(p).atZone(times.zone).toLocalTime()
            PrayerShift(p, java.time.Duration.between(before, now).toMinutes().toInt())
        }
    }

    companion object {
        const val SOON_MINUTES = 20
        const val PRAYER_NOW_MINUTES = 8
    }
}
