package eg.masaad.app.papers.extract

import eg.masaad.app.papers.model.Alternative
import eg.masaad.app.papers.model.Currency
import eg.masaad.app.papers.model.Field
import eg.masaad.app.papers.model.FieldStatus
import eg.masaad.app.papers.model.Money
import eg.masaad.app.papers.model.Thresholds
import eg.masaad.app.papers.model.Uncertainty
import eg.masaad.app.papers.text.ArabicText
import kotlin.math.abs

/**
 * Amounts out of OCR text.
 *
 * A number only counts as the paper's amount when a total word sits next to it.
 * A bare number, a subtotal, or a number whose decimal point the OCR dropped is
 * reported with its doubt attached, and is never saved without the user seeing it.
 */
object AmountReader {

    /** label to strength: 3 is the paper's own total, 1 is a weak guess. */
    private val TOTAL_LABELS: List<Pair<String, Int>> = listOf(
        "الاجمالي" to 3, "اجمالي" to 3, "الاجمالى" to 3, "الصافي" to 3, "النهائي" to 3,
        "الاجمالي بعد الضريبه" to 3, "المجموع الكلي" to 3,
        "المجموع" to 2, "مجموع" to 2, "الكل" to 2, "قيمة الفاتورة" to 2,
        "المطلوب" to 2, "المبلغ" to 2, "مطلوب سداد" to 2, "الدفع" to 1, "قيمه" to 1,
    )

    private val NOT_A_TOTAL: List<String> = listOf(
        "رقم الفاتورة", "رقم", "الضريبه", "ضريبه", "الخصم", "خصم", "الباقي",
        "المدفوع", "تليفون", "موبايل", "كمية", "سعر", "عدد", "الوقت",
    )

    private val CURRENCY_WORDS: List<Pair<String, Currency>> = listOf(
        "ج.م" to Currency.EGP, "جم" to Currency.EGP, "جنيه" to Currency.EGP,
        "جنيها" to Currency.EGP, "جنيهات" to Currency.EGP, "egp" to Currency.EGP,
        "ريال" to Currency.SAR, "دولار" to Currency.USD, "le" to Currency.EGP,
    )

    private data class NumberSite(
        val lineIndex: Int,
        val raw: String,
        val start: Int,
        val end: Int,
        val minor: Long,
        val wholeOnly: Boolean,
        val confidence: Double,
        val penalty: Uncertainty?,
        val alternative: Long?,
    )

    private data class Pairing(
        val site: NumberSite,
        val labelWeight: Int,
        val label: String,
        val hasCurrency: Boolean,
    )

    fun read(page: PageText): Field<Money> {
        val numbers = ArrayList<NumberSite>()
        page.lines.forEachIndexed { index, line ->
            Regex("""\d[\d.,٫]*\d|\d""").findAll(line.match).forEach { m ->
                val parsed = parseNumber(m.value) ?: return@forEach
                numbers += NumberSite(
                    lineIndex = index,
                    raw = m.value,
                    start = m.range.first,
                    end = m.range.last + 1,
                    minor = parsed.minor,
                    wholeOnly = parsed.wholeOnly,
                    confidence = line.spanMean(m.range.first, m.range.last + 1).toDouble(),
                    penalty = parsed.doubt,
                    alternative = parsed.alternative,
                )
            }
        }
        if (numbers.isEmpty()) return Field.missing(reason = Uncertainty.NOTHING_FOUND)

        val pairings = ArrayList<Pairing>()
        page.lines.forEachIndexed { index, line ->
            for (hit in labelHits(line.match)) {
                if (NOT_A_TOTAL.any { ArabicText.containsWord(line.match, it) }) continue
                val site = nearestNumber(numbers, page, index, hit.at, line) ?: continue
                pairings += Pairing(site, hit.weight, hit.label, hasCurrency(page.lines[site.lineIndex].match))
            }
        }

        if (pairings.isEmpty()) {
            // a number carrying a currency word but no total word next to it
            val money = numbers.firstOrNull { n -> hasCurrency(page.lines[n.lineIndex].match) }
            if (money == null) return Field.missing(reason = Uncertainty.NO_LABEL)
            val score = scoreOf(money, labelWeight = 0, hasCurrency = true, extra = listOf(Uncertainty.NO_LABEL))
            return field(money, score, listOf(Uncertainty.NO_LABEL), emptyList(), currencyOf(page, money))
        }

        val scored = pairings.map { p ->
            val extra = ArrayList<Uncertainty>()
            if (p.site.penalty != null) extra += p.site.penalty
            p to scoreOf(p.site, p.labelWeight, p.hasCurrency, extra)
        }.sortedByDescending { it.second }

        val top = scored.first()
        val topMinor = top.first.site.minor

        // two total words that agree make the value stronger; two that disagree make it doubtful
        val agreeing = scored.count { it.first.site.minor == topMinor && it.first.labelWeight >= 2 }
        val disagreeing = scored.firstOrNull { it.first.site.minor != topMinor && it.first.labelWeight >= 2 }

        val reasons = ArrayList<Uncertainty>()
        top.first.site.penalty?.let { reasons += it }
        var score = top.second
        if (agreeing >= 2) score += 0.05
        if (disagreeing != null && top.second - disagreeing.second < 0.12) {
            reasons += Uncertainty.TWO_VALUES
            score -= 0.25
        }
        if (top.first.labelWeight <= 1) reasons += Uncertainty.SUBTOTAL_ONLY
        if (top.first.site.confidence < 0.75) reasons += Uncertainty.LOW_OCR

        val alternatives = ArrayList<Alternative<Money>>()
        val currency = currencyOf(page, top.first.site)
        top.first.site.alternative?.let { alternatives += Alternative(Money(it, currency), Uncertainty.SEPARATORS_LOST) }
        disagreeing?.let { alternatives += Alternative(Money(it.first.site.minor, currency), Uncertainty.TWO_VALUES) }

        return field(top.first.site, score, reasons, alternatives, currency)
    }

    private fun field(
        site: NumberSite,
        score: Double,
        reasons: List<Uncertainty>,
        alternatives: List<Alternative<Money>>,
        currency: Currency,
    ): Field<Money> = Field(
        value = Money(site.minor, currency),
        raw = site.raw,
        status = Thresholds.statusOf(score),
        confidence = score.coerceIn(0.0, 1.0),
        reasons = reasons.distinct(),
        alternatives = alternatives.distinctBy { it.value.minor }.filter { it.value.minor != site.minor },
    )

    private fun scoreOf(site: NumberSite, labelWeight: Int, hasCurrency: Boolean, extra: List<Uncertainty>): Double {
        var score = site.confidence
        score += when {
            labelWeight >= 3 -> 0.12
            labelWeight == 2 -> 0.10
            labelWeight == 1 -> 0.04
            else -> 0.0
        }
        if (hasCurrency) score += 0.05
        if (site.confidence < 0.75) score -= 0.10
        for (e in extra) score -= weightOf(e)
        return score
    }

    private fun weightOf(e: Uncertainty): Double = when (e) {
        Uncertainty.SEPARATORS_LOST -> 0.30
        Uncertainty.TWO_VALUES -> 0.25
        Uncertainty.NO_LABEL -> 0.18
        Uncertainty.SUBTOTAL_ONLY -> 0.12
        Uncertainty.DIGITS_UNCLEAR -> 0.10
        else -> 0.0
    }

    private fun currencyOf(page: PageText, site: NumberSite): Currency {
        currencyIn(page.lines[site.lineIndex].match)?.let { return it }
        for (other in page.lines) {
            if (abs(other.centerY - page.lines[site.lineIndex].centerY) > 1.1f * other.height) continue
            currencyIn(other.match)?.let { return it }
        }
        return Currency.EGP
    }

    /** Currency words count only as whole words: "مجم" is a dose, not "جم". */
    private fun hasCurrency(match: String): Boolean = currencyIn(match) != null

    private fun currencyIn(match: String): Currency? {
        val tokens = match.split(' ')
        for ((word, currency) in CURRENCY_WORDS) {
            val hit = tokens.any { t -> t == word || (word.length >= 3 && t.contains(word)) }
            if (hit) return currency
        }
        return null
    }

    private data class LabelHit(val at: Int, val label: String, val weight: Int)

    /** Total words in a line, longest at each position, never one inside another. */
    private fun labelHits(match: String): List<LabelHit> {
        val all = ArrayList<LabelHit>()
        for ((label, weight) in TOTAL_LABELS) {
            var from = 0
            while (true) {
                val at = match.indexOf(label, from)
                if (at < 0) break
                from = at + 1
                all += LabelHit(at, label, weight)
            }
        }
        return all.filter { h ->
            all.none { o ->
                o !== h && o.at <= h.at && o.at + o.label.length >= h.at + h.label.length && o.label.length > h.label.length
            }
        }.distinctBy { it.at to it.label.length }
    }

    /**
     * The number that belongs to a label: same line first (closest on the page's
     * x axis), then a line on the same row band, which is how a receipt prints
     * "الإجمالي" and its number as two boxes.
     */
    private fun nearestNumber(numbers: List<NumberSite>, page: PageText, lineIndex: Int, labelAt: Int, line: LogicalLine): NumberSite? {
        val sameLine = numbers.filter { it.lineIndex == lineIndex }
        if (sameLine.isNotEmpty()) {
            return sameLine.minByOrNull { n ->
                val distance = if (n.end <= labelAt) labelAt - n.end else if (n.start >= labelAt) n.start - labelAt else 0
                distance
            }
        }
        val band = 1.1f * line.height
        return numbers.filter {
            val other = page.lines[it.lineIndex]
            abs(other.centerY - line.centerY) <= band && other.left < line.left
        }.minByOrNull { abs(page.lines[it.lineIndex].centerY - line.centerY) }
    }

    private data class ParsedNumber(
        val minor: Long,
        val wholeOnly: Boolean,
        val doubt: Uncertainty?,
        val alternative: Long?,
    )

    /** Minor units, whether the reading was whole pounds, the doubt, and the other reading. */
    private fun parseNumber(raw: String): ParsedNumber? {
        var s = raw.trim()
        if (s.isEmpty()) return null
        s = s.replace('٫', '.')
        if (s.contains('.')) {
            val parts = s.split('.')
            if (parts.size != 2) return null
            val whole = parts[0].filter { it.isDigit() }.toLongOrNull() ?: return null
            val fracRaw = parts[1].filter { it.isDigit() }
            if (fracRaw.isEmpty()) return ParsedNumber(whole * 100, true, Uncertainty.DIGITS_UNCLEAR, null)
            val frac = (fracRaw + "00").substring(0, 2).toLong()
            return ParsedNumber(whole * 100 + frac, false, null, null)
        }
        if (s.contains(',')) {
            val digits = s.filter { it.isDigit() }
            val whole = digits.toLongOrNull() ?: return null
            return ParsedNumber(whole * 100, true, null, null)
        }
        val digits = s.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        val value = digits.toLongOrNull() ?: return null
        if (digits.length <= 3) return ParsedNumber(value * 100, true, null, null)

        // The decimal point is gone: "30250" is either 302.50 or 30250.00. Both are
        // offered, the first one is preferred, and the value is marked as doubtful.
        val whole = digits.dropLast(2).toLongOrNull() ?: return null
        val frac = digits.takeLast(2).toLongOrNull() ?: return null
        return ParsedNumber(whole * 100 + frac, false, Uncertainty.SEPARATORS_LOST, value * 100)
    }
}
