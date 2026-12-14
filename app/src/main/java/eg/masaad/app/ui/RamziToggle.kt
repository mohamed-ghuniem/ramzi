package eg.masaad.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * مفتاح تشغيل/إيقاف مرسوم: المسار بيتلوّن بالذهبي والزرار بيتزح،
 * فالفرق بين شغّال وواقف بيبان من نظرة واحدة، والحركة بسّيطة ومش لعب.
 */
class RamziToggle @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density
    private val track = RectF()
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** الساعة اللي المفتاح واقف عليها: اللون بيتحسب منها، مش ثابت في الكود */
    var palette: com.ramzi.design.android.RamziPalette =
        com.ramzi.design.android.RamziSkyClock.now()
        set(value) { field = value; invalidate() }

    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val offKnob = Paint(Paint.ANTI_ALIAS_FLAG)
    private val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val gold get() = palette.accent.argb

    private var position = 0f
    private var anim: SpringAnimation? = null

    var checked: Boolean = false
        private set

    var onChanged: ((Boolean) -> Unit)? = null

    init {
        isClickable = true
        setOnClickListener { setChecked(!checked, fromUser = true) }
    }

    fun setChecked(value: Boolean, fromUser: Boolean = false) {
        if (checked == value && position != 0f && position != 1f) return
        checked = value
        anim?.cancel()
        anim = SpringAnimation(this, object : androidx.dynamicanimation.animation.FloatPropertyCompat<View>("togglePosition") {
            override fun setValue(v: View, value: Float) {
                position = value
                invalidate()
            }

            override fun getValue(v: View): Float = position
        }).apply {
            spring = SpringForce(if (value) 1f else 0f).apply {
                stiffness = Motion.STIFF_SNAPPY
                dampingRatio = 0.72f
            }
            start()
        }
        if (fromUser) onChanged?.invoke(value)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = (46 * density).toInt()
        val h = (26 * density).toInt()
        setMeasuredDimension(
            resolveSize(w, widthMeasureSpec),
            resolveSize(h, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val h = height.toFloat()
        val w = width.toFloat()
        track.set(0f, 0f, w, h)

        trackPaint.style = Paint.Style.FILL
        trackPaint.color = if (checked) gold else palette.ink.withAlpha(0.10f)
        border.color = palette.ink.withAlpha(0.28f)
        knobPaint.color = palette.bottom.argb
        offKnob.color = palette.ink3.argb
        canvas.drawRoundRect(track, h / 2f, h / 2f, trackPaint)

        if (!checked) canvas.drawRoundRect(track, h / 2f, h / 2f, border)

        val r = h / 2f - 3f * density
        val travel = w - h
        val cx = h / 2f + travel * position
        canvas.drawCircle(cx, h / 2f, r, if (checked) knobPaint else offKnob)
    }
}
