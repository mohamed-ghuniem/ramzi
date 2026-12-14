package eg.masaad.app.papers.ocr

import eg.masaad.app.papers.text.MiniJson

/**
 * Reads the OCR page object the app's PP-OCRv5 binding writes (and that the
 * harness replays from a real on-device run). Keeping this in the module means a
 * recorded page can be re-run through the whole pipeline in a unit test.
 */
object OcrPageJson {

    fun decode(json: String): OcrPage {
        val root = MiniJson.obj(MiniJson.parse(json))
        val image = MiniJson.obj(root["image"])
        val lines = MiniJson.arr(root["lines"]).map { raw ->
            val line = MiniJson.obj(raw)
            val box = MiniJson.arr(line["box"]).map { p ->
                val xy = MiniJson.arr(p)
                OcrPoint(
                    x = (MiniJson.num(xy.getOrNull(0)) ?: 0.0).toFloat(),
                    y = (MiniJson.num(xy.getOrNull(1)) ?: 0.0).toFloat(),
                )
            }
            val chars = MiniJson.arr(line["chars"]).map { c ->
                val ch = MiniJson.obj(c)
                OcrChar(
                    ch = MiniJson.str(ch["c"]) ?: "",
                    confidence = (MiniJson.num(ch["p"]) ?: 0.0).toFloat(),
                )
            }
            OcrLine(
                text = MiniJson.str(line["text"]) ?: "",
                confidence = (MiniJson.num(line["score"]) ?: 0.0).toFloat(),
                box = box,
                chars = chars,
            )
        }
        val order = when (MiniJson.str(root["order"])) {
            "logical" -> TextOrder.LOGICAL
            else -> TextOrder.VISUAL
        }
        return OcrPage(
            engine = MiniJson.str(root["engine"]) ?: "unknown",
            width = MiniJson.int(image["width"]) ?: 0,
            height = MiniJson.int(image["height"]) ?: 0,
            lines = lines,
            order = order,
        )
    }
}
