package eg.masaad.app.papers.text

/**
 * Arabic text handling for OCR output.
 *
 * PP-OCRv5 returns a line in visual order: the Arabic letters come out reversed,
 * while digit runs keep their own order. [toLogical] turns that back into text a
 * human reads, keeping the per-character confidences aligned with the characters
 * so a token can be scored on the confidence of its own digits.
 */
object ArabicText {

    private const val TATWEEL = '\u0640'

    fun isArabicLetter(c: Char): Boolean =
        (c in '\u0621'..'\u063A') || (c in '\u0641'..'\u064A') ||
            (c in '\u0671'..'\u06D3') || (c in '\u06FA'..'\u06FF')

    fun isDiacritic(c: Char): Boolean =
        (c in '\u064B'..'\u065F') || c == '\u0670' || (c in '\u06D6'..'\u06ED')

    fun isLatinDigit(c: Char): Boolean = c in '0'..'9'

    fun isArabicDigit(c: Char): Boolean = (c in '\u0660'..'\u0669') || (c in '\u06F0'..'\u06F9')

    fun toLatinDigit(c: Char): Char = when {
        c in '\u0660'..'\u0669' -> ('0' + (c - '\u0660'))
        c in '\u06F0'..'\u06F9' -> ('0' + (c - '\u06F0'))
        else -> c
    }

    /** Digits to Latin, everything else untouched. Same length. */
    fun digitsToLatin(s: String): String = buildString(s.length) {
        for (c in s) append(toLatinDigit(c))
    }

    /** All digits to Arabic-Indic. Only used by tests and by callers that want it. */
    fun digitsToArabic(s: String): String = buildString(s.length) {
        for (c in s) append(if (c in '0'..'9') ('\u0660' + (c - '0')) else c)
    }

    /**
     * One-to-one normalisation for matching: same length as the input so regex
     * match offsets still line up with the confidence array.
     */
    fun normalizeForMatch(s: String): String = buildString(s.length) {
        for (raw in s) {
            val c = toLatinDigit(raw)
            val out = when {
                isDiacritic(c) -> ' '
                c == TATWEEL -> ' '
                c == '\u0623' || c == '\u0625' || c == '\u0622' || c == '\u0671' -> '\u0627'
                c == '\u0649' -> '\u064A'
                c == '\u0629' -> '\u0647'
                c == '\u0624' -> '\u0648'
                c == '\u0626' -> '\u064A'
                c == '\u066B' || c == '\u066C' -> ' '
                else -> c
            }
            append(if (out.isUpperCase()) out.lowercaseChar() else out)
        }
    }

    /**
     * Visual order to logical order.
     *
     * The whole string is reversed (that fixes the Arabic letters and the word
     * order), then every run of non-Arabic, non-space characters is reversed back
     * (that fixes digits, Latin words and the punctuation between them, which the
     * engine already emitted in reading order).
     */
    fun toLogical(visual: String, confidences: List<Float>): LogicalText {
        val n = visual.length
        if (n == 0) return LogicalText("", emptyList())
        val idx = ArrayList<Int>(n)
        for (i in n - 1 downTo 0) idx.add(i)

        var i = 0
        while (i < n) {
            if (isLtrChar(visual[idx[i]])) {
                var j = i
                while (j < n && isLtrChar(visual[idx[j]])) j++
                if (j - i > 1) {
                    val slice = idx.subList(i, j).toList()
                    for (k in slice.indices) idx[i + k] = slice[slice.size - 1 - k]
                }
                i = j
            } else {
                i++
            }
        }

        val text = buildString(n) { for (k in idx) append(visual[k]) }
        val conf = if (confidences.size == n) idx.map { confidences[it] } else List(n) { 1f }
        return LogicalText(text, conf)
    }

    private fun isLtrChar(c: Char): Boolean = !isArabicLetter(c) && c != ' ' && !isDiacritic(c)

    /** Words of a normalised string, in order. */
    fun tokens(s: String): List<String> =
        s.split(' ', '\n', '\t', '\u00A0', '،', ':', '(', ')', '/', '\\', '-', '|')
            .map { it.trim() }
            .filter { it.isNotEmpty() }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + cost)
            }
            val swap = prev; prev = cur; cur = swap
        }
        return prev[b.length]
    }

    /**
     * True when [word] appears in [hay] as a word of its own, allowing the
     * definite article in front of it ("تاريخ" matches "التاريخ" but not
     * "تاريخية", and "امس" does not match inside "فيتامسين").
     */
    fun containsWord(hay: String, word: String): Boolean {
        if (word.isEmpty()) return false
        var from = 0
        while (true) {
            val at = hay.indexOf(word, from)
            if (at < 0) return false
            from = at + 1
            val before = when {
                at == 0 -> true
                !hay[at - 1].isLetter() -> true
                at >= 2 && hay.startsWith("ال", at - 2) && (at == 2 || !hay[at - 3].isLetter()) -> true
                else -> false
            }
            val afterIdx = at + word.length
            val after = afterIdx >= hay.length || !hay[afterIdx].isLetter()
            if (before && after) return true
        }
    }

    /** The word without a leading definite article, so "كهربا" finds "الكهرباء". */
    fun withoutArticle(word: String): String =
        if (word.length > 3 && word.startsWith("ال")) word.substring(2) else word

    /** True when [query] looks like the start of [word], allowing one typo on longer words. */
    fun softPrefix(word: String, query: String): Boolean {
        if (query.isEmpty()) return false
        if (word.startsWith(query)) return true
        if (query.length >= 4 && word.length >= query.length) {
            return levenshtein(word.substring(0, query.length), query) <= 1
        }
        if (query.length >= 7) return levenshtein(word, query) <= 2
        return false
    }
}

data class LogicalText(val text: String, val confidences: List<Float>) {
    val confidence: Float
        get() = if (confidences.isEmpty()) 0f else confidences.average().toFloat()

    fun spanConfidence(start: Int, end: Int): Float {
        if (confidences.isEmpty()) return 0f
        val from = start.coerceIn(0, confidences.size - 1)
        val to = end.coerceIn(from + 1, confidences.size)
        var min = 1f
        for (i in from until to) if (confidences[i] < min) min = confidences[i]
        return min
    }
}
