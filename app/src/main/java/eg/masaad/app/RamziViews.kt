package com.ramzi.design.android

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.max

/**
 * The four design components as plain Views. The composables in the design module are
 * the reference; these draw the same geometry with a Canvas, because the app does not
 * adopt Compose.
 *
 * Every number comes from [RamziScaleAndroid], every colour from [RamziPalette], every
 * typeface from [RamziFonts]. Letter spacing is zero everywhere: tracking breaks the
 * Arabic joins, so no Paint here ever sets one.
 */

/** The palette for right now, at the user's place. One call per bind, never per frame. */
object RamziSkyClock {
    fun now(epochMillis: Long = System.currentTimeMillis()): RamziPalette =
        skyAt(epochMillis, 0)
}

/** sp -> px, through scaledDensity, so a raised system font size is honoured. */
internal fun Context.sp(value: Float): Float = value * resources.displayMetrics.scaledDensity

/** design px -> device px */
internal fun Context.dpx(value: Float): Float =
    RamziScaleAndroid.px(value, resources.displayMetrics.density)

internal fun textPaint(context: Context, sizeSp: Float, typeface: android.graphics.Typeface, color: Int): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = context.sp(sizeSp)
        this.typeface = typeface
        this.color = color
        textAlign = Paint.Align.RIGHT
        isSubpixelText = true
        letterSpacing = 0f
        // أرقام بعرض ثابت: الساعة والدقايق مبيترعشوش بكسل كل دقيقة
        fontFeatureSettings = "tnum"
    }

/** One line's baseline, centred in a box of [lineHeightRatio] times the text size. */
internal fun baselineFor(paint: Paint, top: Float, lineHeightRatio: Float): Float {
    val box = paint.textSize * lineHeightRatio
    val fm = paint.fontMetrics
    val glyphCenter = (fm.ascent + fm.descent) / 2f
    return top + box / 2f - glyphCenter
}

// ------------------------------------------------------------------ the chrome

/**
 * The chrome, in one place: «رمزي» at the right margin, the clock at the left margin,
 * both at the same top, one step for both, the wordmark in ink and the clock in meta
 * ink. There is no parameter for the positions: two pages placing them differently is
 * the same app disagreeing with itself.
 */
class RamziChromeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var clock: String = ""
        set(value) { field = value; invalidate() }

    var palette: RamziPalette = RamziSkyClock.now()
        set(value) { field = value; invalidate() }

    private val margin = context.dpx(RamziScaleAndroid.MARGIN)
    private val top = context.dpx(RamziScaleAndroid.STATUS_TOP)

    private val wordmarkPaint = textPaint(
        context, RamziScaleAndroid.SP_M1.toFloat(), RamziFonts.medium(context), palette.ink.argb,
    )
    private val clockPaint = textPaint(
        context, RamziScaleAndroid.SP_M1.toFloat(), RamziFonts.regular(context), palette.metaInk.argb,
    )

    private val lineHeight = RamziScaleAndroid.LH_M1

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (context.dpx(RamziScaleAndroid.STATUS_TOP) + context.sp(RamziScaleAndroid.SP_M1.toFloat()) * lineHeight).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        wordmarkPaint.color = palette.ink.argb
        clockPaint.color = palette.metaInk.argb
        val baseline = baselineFor(wordmarkPaint, top, lineHeight)
        canvas.drawText("رمزي", width - margin, baseline, wordmarkPaint)
        val clockBaseline = baselineFor(clockPaint, top, lineHeight)
        val left = clockPaint.also { it.textAlign = Paint.Align.LEFT }
        canvas.drawText(clock, margin, clockBaseline, left)
        clockPaint.textAlign = Paint.Align.RIGHT
    }
}

// ------------------------------------------------------------------ the moment

/**
 * The moment: a small context line over the display line, both against the right
 * margin, in two voices. The premise stays quiet in M1, the question carries D2.
 */
class MomentBlockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var contextLine: String = ""
        set(value) { field = value; requestLayout(); invalidate() }

    var displayLine: String = ""
        set(value) {
            if (field == value) return
            field = value
            // crossfade only the opacity: the naskh metrics stay put, so the page never
            // snaps between two layouts
            crossfade?.cancel()
            crossfade = android.animation.ValueAnimator.ofFloat(1f, 0f).apply {
                duration = 150L
                addUpdateListener {
                    displayAlpha = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        requestLayout()
                        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                            duration = 150L
                            addUpdateListener {
                                displayAlpha = it.animatedValue as Float
                                invalidate()
                            }
                            start()
                        }.start()
                    }
                })
                start()
            }
        }

    private var crossfade: android.animation.ValueAnimator? = null
    private var displayAlpha = 1f

    var palette: RamziPalette = RamziSkyClock.now()
        set(value) { field = value; invalidate() }

    /** True when the small line belongs under the display line, not above it. */
    var contextBelow: Boolean = false
        set(value) { field = value; requestLayout(); invalidate() }

    private val margin = context.dpx(RamziScaleAndroid.MARGIN)
    private val gap = context.dpx(RamziScaleAndroid.GAP_S)

    private val contextPaint = textPaint(
        context, RamziScaleAndroid.SP_M1.toFloat(), RamziFonts.regular(context), palette.ink2.argb,
    )
    private val displayPaint = textPaint(
        context, RamziScaleAndroid.SP_D2.toFloat(), RamziFonts.display(context), palette.ink.argb,
    )

    /** The display line shrinks to fit the measure instead of running off the page. */
    private fun fitDisplay() {
        val base = context.sp(RamziScaleAndroid.SP_D2.toFloat())
        val floor = context.sp(24f)
        val usable = (width - context.dpx(RamziScaleAndroid.MARGIN) * 2f).coerceAtLeast(1f)
        var size = base
        displayPaint.textSize = size
        while (size > floor && displayPaint.measureText(stripTrailing(displayLine)) > usable) {
            size -= context.sp(1f)
            displayPaint.textSize = size
        }
    }

    private val contextBox get() = contextPaint.textSize * RamziScaleAndroid.LH_M1
    private val displayBox get() = displayPaint.textSize * RamziScaleAndroid.LH_D2

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (contextBox + gap + displayBox).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        fitDisplay()
        contextPaint.color = palette.ink2.argb
        displayPaint.color = palette.ink.argb
        displayPaint.alpha = (displayAlpha.coerceIn(0f, 1f) * 255).toInt()
        val right = width - margin
        /* contextBelow كان فلاج بيترفع ومحدش بيقراه: العنوان الكبير كان بيتحط تحت
           السطر الصغير دايمًا، والسطر الصغير كان بيقع في صف الساعة جنب «رمزي».
           دلوقتي الترتيب بيتنفّذ فعلًا، والارتفاع الكلي ما بيتغيرش. */
        if (contextBelow) {
            val displayBaseline = baselineFor(displayPaint, 0f, RamziScaleAndroid.LH_D2)
            canvas.drawText(stripTrailing(displayLine), right, displayBaseline, displayPaint)
            val contextTop = displayBox + gap
            canvas.drawText(
                stripTrailing(contextLine), right,
                baselineFor(contextPaint, contextTop, RamziScaleAndroid.LH_M1), contextPaint,
            )
        } else {
            val firstBaseline = baselineFor(contextPaint, 0f, RamziScaleAndroid.LH_M1)
            canvas.drawText(stripTrailing(contextLine), right, firstBaseline, contextPaint)
            val displayTop = contextBox + gap
            val secondBaseline = baselineFor(displayPaint, displayTop, RamziScaleAndroid.LH_D2)
            canvas.drawText(stripTrailing(displayLine), right, secondBaseline, displayPaint)
        }
    }
}

// ------------------------------------------------------------------ the action word

/**
 * The page's one commitment: the word in the accent, underlined by a rule in the same
 * accent, as wide as the word because the width is measured from the text and not
 * guessed. No button, no fill, no shape.
 */
class ActionWordView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var text: String = ""
        set(value) { field = value; requestLayout(); invalidate() }

    var enabledLook: Boolean = true
        set(value) { field = value; invalidate() }

    var palette: RamziPalette = RamziSkyClock.now()
        set(value) { field = value; invalidate() }

    private val margin = context.dpx(RamziScaleAndroid.MARGIN)
    private val underlineGap = context.dpx(RamziScaleAndroid.UNDERLINE_GAP)
    private val underlineThickness = context.dpx(RamziScaleAndroid.UNDERLINE_THICKNESS)

    private val wordPaint = textPaint(
        context, RamziScaleAndroid.SP_D3.toFloat(), RamziFonts.display(context), palette.accent.argb,
    )

    private val wordBox get() = wordPaint.textSize * RamziScaleAndroid.LH_D3

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = (wordBox + underlineGap + underlineThickness).toInt()
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        val ink = if (enabledLook) palette.accent else palette.ink3
        wordPaint.color = ink.argb
        val right = width - margin
        val baseline = baselineFor(wordPaint, 0f, RamziScaleAndroid.LH_D3)
        canvas.drawText(stripTrailing(text), right, baseline, wordPaint)

        val measured = wordPaint.measureText(stripTrailing(text))
        val ruleTop = wordBox + underlineGap
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink.argb }
        canvas.drawRect(RectF(right - measured, ruleTop, right, ruleTop + underlineThickness), rule)
    }
}

// ------------------------------------------------------------------ the axis

/** One anchor on the day's thread. [threadColor] is that prayer's own light. */
data class PrayerAnchor(
    val name: String,
    val timeLabel: String,
    val minuteOfDay: Int,
    val threadColor: Int,
    val isCurrent: Boolean = false,
)

/**
 * The width of a label unit, from the measured advances: 0.533 em per character in the
 * display face, 0.556 em per digit and 0.26 em for the colon in the text face.
 */
fun estimatedUnitWidthDp(
    name: String,
    timeLabel: String,
    nameSp: Float = 12f,
    timeSp: Float = 13f,
): Float {
    val nameWidth = name.length * 0.533f * nameSp
    val timeWidth = timeLabel.length * 0.556f * timeSp + 0.26f * timeSp
    return 2.67f + max(nameWidth, timeWidth)
}

/**
 * Which row each unit sits on, row 0 closest to the thread. Two rules, both about not
 * lying: units on the same row must not touch, and a unit on a higher row must not drop
 * its leader through another unit's text.
 *
 * [xDp] is the unit's right edge and [widthDp] its measured width, so the box is
 * [x - width, x]. The design module's version assumed a centred box; that is not what a
 * right-aligned label is, and it let Maghrib and Isha print over each other on the day
 * page. The measured width and the real alignment win.
 */
fun solveAxisRows(
    xDp: List<Float>,
    widthDp: List<Float>,
    maxRows: Int = 8,
    sameRowGapDp: Float = 2.67f,
): List<Int> {
    val n = xDp.size
    if (n == 0) return emptyList()

    val rows = IntArray(n) { -1 }
    // right to left: the rightmost unit takes the bottom row, the rest climb
    val order = (0 until n).sortedByDescending { xDp[it] }
    for (i in order) {
        var r = 0
        while (r < maxRows) {
            var ok = true
            for (j in 0 until n) {
                if (rows[j] != r) continue
                val overlap = minOf(xDp[i], xDp[j]) - maxOf(xDp[i] - widthDp[i], xDp[j] - widthDp[j])
                if (overlap > -sameRowGapDp) { ok = false; break }
            }
            if (ok) {
                // the leader drops straight down at xDp[i]; it must not pass through the
                // text of a unit on a lower row
                for (j in 0 until n) {
                    if (rows[j] in 0 until r && xDp[i] > xDp[j] - widthDp[j] && xDp[i] < xDp[j]) {
                        ok = false
                        break
                    }
                }
            }
            if (ok) { rows[i] = r; break }
            r++
        }
        if (rows[i] < 0) rows[i] = (order.indexOf(i))
    }
    return rows.toList()
}

/**
 * The day's thread with its label units. Midnight at the right edge and midnight again
 * at the left, so a prayer sits at its own minute and the crowding between Maghrib and
 * Isha is visible rather than spaced away.
 */
class PrayerAxisView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var anchors: List<PrayerAnchor> = emptyList()
        set(value) { field = value; requestLayout(); invalidate() }

    var nowMinute: Int = 0
        set(value) { field = value; invalidate() }

    /** Midnight of the day the axis draws, in millis. The thread gradient is sampled from it. */
    var dayStartMillis: Long = 0L
        set(value) { field = value; invalidate() }

    var showNowDot: Boolean = true
        set(value) { field = value; invalidate() }

    var palette: RamziPalette = RamziSkyClock.now()
        set(value) { field = value; invalidate() }

    private val margin = context.dpx(RamziScaleAndroid.MARGIN)
    private val rowStep = context.dpx(RamziScaleAndroid.AXIS_LABEL_ROW_STEP)
    private val unitHeight = context.dpx(RamziScaleAndroid.AXIS_LABEL_UNIT_HEIGHT)
    private val leaderInset = context.dpx(RamziScaleAndroid.AXIS_LEADER_INSET)
    private val boxWidth = context.dpx(RamziScaleAndroid.AXIS_LABEL_WIDTH)
    private val threadThickness = context.dpx(RamziScaleAndroid.THREAD)
    private val accentDot = context.dpx(RamziScaleAndroid.ACCENT_DOT)
    private val hairline = context.dpx(RamziScaleAndroid.HAIRLINE)

    private val namePaint = textPaint(
        context, RamziScaleAndroid.SP_M2.toFloat(), RamziFonts.regular(context), palette.ink2.argb,
    )
    private val timePaint = textPaint(
        context, RamziScaleAndroid.SP_M1.toFloat(), RamziFonts.regular(context), palette.ink.argb,
    )

    private var rowCount = 1
    private val threadTop get() = rowStep * (rowCount - 1) + unitHeight + 9f
    private val axisHeight get() = threadTop + threadThickness + 12f

    private fun measureUnits(): Pair<List<Float>, List<Float>> {
        val aw = axisWidth()
        val left = margin
        val xs = anchors.map { left + aw - (it.minuteOfDay / 1440f) * aw }
        // pixels, like xs: dividing by density here mixed units and let every unit pass
        // the overlap test, which is how six labels printed on one line.
        val widths = anchors.map { a ->
            max(namePaint.measureText(a.name), timePaint.measureText(a.timeLabel))
        }
        return xs to widths
    }

    private fun rowsNow(): List<Int> {
        val (xs, widths) = measureUnits()
        return solveAxisRows(xs, widths)
    }

    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        rowCount = if (anchors.isEmpty()) 1 else (rowsNow().maxOrNull() ?: 0) + 1
        setMeasuredDimension(w, axisHeight.toInt())
    }

    private fun axisWidth(): Float = (width - 2 * margin).coerceAtLeast(1f)

    override fun onDraw(canvas: Canvas) {
        if (anchors.isEmpty()) return
        val aw = axisWidth()
        val left = margin
        // measured, not estimated: a right-aligned unit runs left from its minute, and
        // the estimated advance under-counted the Maghrib/Isha pair badly enough to print
        // them on top of each other.
        val (xs, widths) = measureUnits()
        val rows = solveAxisRows(xs, widths)

        // the thread: sampled from the sky across the whole day, hue unwrapped and clamped
        // into the accent band, so the gradient never steps and never goes warm.
        val samples = if (dayStartMillis > 0L) threadArc(dayStartMillis, 25) else anchors.map { RamziRgb(0f, 0f, 0f) }
        val positions = (0 until samples.size).map { if (samples.size == 1) 0f else it.toFloat() / (samples.size - 1) }
        val colors = samples.map { it.argb }
        if (colors.size >= 2) {
            val shader = LinearGradient(
                left, 0f, left + aw, 0f, colors.toIntArray(), positions.toFloatArray(), Shader.TileMode.CLAMP,
            )
            rulePaint.shader = shader
        } else {
            rulePaint.shader = null
            rulePaint.color = colors.firstOrNull() ?: palette.thread.argb
        }
        canvas.drawRect(left, threadTop, left + aw, threadTop + threadThickness, rulePaint)
        rulePaint.shader = null

        anchors.forEachIndexed { i, anchor ->
            val x = xs[i]
            val row = rows[i]
            val top = threadTop - 9f - unitHeight - row * rowStep

            val nameInk = if (anchor.isCurrent) palette.accent else palette.ink2
            val timeInk = if (anchor.isCurrent) palette.accent else palette.ink
            namePaint.color = nameInk.argb
            timePaint.color = timeInk.argb

            val nameBaseline = baselineFor(namePaint, top, RamziScaleAndroid.LH_M2)
            canvas.drawText(anchor.name, x, nameBaseline, namePaint)
            val timeBaseline = baselineFor(
                timePaint, top + namePaint.textSize * RamziScaleAndroid.LH_M2, RamziScaleAndroid.LH_M1,
            )
            canvas.drawText(anchor.timeLabel, x, timeBaseline, timePaint)

            val leaderHeight = (threadTop - leaderInset - (top + unitHeight)).coerceAtLeast(0f)
            rulePaint.color = palette.ink.withAlpha(if (anchor.isCurrent) 0.60f else 0.20f)
            canvas.drawRect(x - hairline / 2f, top + unitHeight, x + hairline / 2f, top + unitHeight + leaderHeight, rulePaint)
        }

        if (showNowDot) {
            val nowX = left + aw - (nowMinute / 1440f) * aw
            dotPaint.color = palette.accent.argb
            canvas.drawCircle(nowX, threadTop + threadThickness / 2f, accentDot / 2f, dotPaint)
        }
    }
}

// ------------------------------------------------------------------ the strip

/**
 * Punctuation that must never end a rendered line: a lone comma at the end of a line is
 * the defect three modules shipped independently, so the strip belongs at the renderer
 * boundary and every View here calls it.
 */
private val TRAILING_PUNCTUATION = charArrayOf('،', ',', '؛', ';', '.', ':', '-', ' ')

fun stripTrailing(text: String): String {
    var end = text.length
    while (end > 0 && TRAILING_PUNCTUATION.contains(text[end - 1])) end--
    return text.substring(0, end)
}

/** For a caller that only wants the rendered length against a step's budget. */
fun renderedLength(text: String): Int = stripTrailing(text).length

// ------------------------------------------------------------------ a row

/**
 * One line of the day's list, on the design surface: the title at the right in sans,
 * the minutes at the left in meta ink, a 1px rule under it at the token alpha. No card,
 * no pill, no fill: the rule is what separates one row from the next.
 *
 * A row that will not fit says so in the accent, which is one of the accent's three
 * jobs, and a finished row drops to a lower ink instead of a strikethrough.
 */
class RamziRowView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var title: String = ""
        set(value) { field = value; requestLayout(); invalidate() }

    var meta: String = ""
        set(value) { field = value; invalidate() }

    /** Shown in the accent under the title when the slot has no room for this row. */
    var warning: String? = null
        set(value) { field = value; requestLayout(); invalidate() }

    var done: Boolean = false
        set(value) { field = value; invalidate() }

    var palette: RamziPalette = RamziSkyClock.now()
        set(value) { field = value; invalidate() }

    private val margin = context.dpx(RamziScaleAndroid.MARGIN)
    private val ruleAlpha = RamziScaleAndroid.RULE_ALPHA
    private val hairline = context.dpx(RamziScaleAndroid.HAIRLINE)

    private val titlePaint = textPaint(
        context, RamziScaleAndroid.SP_M1.toFloat(), RamziFonts.regular(context), palette.ink.argb,
    )
    private val metaPaint = textPaint(
        context, RamziScaleAndroid.SP_M2.toFloat(), RamziFonts.regular(context), palette.metaInk.argb,
    )
    private val warnPaint = textPaint(
        context, RamziScaleAndroid.SP_M2.toFloat(), RamziFonts.regular(context), palette.accent.argb,
    ).apply { textAlign = Paint.Align.RIGHT }

    private val titleBox get() = titlePaint.textSize * RamziScaleAndroid.LH_M1
    private val warnBox get() = if (warning.isNullOrBlank()) 0f else warnPaint.textSize * RamziScaleAndroid.LH_M2
    private val rowHeight get() = context.dpx(RamziScaleAndroid.GAP_M) * 0.5f + titleBox + warnBox + hairline

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), rowHeight.toInt())
    }

    override fun onDraw(canvas: Canvas) {
        val ink = if (done) palette.ink3 else palette.ink
        titlePaint.color = ink.argb
        metaPaint.color = if (done) palette.ink3.argb else palette.metaInk.argb

        val right = width - margin
        val left = margin
        val topPad = context.dpx(RamziScaleAndroid.GAP_M) * 0.5f
        canvas.drawText(stripTrailing(title), right, baselineFor(titlePaint, topPad, RamziScaleAndroid.LH_M1), titlePaint)

        metaPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(meta, left, baselineFor(metaPaint, topPad, RamziScaleAndroid.LH_M1), metaPaint)
        metaPaint.textAlign = Paint.Align.RIGHT

        val warn = warning
        if (!warn.isNullOrBlank()) {
            warnPaint.color = if (done) palette.ink3.argb else palette.accent.argb
            canvas.drawText(warn, right, baselineFor(warnPaint, topPad + titleBox, RamziScaleAndroid.LH_M2), warnPaint)
        }

        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.ink.withAlpha(ruleAlpha) }
        canvas.drawRect(left, height - hairline, right, height.toFloat(), rule)
    }
}
