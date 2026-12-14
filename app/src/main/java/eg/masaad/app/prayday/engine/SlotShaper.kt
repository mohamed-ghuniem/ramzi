package eg.masaad.app.prayday.engine

import eg.masaad.app.prayday.model.Slot
import eg.masaad.app.prayday.model.SlotKind
import eg.masaad.app.prayday.port.DayTimes
import eg.masaad.app.prayday.port.Prayer
import java.time.Duration

/** Turns six prayer events into the six gaps a day is actually made of. */
object SlotShaper {

    private val shape = listOf(
        Triple(SlotKind.DAWN, Prayer.FAJR, Prayer.SUNRISE),
        Triple(SlotKind.MORNING, Prayer.SUNRISE, Prayer.DHUHR),
        Triple(SlotKind.MIDDAY, Prayer.DHUHR, Prayer.ASR),
        Triple(SlotKind.AFTERNOON, Prayer.ASR, Prayer.MAGHRIB),
        Triple(SlotKind.EVENING, Prayer.MAGHRIB, Prayer.ISHA),
        Triple(SlotKind.NIGHT, Prayer.ISHA, Prayer.FAJR),
    )

    fun shape(times: DayTimes): List<Slot> = shape.map { (kind, opens, closes) ->
        val start = times.at(opens)
        val end = if (kind == SlotKind.NIGHT) times.nextFajr else times.at(closes)
        Slot(
            kind = kind,
            start = start,
            end = end,
            minutes = minutesBetween(start, end),
            opensWith = opens,
            closesWith = closes,
            items = emptyList(),
            neededMinutes = 0,
        )
    }

    fun minutesBetween(from: java.time.Instant, to: java.time.Instant): Int =
        Duration.between(from, to).toMinutes().toInt().coerceAtLeast(0)
}
