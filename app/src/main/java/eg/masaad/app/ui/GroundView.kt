package eg.masaad.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * الأرض: فجر على بلبيس. سماء باردة فوق، أفق دافي في النص، وقاع غامق،
 * وثلاث موجات ضوء بينهم. الأسطح فوقه غامقة شفافة فبتفصل عنه بالضوء مش بالخطوط.
 */
class GroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val sky = Paint(Paint.ANTI_ALIAS_FLAG)
    private val warm = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cool = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val band = Path()
    private var built = false

    private fun build(w: Float, h: Float) {
        sky.shader = LinearGradient(
            0f, 0f, w * 0.18f, h,
            intArrayOf(
                0xFF0F0B20.toInt(),
                0xFF221533.toInt(),
                0xFF382210.toInt(),
                0xFF7C4B14.toInt(),
                0xFF2C1A0A.toInt(),
                0xFF110B06.toInt()
            ),
            floatArrayOf(0f, 0.32f, 0.56f, 0.76f, 0.88f, 1f),
            Shader.TileMode.CLAMP
        )
        warm.shader = RadialGradient(
            w * 0.55f, h * 0.84f, w * 1.0f,
            intArrayOf(0x59FFC46A, 0x24FFB84A, 0x00FFB84A),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        cool.shader = RadialGradient(
            w * 0.12f, h * 0.04f, w * 0.95f,
            intArrayOf(0x663B2F86, 0x223B2F86, 0x003B2F86),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP
        )
        shade.shader = LinearGradient(
            0f, 0f, 0f, h,
            intArrayOf(0x7A120E1F, 0x1A120E1F, 0x00120E1F, 0xA6120E1F.toInt()),
            floatArrayOf(0f, 0.22f, 0.62f, 1f),
            Shader.TileMode.CLAMP
        )
        built = true
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (!built) build(w, h)

        canvas.drawRect(0f, 0f, w, h, sky)
        canvas.drawRect(0f, 0f, w, h, cool)
        canvas.drawRect(0f, 0f, w, h, warm)

        wave(canvas, w, h, 0.58f, 0.055f, 0x1AFFE3B0, 0.2f)
        wave(canvas, w, h, 0.70f, 0.070f, 0x24FFD79A, 1.6f)
        wave(canvas, w, h, 0.82f, 0.055f, 0x18FFF0CE, 3.0f)

        canvas.drawRect(0f, 0f, w, h, shade)
    }

    private fun wave(canvas: Canvas, w: Float, h: Float, yFrac: Float, amp: Float, color: Int, phase: Float) {
        val y = h * yFrac
        val a = h * amp
        band.reset()
        band.moveTo(0f, y)
        band.cubicTo(
            w * 0.30f, y - a * (1f + phase * 0.2f),
            w * 0.66f, y + a * (1.3f - phase * 0.1f),
            w, y - a * 0.5f
        )
        band.lineTo(w, h)
        band.lineTo(0f, h)
        band.close()
        bandPaint.color = color
        canvas.drawPath(band, bandPaint)
    }
}
