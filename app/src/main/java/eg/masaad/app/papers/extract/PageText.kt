package eg.masaad.app.papers.extract

import eg.masaad.app.papers.ocr.OcrPage
import eg.masaad.app.papers.ocr.TextOrder
import eg.masaad.app.papers.text.ArabicText
import eg.masaad.app.papers.text.LogicalText

/**
 * The page as a human reads it: every line in logical order with the confidence
 * of every character still attached, plus the geometry needed to tie a number to
 * the label printed next to it.
 */
class PageText(val page: OcrPage, val lines: List<LogicalLine>) {

    val text: String get() = lines.joinToString("\n") { it.text }

    companion object {
        fun of(page: OcrPage): PageText = PageText(page, page.lines.map { logical(it, page.order) })

        private fun logical(line: eg.masaad.app.papers.ocr.OcrLine, order: TextOrder): LogicalLine {
            val raw = if (line.chars.size == line.text.length) {
                line.chars.map { it.confidence }
            } else {
                List(line.text.length) { line.confidence }
            }
            val logical: LogicalText = when (order) {
                TextOrder.VISUAL -> ArabicText.toLogical(line.text, raw)
                TextOrder.LOGICAL -> LogicalText(line.text, raw)
            }
            return LogicalLine(line, logical.text, logical.confidences)
        }
    }
}

data class LogicalLine(
    val source: eg.masaad.app.papers.ocr.OcrLine,
    val text: String,
    val confidences: List<Float>,
) {
    val match: String by lazy { ArabicText.normalizeForMatch(text) }
    val confidence: Float
        get() = if (confidences.isEmpty()) source.confidence else confidences.average().toFloat()
    val centerY: Float get() = source.centerY
    val height: Float get() = source.height
    val left: Float get() = source.left
    val right: Float get() = source.right

    /** The weakest character in the span: one bad character is a warning sign. */
    fun spanConfidence(start: Int, end: Int): Float {
        if (confidences.isEmpty()) return source.confidence
        val from = start.coerceIn(0, confidences.size - 1)
        val to = end.coerceIn(from + 1, confidences.size)
        var min = 1f
        for (i in from until to) if (confidences[i] < min) min = confidences[i]
        return min
    }

    /** The average character confidence in the span: the honest base score. */
    fun spanMean(start: Int, end: Int): Float {
        if (confidences.isEmpty()) return source.confidence
        val from = start.coerceIn(0, confidences.size - 1)
        val to = end.coerceIn(from + 1, confidences.size)
        var sum = 0f
        for (i in from until to) sum += confidences[i]
        return sum / (to - from)
    }

    /** A number token with its span in this line. */
    data class NumberToken(val text: String, val start: Int, val end: Int, val confidence: Float)
}
