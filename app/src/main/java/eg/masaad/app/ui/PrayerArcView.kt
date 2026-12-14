package eg.masaad.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import kotlin.math.cos
import kotlin.math.sin

/**
 * قوس الصلاة الجاية: بيتعبّى بنسبة الوقت اللي عدّى بين الصلاة اللي فاتت والجاية،
 * وعليه علامات الصلوات الخمس. الحركة كلها على الواجهة، مفيش صور جاهزة.
 */
class PrayerArcView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density

    var progress: Float = 0f
        private set

    private var spring: androidx.dynamicanimation.animation.SpringAnimation? = null

    /** القوس بيتحرك بنابض لهدفه، مش بيقفز. */
    fun animateTo(target: Float) {
        val to = target.coerceIn(0f, 1f)
        spring?.cancel()
        spring = androidx.dynamicanimation.animation.SpringAnimation(
            this,
            object : androidx.dynamicanimation.animation.FloatPropertyCompat<View>("arcProgress") {
                override fun setValue(v: View, value: Float) {
                    progress = value
                    invalidate()
                }

                override fun getValue(v: View): Float = progress
            }
        ).apply {
            spring = androidx.dynamicanimation.animation.SpringForce(to).apply {
                stiffness = Motion.STIFF_SOFT
                dampingRatio = 0.85f
            }
            start()
        }
    }

    fun snapTo(target: Float) {
        spring?.cancel()
        progress = target.coerceIn(0f, 1f)
        invalidate()
    }

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#4A3E2A")
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 10f * density
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#E3B04B")
    }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#4A3D22")
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#FFD98A")
    }
    private val headHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#55E3B04B")
    }

    private val oval = RectF()
    private val startAngle = 140f
    private val sweepTotal = 260f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        /* تدرّج على القوس: من ذهبي هادي لذهبي مشتعل عند الرأس */
        fill.shader = android.graphics.LinearGradient(
            0f, h.toFloat(), w.toFloat(), 0f,
            intArrayOf(
                android.graphics.Color.parseColor("#8A6314"),
                android.graphics.Color.parseColor("#E3B04B"),
                android.graphics.Color.parseColor("#FFD98A")
            ),
            floatArrayOf(0f, 0.6f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        glowPaint.shader = android.graphics.RadialGradient(
            w / 2f, h / 2f, w / 2f,
            intArrayOf(android.graphics.Color.parseColor("#1FE3B04B"), android.graphics.Color.TRANSPARENT),
            floatArrayOf(0.35f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
    }

    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        /* هالة خفيفة جوه القوس بتدّي عمق بدل السطح المستوي */
        canvas.drawCircle(width / 2f, height / 2f, width / 2f, glowPaint)
        val pad = 18f * density
        oval.set(pad, pad, width - pad, height - pad)

        canvas.drawArc(oval, startAngle, sweepTotal, false, track)
        canvas.drawArc(oval, startAngle, sweepTotal * progress, false, fill)

        /* خمس علامات: مواضع الصلوات على القوس */
        for (i in 0 until 5) {
            val a = Math.toRadians((startAngle + sweepTotal * i / 4f).toDouble())
            val r = oval.width() / 2f
            val cx = oval.centerX() + r * cos(a).toFloat()
            val cy = oval.centerY() + r * sin(a).toFloat()
            val r2 = r - 14f * density
            val cx2 = oval.centerX() + r2 * cos(a).toFloat()
            val cy2 = oval.centerY() + r2 * sin(a).toFloat()
            canvas.drawLine(cx, cy, cx2, cy2, tick)
        }

        /* نقطة الضوء على رأس التقدّم */
        val a = Math.toRadians((startAngle + sweepTotal * progress).toDouble())
        val r = oval.width() / 2f
        val hx = oval.centerX() + r * cos(a).toFloat()
        val hy = oval.centerY() + r * sin(a).toFloat()
        canvas.drawCircle(hx, hy, 16f * density, headHalo)
        canvas.drawCircle(hx, hy, 7f * density, glow)
    }
}
