package eg.masaad.app.ui

import android.graphics.Bitmap

/**
 * بلور صندوقي بسيط على صورة صغيرة (مقياس ربع): بيتحسب مرة واحدة عند بداية السحب،
 * فمابيكلّفش ولا فريم، وشغال على كل نسخة أندرويد من غير RenderEffect.
 */
object BoxBlur {

    fun blur(src: Bitmap, radius: Int = 6, passes: Int = 3): Bitmap {
        val w = src.width
        val h = src.height
        if (w < 2 || h < 2) return src
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(passes) {
            horizontal(pixels, tmp, w, h, radius)
            vertical(tmp, pixels, w, h, radius)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun horizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (y in 0 until h) {
            var sumR = 0; var sumG = 0; var sumB = 0
            val row = y * w
            for (i in -r..r) {
                val c = src[row + i.coerceIn(0, w - 1)]
                sumR += (c shr 16) and 0xFF; sumG += (c shr 8) and 0xFF; sumB += c and 0xFF
            }
            for (x in 0 until w) {
                dst[row + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                val outIdx = (x - r).coerceIn(0, w - 1)
                val inIdx = (x + r + 1).coerceIn(0, w - 1)
                val co = src[row + outIdx]
                val ci = src[row + inIdx]
                sumR += ((ci shr 16) and 0xFF) - ((co shr 16) and 0xFF)
                sumG += ((ci shr 8) and 0xFF) - ((co shr 8) and 0xFF)
                sumB += (ci and 0xFF) - (co and 0xFF)
            }
        }
    }

    private fun vertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val div = r * 2 + 1
        for (x in 0 until w) {
            var sumR = 0; var sumG = 0; var sumB = 0
            for (i in -r..r) {
                val c = src[i.coerceIn(0, h - 1) * w + x]
                sumR += (c shr 16) and 0xFF; sumG += (c shr 8) and 0xFF; sumB += c and 0xFF
            }
            for (y in 0 until h) {
                dst[y * w + x] = (0xFF shl 24) or ((sumR / div) shl 16) or ((sumG / div) shl 8) or (sumB / div)
                val outIdx = (y - r).coerceIn(0, h - 1)
                val inIdx = (y + r + 1).coerceIn(0, h - 1)
                val co = src[outIdx * w + x]
                val ci = src[inIdx * w + x]
                sumR += ((ci shr 16) and 0xFF) - ((co shr 16) and 0xFF)
                sumG += ((ci shr 8) and 0xFF) - ((co shr 8) and 0xFF)
                sumB += (ci and 0xFF) - (co and 0xFF)
            }
        }
    }
}
