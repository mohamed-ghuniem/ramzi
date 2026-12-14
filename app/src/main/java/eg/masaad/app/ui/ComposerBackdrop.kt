package eg.masaad.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout

/**
 * خلفية الكومبوزر: بتعرض اللي وراها (المحادثة) مبلور فعليًا، مش لون مسطح.
 * البتماب بييجي صغير (خُمس المقاس) ومبلور، فالرسم بيكلّف خطوة واحدة.
 */
class ComposerBackdrop @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val density = resources.displayMetrics.density
    private val radiusPx = 26f * density

    private var source: Bitmap? = null
    private var sourceScale = 0.22f
    private var anchor: View? = null

    private val src = Rect()
    private val dst = RectF()
    private val clip = Path()

    private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
    private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = density
        color = 0x33FFF3D6
    }
    private val basePaint = Paint().apply { color = 0xFF171208.toInt() }

    fun setSource(bitmap: Bitmap?, scale: Float, anchorView: View?) {
        source = bitmap
        sourceScale = scale
        anchor = anchorView
        invalidate()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        scrimPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(0x00171208, 0xC4171208.toInt(), 0xF7171208.toInt()),
            floatArrayOf(0f, 0.34f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun dispatchDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) { super.dispatchDraw(canvas); return }

        clip.reset()
        clip.addRoundRect(0f, 0f, w, h + radiusPx, radiusPx, radiusPx, Path.Direction.CW)
        canvas.save()
        canvas.clipPath(clip)

        canvas.drawRect(0f, 0f, w, h, basePaint)

        val bmp = source
        val a = anchor
        if (bmp != null && a != null && !bmp.isRecycled) {
            val mine = IntArray(2)
            val theirs = IntArray(2)
            getLocationInWindow(mine)
            a.getLocationInWindow(theirs)
            val dx = (mine[0] - theirs[0]).toFloat()
            val dy = (mine[1] - theirs[1]).toFloat()
            src.set(
                (dx * sourceScale).toInt(),
                (dy * sourceScale).toInt(),
                ((dx + width) * sourceScale).toInt(),
                ((dy + height) * sourceScale).toInt()
            )
            if (src.left < 0) src.left = 0
            if (src.top < 0) src.top = 0
            if (src.right > bmp.width) src.right = bmp.width
            if (src.bottom > bmp.height) src.bottom = bmp.height
            if (src.width() > 1 && src.height() > 1) {
                dst.set(0f, 0f, w, h)
                canvas.drawBitmap(bmp, src, dst, imagePaint)
            }
        }

        canvas.drawRect(0f, 0f, w, h, scrimPaint)
        canvas.restore()

        canvas.drawLine(radiusPx * 0.5f, 0.5f * density, w - radiusPx * 0.5f, 0.5f * density, hairPaint)

        super.dispatchDraw(canvas)
    }
}
