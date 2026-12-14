package eg.masaad.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View

/**
 * شريط النهار: بيتحرك مع الشمس بين الشروق والمغرب.
 * التدرّج بيحكي وقت اليوم، والنقطة هي الشمس في مكانها الحالي.
 */
class SunDayBar @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density

    var progress: Float = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E3B04B")
    }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#33E3B04B")
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        bar.shader = LinearGradient(
            0f, 0f, w.toFloat(), 0f,
            intArrayOf(
                Color.parseColor("#2B2A3A"),
                Color.parseColor("#6E5A2E"),
                Color.parseColor("#E3B04B"),
                Color.parseColor("#6E5A2E"),
                Color.parseColor("#2B2A3A")
            ),
            null, Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val y = height * 0.62f
        val stroke = 3f * density
        bar.strokeWidth = stroke
        bar.style = Paint.Style.STROKE
        bar.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(0f, y, width.toFloat(), y, bar)

        val x = width * progress
        canvas.drawCircle(x, y, 13f * density, halo)
        canvas.drawCircle(x, y, 6f * density, sun)
    }
}
