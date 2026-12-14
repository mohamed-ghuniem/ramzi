package eg.masaad.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import eg.masaad.app.R
import kotlin.math.sin

/**
 * المايك اللي بيتنفّس: دايرة بتكبر وتصغر مع مستوى الصوت، وبتهدى لما يسكت.
 * الرسم كله على الـcanvas، مفيش رسوم متحركة جاهزة.
 */
class BreathingMicView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density
    private val icon = ContextCompat.getDrawable(context, R.drawable.ic_ramzi_mic_24)

    private var phase = 0f
    private var listening = false
    private var level = 0f

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.parseColor("#4AE3B04B")
    }
    private val core = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#241E15")
    }

    fun setListening(value: Boolean) {
        listening = value
        invalidate()
    }

    /** مستوى الصوت 0..1 من المسجّل. */
    fun setLevel(value: Float) {
        level = value.coerceIn(0f, 1f)
        invalidate()
    }

    fun tick() {
        phase += 0.06f
        if (listening) invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val base = minOf(width, height) / 2f - 12f * density
        val breathe = if (listening) (0.06f * sin(phase) + 0.06f * level) else 0.015f * sin(phase * 0.4f)
        val r = base * (1f + breathe)

        canvas.drawCircle(cx, cy, r + 8f * density, ring)
        canvas.drawCircle(cx, cy, r, core)

        val s = (r * 0.8f).toInt()
        icon?.let {
            it.setTint(Color.parseColor("#E3B04B"))
            it.setBounds((cx - s / 2).toInt(), (cy - s / 2).toInt(), (cx + s / 2).toInt(), (cy + s / 2).toInt())
            it.draw(canvas)
        }
    }
}
