package eg.masaad.app.papers.extract

import eg.masaad.app.papers.model.Alternative
import eg.masaad.app.papers.model.Field
import eg.masaad.app.papers.model.FieldStatus
import eg.masaad.app.papers.model.Thresholds
import eg.masaad.app.papers.model.Uncertainty
import eg.masaad.app.papers.text.ArabicText
import java.time.LocalDate
import kotlin.math.abs

/**
 * Dates out of OCR text, in Egyptian usage: day before month, Gregorian unless the
 * paper says otherwise.
 *
 * The rule this file exists for: a date that is not certain is not written down.
 * Every doubt adds a named reason and lowers the score; anything under
 * [Thresholds.CERTAIN] reaches the confirm screen marked, and anything under
 * [Thresholds.UNCERTAIN] is reported as nothing found rather than guessed.
 */
object DateReader {

    private val MONTHS: Map<String, Int> = linkedMapOf(
        "يناير" to 1, "فبراير" to 2, "مارس" to 3, "ابريل" to 4,
        "مايو" to 5, "يونيو" to 6, "يونيه" to 6, "يوليو" to 7, "يوليه" to 7,
        "اغسطس" to 8, "سبتمبر" to 9, "اكتوبر" to 10,
        "نوفمبر" to 11, "ديسمبر" to 12,
    )

    private val HIJRI_MONTHS: Set<String> = setOf(
        "محرم", "صفر", "ربيع", "جمادي", "جمادى", "رجب", "شعبان", "رمضان",
        "شوال", "ذو القعده", "ذو الحجه",
    )

    private val DATE_LABELS = listOf("تاريخ", "بتاريخ")
    private val DUE_LABELS = listOf(
        "اخر ميعاد", "اخر معاد", "اخر يوم", "للتسليم", "التسليم", "تنتهي", "ينتهي",
        "صلاحيه", "الاستحقاق", "مستحق", "السداد", "للسداد", "دفع قبل",
    )

    private val RELATIVE: List<Pair<String, Int>> = listOf(
        "النهارده" to 0, "النهاردة" to 0, "اليوم" to 0,
        "بكره" to 1, "بكرة" to 1, "غدا" to 1,
        "امس" to -1, "أمس" to -1,
    )

    private enum class Role { ISSUE, DUE }

    data class DateReading(val issue: Field<LocalDate>, val due: Field<LocalDate>)

    fun read(page: PageText, today: LocalDate): DateReading {
        val candidates = page.lines.flatMapIndexed { index, line -> fromLine(page, index, line, today) }
        return DateReading(
            best(candidates.filter { it.role == Role.ISSUE }),
            best(candidates.filter { it.role == Role.DUE }),
        )
    }

    // ---------------------------------------------------------------- reading

    private data class Candidate(
        val role: Role,
        val date: LocalDate?,
        val raw: String,
        val score: Double,
        val reasons: List<Uncertainty>,
        val alternatives: List<Alternative<LocalDate>>,
    )

    private fun fromLine(page: PageText, index: Int, line: LogicalLine, today: LocalDate): List<Candidate> {
        val match = line.match
        if (match.isBlank()) return emptyList()
        val out = ArrayList<Candidate>()
        val (role, labeled) = roleOf(page, index, line)

        fun scoreOf(start: Int, end: Int, extra: List<Uncertainty>): Pair<Double, List<Uncertainty>> {
            val ocr = line.spanMean(start, end).toDouble()
            var score = ocr
            val reasons = ArrayList<Uncertainty>()
            if (labeled) {
                score += if (role == Role.DUE) 0.14 else 0.10
            } else {
                score -= 0.10
                reasons += Uncertainty.NO_LABEL
            }
            if (ocr < 0.75 || line.spanConfidence(start, end) < 0.55f) {
                score -= 0.10
                reasons += Uncertainty.LOW_OCR
            }
            for (e in extra) {
                score -= weightOf(e)
                reasons += e
            }
            return score to reasons
        }

        fun add(role: Role, date: LocalDate?, raw: String, span: IntRange, extra: List<Uncertainty>, alts: List<Alternative<LocalDate>>) {
            val (score, reasons) = scoreOf(span.first, span.last + 1, extra)
            out += Candidate(role, date, raw, score, reasons, alts)
        }

        // 1. numbers with separators: 12/03/2026, 12-3-2026, 2026.03.12
        Regex("""(\d{1,4})\s*[/\-.،]\s*(\d{1,2})\s*[/\-.،]\s*(\d{1,4})""").findAll(match).forEach { m ->
            val a = m.groupValues[1]
            val b = m.groupValues[2]
            val c = m.groupValues[3]
            val extra = ArrayList<Uncertainty>()
            var day: Int
            var month: Int
            var year: Int?
            if (a.length == 4) {
                year = a.toInt(); month = b.toInt(); day = c.toInt()
            } else {
                day = a.toInt(); month = b.toInt()
                if (month > 12 && day <= 12) {
                    val t = day; day = month; month = t
                    extra += Uncertainty.DAY_MONTH_ORDER
                } else if (day <= 12 && month <= 12) {
                    extra += Uncertainty.DAY_MONTH_ORDER
                }
                year = resolveYear(c, today, extra)
            }
            val date = build(year, month, day, extra)
            val alts = if (a.length != 4 && day in 1..12 && month in 1..12 && year != null) {
                listOfNotNull(build(year, day, month, ArrayList()))
                    .filter { it != date }
                    .map { Alternative(it, Uncertainty.DAY_MONTH_ORDER) }
            } else {
                emptyList()
            }
            add(role, date, m.value, m.range, extra, alts)
        }

        // 2. month names: 12 مارس 2026, مارس 2026
        for ((name, month) in MONTHS) {
            var from = 0
            while (true) {
                val at = match.indexOf(name, from)
                if (at < 0) break
                from = at + name.length
                if (at > 0 && match[at - 1].isLetter()) continue
                val after = at + name.length
                if (after < match.length && match[after].isLetter()) continue

                val extra = ArrayList<Uncertainty>()
                val before = digitsEndingAt(match, at)
                val afterNum = digitsStartingAt(match, after)
                val day = before?.toIntOrNull()
                var year: Int? = null
                if (afterNum != null) year = resolveYear(afterNum, today, extra) else extra += Uncertainty.PARTIAL_DATE
                val start = before?.let { at - it.length } ?: at
                val end = afterNum?.let { after + it.length } ?: after
                val date = if (day != null && day in 1..31) build(year, month, day, extra) else {
                    extra += Uncertainty.PARTIAL_DATE
                    null
                }
                add(role, date, match.substring(start, end).trim(), start until end, extra, emptyList())
            }
        }

        // 3. a run of eight digits with the separators lost
        Regex("""(?<!\d)(\d{8})(?!\d)""").findAll(match).forEach { m ->
            val digits = m.groupValues[1]
            val extra = arrayListOf(Uncertainty.SEPARATORS_LOST, Uncertainty.DAY_MONTH_ORDER)
            val dmy = build(digits.substring(4).toInt(), digits.substring(2, 4).toInt(), digits.substring(0, 2).toInt(), ArrayList())
            val swapped = build(digits.substring(4).toInt(), digits.substring(0, 2).toInt(), digits.substring(2, 4).toInt(), ArrayList())
            val ymd = build(digits.substring(0, 4).toInt(), digits.substring(4, 6).toInt(), digits.substring(6).toInt(), ArrayList())
            val date = dmy ?: ymd
            val alts = listOfNotNull(dmy, swapped, ymd).distinct()
                .filter { it != date }
                .map { Alternative(it, Uncertainty.SEPARATORS_LOST) }
            add(role, date, digits, m.range, extra, alts)
        }

        // 4. a Hijri date: recognised, never converted on its own
        for (name in HIJRI_MONTHS) {
            if (!ArabicText.containsWord(match, name)) continue
            val at = match.indexOf(name)
            val yearText = digitsStartingAt(match, at + name.length)
            val hijriYear = yearText?.toIntOrNull()
            if (hijriYear != null && hijriYear in 1300..1500) {
                val extra = listOf(Uncertainty.HIJRI_CALENDAR)
                add(role, null, match.substring(at, at + name.length + yearText.length), at until (at + name.length + yearText.length), extra, emptyList())
            }
        }

        // 5. relative words, as whole words only
        for ((word, delta) in RELATIVE) {
            if (!ArabicText.containsWord(match, ArabicText.normalizeForMatch(word))) continue
            val at = match.indexOf(ArabicText.normalizeForMatch(word))
            val extra = listOf(Uncertainty.RELATIVE_WORD)
            add(role, today.plusDays(delta.toLong()), word, at until (at + word.length), extra, emptyList())
        }

        return out
    }

    private fun roleOf(page: PageText, index: Int, line: LogicalLine): Pair<Role, Boolean> {
        val same = line.match
        if (DUE_LABELS.any { ArabicText.containsWord(same, it) }) return Role.DUE to true
        if (DATE_LABELS.any { ArabicText.containsWord(same, it) }) return Role.ISSUE to true
        for ((i, other) in page.lines.withIndex()) {
            if (i == index) continue
            if (abs(other.centerY - line.centerY) > 1.25f * line.height) continue
            val m = other.match
            if (DUE_LABELS.any { ArabicText.containsWord(m, it) }) return Role.DUE to true
            if (DATE_LABELS.any { ArabicText.containsWord(m, it) }) return Role.ISSUE to true
        }
        return Role.ISSUE to false
    }

    // ---------------------------------------------------------------- scoring

    private fun best(candidates: List<Candidate>): Field<LocalDate> {
        if (candidates.isEmpty()) return Field.missing()
        val ranked = candidates.sortedByDescending { it.score }
        val top = ranked.first()
        val runnerUp = ranked.drop(1).firstOrNull { it.date != null && it.date != top.date }
        val competing = runnerUp != null && top.score - runnerUp.score < 0.10

        val reasons = top.reasons.toMutableList()
        if (competing) reasons += Uncertainty.TWO_VALUES

        val alternatives = buildList {
            addAll(top.alternatives)
            if (runnerUp?.date != null) add(Alternative(runnerUp.date, Uncertainty.TWO_VALUES))
        }.distinctBy { it.value }.filter { it.value != top.date }

        var score = top.score
        if (competing) score -= weightOf(Uncertainty.TWO_VALUES)

        val status = if (top.date == null) FieldStatus.MISSING else Thresholds.statusOf(score)
        return Field(
            value = top.date,
            raw = top.raw,
            status = status,
            confidence = score.coerceIn(0.0, 1.0),
            reasons = reasons.distinct(),
            alternatives = alternatives,
        )
    }

    private fun weightOf(e: Uncertainty): Double = when (e) {
        Uncertainty.LOW_OCR -> 0.0
        Uncertainty.DIGITS_UNCLEAR -> 0.08
        Uncertainty.SEPARATORS_LOST -> 0.15
        Uncertainty.SHORT_YEAR -> 0.22
        Uncertainty.DAY_MONTH_ORDER -> 0.08
        Uncertainty.HIJRI_CALENDAR -> 0.45
        Uncertainty.PARTIAL_DATE -> 0.35
        Uncertainty.RELATIVE_WORD -> 0.10
        Uncertainty.TWO_VALUES -> 0.25
        Uncertainty.NO_LABEL -> 0.0
        Uncertainty.SUBTOTAL_ONLY -> 0.12
        Uncertainty.IMPOSSIBLE -> 1.0
        Uncertainty.UNKNOWN_KIND -> 0.15
        Uncertainty.NOTHING_FOUND -> 0.0
    }

    // ---------------------------------------------------------------- helpers

    private fun resolveYear(text: String?, today: LocalDate, extra: MutableList<Uncertainty>): Int? {
        if (text == null) {
            extra += Uncertainty.PARTIAL_DATE
            return null
        }
        return when (text.length) {
            4 -> text.toInt()
            3 -> if (text == today.year.toString().take(3)) {
                extra += Uncertainty.SHORT_YEAR
                today.year
            } else {
                extra += Uncertainty.IMPOSSIBLE
                null
            }
            2 -> {
                extra += Uncertainty.SHORT_YEAR
                val n = text.toInt()
                if (n > 60) 1900 + n else 2000 + n
            }
            else -> {
                extra += Uncertainty.IMPOSSIBLE
                null
            }
        }
    }

    private fun build(year: Int?, month: Int, day: Int, extra: MutableList<Uncertainty>): LocalDate? {
        if (year == null) return null
        if (month !in 1..12 || day !in 1..31 || year !in 1990..2100) {
            extra += Uncertainty.IMPOSSIBLE
            return null
        }
        return try {
            LocalDate.of(year, month, day)
        } catch (e: java.time.DateTimeException) {
            extra += Uncertainty.IMPOSSIBLE
            null
        }
    }

    private fun digitsEndingAt(s: String, at: Int): String? {
        var i = at - 1
        while (i >= 0 && s[i] == ' ') i--
        val end = i + 1
        while (i >= 0 && s[i].isDigit()) i--
        val start = i + 1
        return if (end > start) s.substring(start, end) else null
    }

    private fun digitsStartingAt(s: String, at: Int): String? {
        var i = at
        while (i < s.length && (s[i] == ' ' || s[i] == ',')) i++
        val start = i
        while (i < s.length && s[i].isDigit()) i++
        return if (i > start) s.substring(start, i) else null
    }
}
