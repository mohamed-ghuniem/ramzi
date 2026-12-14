package eg.masaad.app.papers.search

import eg.masaad.app.papers.store.PaperEntity
import eg.masaad.app.papers.text.ArabicText

data class PaperHit(
    val paper: PaperEntity,
    val score: Double,
    /** The line the query hit, so the result shows why it matched. */
    val snippet: String,
)

/**
 * Private search over the filed papers: the same Arabic-aware matching the rest
 * of the app uses (diacritics, alef forms and taa marbuta are ignored, digits are
 * Latin, short prefixes and one-letter typos are allowed).
 *
 * Everything here reads only the local table. Nothing leaves the device, and the
 * app's lock decides whether this source is offered at all.
 */
object PaperSearch {

    private val MONTH_NAMES = listOf(
        "يناير", "فبراير", "مارس", "ابريل", "مايو", "يونيو", "يوليو",
        "اغسطس", "سبتمبر", "اكتوبر", "نوفمبر", "ديسمبر",
    )

    fun indexOf(paper: PaperEntity): String {
        val sb = StringBuilder()
        sb.append(paper.title).append(' ')
        sb.append(paper.kind).append(' ')
        sb.append(paper.folder).append(' ')
        paper.amountMinor?.let { sb.append(moneyText(it)).append(' ') }
        paper.issuedOn?.let { sb.append(dateText(it)).append(' ') }
        paper.dueOn?.let { sb.append(dateText(it)).append(' ') }
        sb.append(paper.tags).append(' ')
        sb.append(paper.bodyText)
        return ArabicText.normalizeForMatch(sb.toString())
    }

    private fun moneyText(minor: Long): String {
        val whole = minor / 100
        val frac = (minor % 100).toString().padStart(2, '0')
        return if (frac == "00") "$whole" else "$whole.$frac"
    }

    private fun dateText(iso: String): String {
        val parts = iso.split('-')
        if (parts.size != 3) return iso
        val month = parts[1].toIntOrNull() ?: return iso
        val name = MONTH_NAMES.getOrNull(month - 1) ?: return iso
        return "${parts[2].toIntOrNull() ?: parts[2]} $name ${parts[0]}"
    }

    fun rank(papers: List<PaperEntity>, query: String, limit: Int = 20): List<PaperHit> {
        val q = ArabicText.normalizeForMatch(query).trim()
        if (q.isEmpty()) return emptyList()
        val qTokens = ArabicText.tokens(q).filter { it.length >= 2 || it.all { c -> c.isDigit() } }
        if (qTokens.isEmpty()) return emptyList()

        val hits = ArrayList<PaperHit>()
        for (paper in papers) {
            val title = ArabicText.normalizeForMatch(paper.title)
            val meta = ArabicText.normalizeForMatch("${paper.kind} ${paper.folder} ${paper.tags}")
            val body = ArabicText.normalizeForMatch(
                listOfNotNull(
                    paper.bodyText,
                    paper.amountMinor?.let { moneyText(it) },
                    paper.issuedOn?.let { dateText(it) },
                    paper.dueOn?.let { dateText(it) },
                ).joinToString(" ")
            )

            var total = 0.0
            var matchedAll = true
            for (token in qTokens) {
                val inTitle = strength(title, token) * 3.0
                val inMeta = strength(meta, token) * 2.0
                val inBody = strength(body, token) * 1.0
                val best = maxOf(inTitle, inMeta, inBody)
                if (best <= 0.0) { matchedAll = false; break }
                total += best
            }
            if (!matchedAll) continue

            val snippet = snippetFor(paper, qTokens)
            hits += PaperHit(paper, total, snippet)
        }
        return hits.sortedWith(compareByDescending<PaperHit> { it.score }.thenByDescending { it.paper.capturedAt })
            .take(limit)
    }

    private fun strength(haystack: String, token: String): Double {
        if (haystack.isEmpty()) return 0.0
        val needle = ArabicText.withoutArticle(token)
        var best = 0.0
        for (raw in ArabicText.tokens(haystack)) {
            val word = ArabicText.withoutArticle(raw)
            if (word == needle) return 1.0
            if (word.startsWith(needle)) best = maxOf(best, 0.85)
            else if (ArabicText.softPrefix(word, needle)) best = maxOf(best, 0.55)
            if (best >= 0.85) return best
        }
        return best
    }

    private fun snippetFor(paper: PaperEntity, tokens: List<String>): String {
        val title = ArabicText.normalizeForMatch(paper.title)
        val lines = paper.bodyText.split('\n')
        // the title is already on the row, so show the line underneath that matched
        for (line in lines) {
            val norm = ArabicText.normalizeForMatch(line)
            if (norm == title) continue
            if (tokens.any { norm.contains(it) }) return line.trim()
        }
        return lines.firstOrNull { it.isNotBlank() }?.trim() ?: paper.title
    }
}
