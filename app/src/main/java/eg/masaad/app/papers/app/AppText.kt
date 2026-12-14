package eg.masaad.app.papers.app

import eg.masaad.app.papers.model.Currency
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * The app's one formatter, injected.
 *
 * The module never formats a digit itself: text that came from outside (an OCR
 * read, a typed field) goes through [outgoing] before it is stored or shown, and
 * every number the module prints goes through [digits]. The app passes
 * `Numerals.outgoing` and `Arabic.digits` here.
 */
interface AppText {
    fun outgoing(text: String): String
    fun digits(text: String): String
    fun date(day: LocalDate): String
    fun money(minor: Long, currency: Currency): String
    fun clock(time: LocalTime): String
}

/**
 * The app's one answer to where we are in the day: `prayer/PrayerSense`.
 *
 * The module needs exactly two facts and computes nothing about prayer:
 *  - [today]: which day it is, as the app reckons it, so nothing here calls
 *    LocalDate.now() behind PrayerSense's back;
 *  - [anchorLabel]: the prayer-shaped label for a moment (for example "بعد المغرب"),
 *    passed through untouched for display next to a due paper.
 */
interface PrayerSenseFacts {
    fun today(): LocalDate
    fun anchorLabel(at: Instant): String
}
