package eg.masaad.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * بوصلة القبلة: القرص بيلف مع التليفون، والإبرة بتفضل على القبلة.
 * لو مفيش حساس، بنعرض الاتجاه كرقم وبنقول إنه اتجاه مش بوصلة.
 */
class CompassView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = 0x33FFE9C9
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        color = 0x26FFE9C9
    }
    private val cardinal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCF3EBDB.toInt()
        textSize = 13f * density
        textAlign = Paint.Align.CENTER
    }
    private val needle = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFE3B04B.toInt()
    }
    private val needleBack = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x40E3B04B
    }
    private val northMark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x99F3EBDB.toInt()
    }
    private val path = Path()
    private val oval = RectF()

    /** اتجاه التليفون من الشمال الحقيقي */
    var heading: Float = 0f
        set(v) { field = v; invalidate() }

    /** اتجاه القبلة من الشمال الحقيقي */
    var qibla: Float = 0f
        set(v) { field = v; invalidate() }

    /** مفيش حساس: بنعرض الاتجاه بس */
    var fallback: Boolean = false
        set(v) { field = v; invalidate() }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) / 2f - 12f * density

        canvas.save()
        canvas.rotate(-heading, cx, cy)

        oval.set(cx - r, cy - r, cx + r, cy + r)
        canvas.drawOval(oval, ring)

        for (i in 0 until 72) {
            val a = Math.toRadians(i * 5.0)
            val len = if (i % 6 == 0) 10f * density else 5f * density
            val x1 = cx + (r - len) * sin(a).toFloat()
            val y1 = cy - (r - len) * cos(a).toFloat()
            val x2 = cx + r * sin(a).toFloat()
            val y2 = cy - r * cos(a).toFloat()
            canvas.drawLine(x1, y1, x2, y2, tick)
        }

        val labels = listOf(0f to "ش", 90f to "ق", 180f to "ج", 270f to "غ")
        labels.forEach { (deg, txt) ->
            val a = Math.toRadians(deg.toDouble())
            val rr = r - 26f * density
            canvas.drawText(txt, cx + rr * sin(a).toFloat(), cy - rr * cos(a).toFloat() + 5f * density, cardinal)
        }
        canvas.restore()

        /* الإبرة: ثابتة على القبلة بالنسبة للشاشة */
        val rel = Math.toRadians((qibla - heading).toDouble())
        val nx = sin(rel).toFloat()
        val ny = -cos(rel).toFloat()
        val len = r - 40f * density

        path.reset()
        path.moveTo(cx + nx * len, cy + ny * len)
        path.lineTo(cx - ny * 9f * density, cy + nx * 9f * density)
        path.lineTo(cx + ny * 9f * density, cy - nx * 9f * density)
        path.close()
        canvas.drawPath(path, needle)

        path.reset()
        path.moveTo(cx - nx * len * 0.45f, cy - ny * len * 0.45f)
        path.lineTo(cx - ny * 7f * density, cy + nx * 7f * density)
        path.lineTo(cx + ny * 7f * density, cy - nx * 7f * density)
        path.close()
        canvas.drawPath(path, needleBack)

        if (!fallback) {
            val northRel = Math.toRadians((-heading).toDouble())
            canvas.drawCircle(
                cx + (r - 6f * density) * sin(northRel).toFloat(),
                cy - (r - 6f * density) * cos(northRel).toFloat(),
                3.5f * density, northMark
            )
        }
    }
}
