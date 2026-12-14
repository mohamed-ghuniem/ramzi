package eg.masaad.app.prayday.engine

import eg.masaad.app.prayday.model.AgendaItem
import eg.masaad.app.prayday.model.DayPlan
import eg.masaad.app.prayday.model.MoveOffer
import eg.masaad.app.prayday.model.PlacedItem
import eg.masaad.app.prayday.model.PrayerShift
import eg.masaad.app.prayday.model.Slot
import eg.masaad.app.prayday.model.SlotKind
import eg.masaad.app.prayday.port.ArabicPort
import eg.masaad.app.prayday.port.DayTimes
import java.time.Instant
import java.time.LocalDate

/** Lands every item in a gap, then says out loud where the day does not fit. */
object Planner {

    fun plan(
        day: LocalDate,
        times: DayTimes,
        items: List<AgendaItem>,
        shifts: List<PrayerShift>,
        ar: ArabicPort,
    ): DayPlan {
        val buckets = SlotShaper.shape(times).associateBy { it.kind }.toMutableMap()
        val placedBy = buckets.keys.associateWith { mutableListOf<PlacedItem>() }.toMutableMap()
        val neededBy = buckets.keys.associateWith { 0 }.toMutableMap()

        // Pinned items land first: they are what makes a gap too short.
        val ordered = items.sortedWith(
            compareBy<AgendaItem> { if (it.preferredSlot == null) 1 else 0 }
                .thenByDescending { it.weight }
                .thenBy { it.deadline ?: Instant.MAX }
        )

        val unplaced = mutableListOf<AgendaItem>()
        for (item in ordered) {
            val target = item.preferredSlot?.let { buckets[it] } ?: autoPlace(buckets, neededBy, item)
            if (target == null) {
                unplaced += item
                continue
            }
            placedBy[target.kind]!! += PlacedItem(item, fits = true, startsAfterMinutes = neededBy[target.kind]!!)
            if (!item.done) neededBy[target.kind] = neededBy[target.kind]!! + item.minutes
        }

        val slots = buckets.values.map { bucket ->
            val placed = placedBy[bucket.kind]!!.toList()
            var cursor = 0
            val fitted = placed.map { p ->
                val fits = p.item.done || cursor + p.item.minutes <= bucket.minutes
                if (!p.item.done) cursor += p.item.minutes
                p.copy(fits = fits, startsAfterMinutes = p.startsAfterMinutes)
            }
            bucket.copy(items = fitted, neededMinutes = neededBy[bucket.kind]!!)
        }

        return DayPlan(
            day = day,
            times = times,
            items = items,
            slots = slots,
            unplaced = unplaced,
            offers = offersFor(slots, times, ar),
            shifts = shifts,
        )
    }

    private fun autoPlace(
        buckets: Map<SlotKind, Slot>,
        neededBy: Map<SlotKind, Int>,
        item: AgendaItem,
    ): Slot? = SlotKind.entries
        .mapNotNull { buckets[it] }
        .firstOrNull { slot ->
            val needed = neededBy[slot.kind] ?: 0
            val withinDeadline = item.deadline?.let { !slot.end.isAfter(it) } ?: true
            withinDeadline && needed + item.minutes + Slot.SLACK_MINUTES <= slot.minutes
        }

    /** One offer per item that would relieve an overfull gap, capped at two per gap. */
    private fun offersFor(slots: List<Slot>, times: DayTimes, ar: ArabicPort): List<MoveOffer> {
        val offers = mutableListOf<MoveOffer>()
        val projected = slots.associate { it.kind to it.neededMinutes }.toMutableMap()
        for (slot in slots) {
            if (!slot.isShort) continue
            var overflow = slot.neededMinutes + Slot.SLACK_MINUTES - slot.minutes
            val candidates = slot.items
                .filter { !it.item.done && it.item.movable }
                .sortedWith(compareBy<PlacedItem> { it.item.weight }.thenByDescending { it.item.minutes })
            var made = 0
            for (candidate in candidates) {
                if (overflow <= 0 || made >= 2) break
                val later = slots.dropWhile { it.kind != slot.kind }.drop(1)
                    .firstOrNull { projected[it.kind]!! + candidate.item.minutes + Slot.SLACK_MINUTES <= it.minutes }
                val reason = if (later != null) {
                    Copy.offerToSlot(candidate.item.title, later.kind)
                } else {
                    Copy.offerToTomorrow(candidate.item.title)
                }
                offers += MoveOffer(
                    itemId = candidate.item.id,
                    itemTitle = candidate.item.title,
                    minutes = candidate.item.minutes,
                    from = slot.kind,
                    to = later?.kind ?: SlotKind.DAWN,
                    toDay = slot.start.atZone(times.zone).toLocalDate().plusDays(if (later == null) 1 else 0),
                    toNextDay = later == null,
                    reason = reason,
                )
                if (later != null) projected[later.kind] = projected[later.kind]!! + candidate.item.minutes
                overflow -= candidate.item.minutes
                made++
            }
        }
        return offers
    }
}
