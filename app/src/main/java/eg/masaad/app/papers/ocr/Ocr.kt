package eg.masaad.app.papers.ocr

/**
 * What the settled OCR engine (PP-OCRv5, on device) hands over: line text, the
 * line's own score, its box in image pixels, and the score of every character.
 *
 * The paper-capture module owns everything after this point and nothing before it.
 */
enum class TextOrder {
    /** Arabic letters come out reversed, digit runs in reading order (PP-OCRv5). */
    VISUAL,

    /** Already reading order. */
    LOGICAL,
}

data class OcrChar(val ch: String, val confidence: Float)

data class OcrPoint(val x: Float, val y: Float)

data class OcrLine(
    val text: String,
    val confidence: Float,
    val box: List<OcrPoint>,
    val chars: List<OcrChar> = emptyList(),
) {
    val top: Float get() = box.minOfOrNull { it.y } ?: 0f
    val bottom: Float get() = box.maxOfOrNull { it.y } ?: 0f
    val left: Float get() = box.minOfOrNull { it.x } ?: 0f
    val right: Float get() = box.maxOfOrNull { it.x } ?: 0f
    val centerY: Float get() = (top + bottom) / 2f
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
}

data class OcrPage(
    val engine: String,
    val width: Int,
    val height: Int,
    val lines: List<OcrLine>,
    val order: TextOrder = TextOrder.VISUAL,
) {
    val meanConfidence: Float
        get() = if (lines.isEmpty()) 0f else lines.map { it.confidence }.average().toFloat()
}

/** The photo itself. Kept as bytes so the module never touches Android types. */
class PaperImage(
    val bytes: ByteArray,
    val mimeType: String,
    val width: Int,
    val height: Int,
)

/**
 * The OCR binding the app supplies. On device this is the PP-OCRv5 ONNX session
 * (mobile det 4.77 MB + arabic mobile rec 7.99 MB) that already exists in the app.
 * The module never loads a model itself.
 */
fun interface PaperOcrEngine {
    suspend fun read(image: PaperImage): OcrPage
}
