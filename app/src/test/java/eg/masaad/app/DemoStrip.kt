package eg.masaad.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/**
 * كل صورة بتخرج من الـ harness بتحمل الشريط ده. الصور دي فيها بيانات مش بيانات محمد،
 * وصورة من غير الشريط ممكن تتقري كأنها يومه. الشريط بيترسم على الصورة نفسها، مش على الشاشة،
 * عشان مفيش حاجة في التطبيق تعتمد عليه.
 */
fun withDemoStrip(src: Bitmap): Bitmap {
    val bandH = 96
    val out = Bitmap.createBitmap(src.width, src.height + bandH, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    c.drawColor(Color.parseColor("#0B1512"))
    c.drawBitmap(src, 0f, 0f, null)
    c.drawRect(0f, src.height.toFloat(), src.width.toFloat(), (src.height + bandH).toFloat(),
        Paint().apply { color = Color.parseColor("#141F1B") })
    c.drawRect(0f, src.height.toFloat(), src.width.toFloat(), src.height + 2f,
        Paint().apply { color = Color.parseColor("#2E3A34") })
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#A5A5AC")
        textSize = 34f
        textAlign = Paint.Align.CENTER
    }
    c.drawText("بيانات تجريبية، مش من تليفونه", src.width / 2f, src.height + bandH / 2f + 12f, p)
    return out
}
