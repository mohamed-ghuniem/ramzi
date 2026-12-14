package eg.masaad.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.RenderEffect
import android.os.Build
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import eg.masaad.app.R
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import kotlin.math.abs

/**
 * الصفحة بتتقشر: المحتوى اللي قدام بيتزح بسرعة الإيد نفسها، والسحب بيقفل بنابض
 * بيكمّل بسرعة الإيد (velocity handoff)، فالحركة قابلة للعكس في أي لحظة.
 */
class PeelLayout @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyle: Int = 0
) : FrameLayout(context, attrs, defStyle) {

    private var downX = 0f
    private var downY = 0f
    private var dragging = false
    private var offset = 0f
    private var velocity: VelocityTracker? = null
    private var spring: SpringAnimation? = null

    /* سطح الأكريليك: صورة مجمّدة من اللي تحتها، متخزّنة، ومش بتتصوّر تاني إلا بعد سكون */
    private var blurLayer: ImageView? = null

    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = Color.parseColor("#66F3EBDB")
    }
    private val seamPath = Path()
    private val curlPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val curlShade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val castShadow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val curlPath = Path()
    private val edgePath = Path()
    private var snapshot: Bitmap? = null
    private var snapshotAt = 0L
    private val snapshotMaxAge = 500L

    var onOpenChanged: ((Boolean) -> Unit)? = null

    /* بنختار بالـid مش بالترتيب: طبقة البلور بتتحط الأول وبتغيّر الفهارس. */
    private val front: View?
        get() = findViewById(R.id.front)

    private val behind: View?
        get() = findViewById(R.id.actions_behind)

    private val openDistance: Float
        get() = width * 0.72f

    override fun onFinishInflate() {
        super.onFinishInflate()
        /* طبقة الصورة بتتحط ورا لوحة الإجراءات */
        if (Build.VERSION.SDK_INT >= 31 && blurLayer == null) {
            val layer = ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                visibility = View.GONE
                alpha = 0.9f
            }
            addView(layer, 0, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
            blurLayer = layer
        }
    }

    /** بنقفل الصفحة الحقيقية بمسار متقوّس، فالمحتوى بيرسم نفسه ومفيش صورة وسيطة. */
    private fun buildSeam(visible: Float, bend: Float, h: Float) {
        seamPath.reset()
        seamPath.moveTo(0f, 0f)
        seamPath.lineTo(visible, 0f)
        /* الحرف بيتقوّس لجوه، ودرجة التقويس بتزيد مع السحب */
        seamPath.cubicTo(
            visible + bend * 0.45f, h * 0.28f,
            visible + bend * 0.45f, h * 0.72f,
            visible, h
        )
        seamPath.lineTo(0f, h)
        seamPath.close()
    }

    /** بتتصوّر بس لو الصورة القديمة بقت أقدم من 500ms، وبمقياس نص لتفادي أي هزّة. */
    private fun refreshSnapshotIfStale() {
        if (System.currentTimeMillis() - snapshotAt < snapshotMaxAge) return
        val f = front ?: return
        val panel = behind ?: return
        if (f.width == 0 || f.height == 0) return
        val w = (f.width * 0.25f).toInt().coerceAtLeast(2)
        val h = (f.height * 0.25f).toInt().coerceAtLeast(2)
        runCatching {
            val small = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(small)
            canvas.scale(0.25f, 0.25f)
            f.draw(canvas)
            val blurred = BoxBlur.blur(small, 5, 3)
            snapshot?.recycle()
            snapshot = blurred
            snapshotAt = System.currentTimeMillis()

            /* الصورة المبلورة + غشاء شفاف فوقيها = سطح أكريليك ورا الاختصارات */
            val scrim = android.graphics.drawable.ColorDrawable(Color.parseColor("#CC1B1610"))
            val acrylic = android.graphics.drawable.LayerDrawable(
                arrayOf(
                    android.graphics.drawable.BitmapDrawable(resources, blurred).apply {
                        gravity = android.view.Gravity.FILL
                    },
                    scrim
                )
            )
            panel.background = acrylic
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        blurLayer?.layout(0, 0, r - l, b - t)
        behind?.layout(0, 0, r - l, b - t)
        front?.let { f ->
            f.layout(0, 0, r - l, b - t)
            f.translationX = -offset
        }
        if (offset <= 0.5f) behind?.visibility = View.INVISIBLE
    }

    private fun springTo(target: Float, startVelocity: Float = 0f) {
        val f = front ?: return
        spring?.cancel()
        spring = SpringAnimation(f, DynamicAnimation.TRANSLATION_X, target).apply {
            spring = SpringForce(target).apply {
                stiffness = Motion.STIFF_SETTLE
                dampingRatio = 0.78f
            }
            setStartVelocity(startVelocity)
            start()
        }
        val wasOpen = offset > 0f
        offset = target
        if ((target > 0f) != wasOpen) {
            blurLayer?.visibility = if (target > 0f) View.VISIBLE else View.GONE
            onOpenChanged?.invoke(target > 0f)
        }
        /* اللوحة اللي ورا بتظهر بس لما الصفحة تتقشر، وإلا كانت بتتشاف من ورا المحادثة */
        if (target > 0f) behind?.visibility = View.VISIBLE
        spring?.addEndListener { _, _, _, _ ->
            if (offset <= 0f) behind?.visibility = View.INVISIBLE
        }
    }

    fun open() = springTo(openDistance)

    fun close() = springTo(0f)

    val isOpen: Boolean get() = offset > 0f

    /** السحب الرجعي المتوقَّع: التقدّم بيجي من النظام، ونفس الحركة بتكمّل. */
    /** للتصوير: بيبدأ القشر ويصوّر الصفحة زي بداية السحب الحقيقية. */
    fun beginPeelForCapture() {
        refreshSnapshotIfStale()
        blurLayer?.visibility = View.VISIBLE
        behind?.visibility = View.VISIBLE
    }

    fun setGestureProgress(progress: Float) {
        val f = front ?: return
        spring?.cancel()
        offset = (openDistance * progress.coerceIn(0f, 1f))
        f.translationX = -offset
        behind?.visibility = if (offset > 0.5f) View.VISIBLE else View.INVISIBLE
    }

    fun settleGesture() = springTo(if (offset > openDistance * 0.4f) openDistance else 0f)

    private fun seamGeometry(): Triple<Float, Float, Float> {
        val w = width.toFloat()
        val h = height.toFloat()
        val visible = (w - offset).coerceAtLeast(0f)
        val progress = (offset / (w * 0.72f)).coerceIn(0f, 1f)
        val bend = (26f * resources.displayMetrics.density + 84f * resources.displayMetrics.density * progress)
            .coerceAtMost(visible * 0.55f)
        return Triple(visible, bend, h)
    }

    override fun drawChild(canvas: Canvas, child: View, drawingTime: Long): Boolean {
        val f = front
        if (f != null && child === f && offset > 0.5f) {
            val (visible, bend, h) = seamGeometry()
            val save = canvas.save()
            buildSeam(visible, bend, h)
            canvas.clipPath(seamPath)
            val ok = super.drawChild(canvas, child, drawingTime)
            canvas.restoreToCount(save)
            drawSeamLight(canvas, visible, bend, h)
            return ok
        }
        return super.drawChild(canvas, child, drawingTime)
    }

    /** ظل الحرف على اللي تحته + ظل على الحرف نفسه + خط نور على الحرف. */
    private fun drawSeamLight(canvas: Canvas, visible: Float, bend: Float, h: Float) {
        if (bend <= 0f) return
        castShadow.shader = LinearGradient(
            visible, 0f, visible + bend * 1.6f, 0f,
            intArrayOf(0x99000000.toInt(), 0x44000000, 0x00000000),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(visible, 0f, visible + bend * 1.6f, h, castShadow)

        curlShade.shader = LinearGradient(
            visible, 0f, visible + bend * 0.5f, 0f,
            intArrayOf(0x00000000, 0x66000000),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(visible, 0f, visible + bend * 0.5f, h, curlShade)

        edgePath.reset()
        edgePath.moveTo(visible, 0f)
        edgePath.cubicTo(
            visible + bend * 0.45f, h * 0.28f,
            visible + bend * 0.45f, h * 0.72f,
            visible, h
        )
        /* الحرف بيلقط نور: خط فاتح + هالة خفيفة تحته */
        edge.strokeWidth = 2.4f * resources.displayMetrics.density
        edge.color = Color.parseColor("#B3F3EBDB".replace("#B3", "#B3"))
        canvas.drawPath(edgePath, edge)
        edge.strokeWidth = 6f * resources.displayMetrics.density
        edge.color = Color.parseColor("#33F3EBDB")
        canvas.drawPath(edgePath, edge)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (front == null) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.rawX
                downY = ev.rawY
                dragging = false
                velocity = VelocityTracker.obtain().also { it.addMovement(ev) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(ev)
                val dx = ev.rawX - downX
                val dy = ev.rawY - downY
                if (abs(dx) > abs(dy) * 1.4f && abs(dx) > 24f) {
                    dragging = true
                    spring?.cancel()
                    refreshSnapshotIfStale()
                    blurLayer?.visibility = View.VISIBLE
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (front == null) return false
        velocity?.addMovement(ev)
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    val dx = ev.rawX - downX
                    var next = (if (offset > 0f) offset else 0f) + dx * 0.55f
                    if (next < 0f) next = 0f
                    if (next > width * 0.85f) next = width * 0.85f
                    front?.translationX = -next
                    offset = next
                    if (offset > 0.5f) behind?.visibility = View.VISIBLE
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    velocity?.computeCurrentVelocity(1000)
                    val vx = velocity?.xVelocity ?: 0f
                    /* السرعة بتحدد الوجهة: سحب سريع لبرّه بيفتح، ولجوه بيقفل */
                    val target = when {
                        vx > 700f -> openDistance
                        vx < -700f -> 0f
                        offset > openDistance * 0.4f -> openDistance
                        else -> 0f
                    }
                    springTo(target, vx * 0.55f)
                }
                dragging = false
                velocity?.recycle()
                velocity = null
            }
        }
        return true
    }
}
