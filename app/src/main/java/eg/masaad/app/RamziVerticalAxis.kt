package com.ramzi.design.android

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.min

/**
 * The day's spine, down the page.
 *
 * The thread is not a straight rule: its bend is the sun's own path at this latitude, so
 * the shape of the day on screen is the shape of his sky. Midnight is at the top, the next
 * midnight at the foot, and every prayer sits at its own minute with a tick that reaches
 * its label.
 *
 * The now dot crawls: its position comes from the minute and the second, it is animated
 * between them, and its glow is sized by the sun's altitude, wide at noon and tight at
 * night. The current prayer is the only thing in the accent.
 */
class VerticalPrayerAxisView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    var anchors: List<PrayerAnchor> = emptyList()
        set(value) { field = value; invalidate() }

    /** Minutes since midnight, fractional: seconds are part of the position, not rounded away. */
    var nowMinuteFloat: Float = 0f
        set(value) { field = value; invalidate() }

    var palette: RamziPalette = RamziSkyClock.now()
        set(value) { field = value; invalidate() }

    var dayStartMillis: Long = 0L

    /** 48dp at the head's edge, in device px, scaled with the page width. */
    private fun px1080(v: Float): Float = v * width / 1080f

    private val margin get() = px1080(144f)
    private val hairline = context.dpx(RamziScaleAndroid.HAIRLINE)
    private val tickLength = context.dpx(RamziScaleAndroid.AXIS_TICK_LENGTH)
    private val accentDot = context.dpx(RamziScaleAndroid.ACCENT_DOT)

    private val namePaint = textPaint(
        context, RamziScaleAndroid.SP_M2.toFloat(), RamziFonts.regular(context), palette.ink2.argb,
    ).apply { textAlign = Paint.Align.RIGHT }

    private val timePaint = textPaint(
        context, RamziScaleAndroid.SP_M1.toFloat(), RamziFonts.regular(context), palette.ink.argb,
    ).apply { textAlign = Paint.Align.RIGHT }

    private val threadPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpx(RamziScaleAndroid.THREAD)
        strokeCap = Paint.Cap.ROUND
    }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = hairline
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** The thread's x at a minute: the sun's altitude bends it, so noon bows the other way. */
    /**
     * The label column is measured from the fonts, not assumed: the widest of the six
     * (time + gap + name) at the current text scale. The thread may never enter it, so
     * its x is clamped to the column's left edge less 26px, whatever the bend wants.
     */
    private fun labelColumnLeft(): Float {
        val widest = anchors.maxOfOrNull { a ->
            timePaint.measureText(a.timeLabel) + px1080(24f) + namePaint.measureText(a.name)
        } ?: 0f
        return width - margin - widest
    }

    private fun threadXAt(minute: Float, widthPx: Float): Float {
        val (first, span) = span()
        val t = ((minute - first) / span).coerceIn(0f, 1f)
        // BEND = min(130, 175 * sin(|altitude|)) at 1080 wide: the sun's arc, both sides of noon
        val altitude = solarAltitudeDegrees(
            dayStartMillis + (minute * 60_000L).toLong(), 30.4204, 31.5739,
        ).toFloat()
        val bend = min(px1080(130f), px1080(175f) * abs(sin(altitude * Math.PI / 180.0)).toFloat())
        val base = px1080(520f)
        val x = base + bend * sin(t * Math.PI).toFloat()
        return min(x, labelColumnLeft() - px1080(26f))
    }

    /** The axis spans the day's prayers, not the clock: the long الشروق to الظهر gap stays real. */
    private fun span(): Pair<Float, Float> {
        if (anchors.isEmpty()) return 0f to 1440f
        val first = anchors.minOf { it.minuteOfDay }.toFloat()
        val last = anchors.maxOf { it.minuteOfDay }.toFloat()
        return first to (last - first).coerceAtLeast(1f)
    }

    private fun yFor(minute: Float): Float {
        val (first, span) = span()
        // inset top and bottom so the first and last labels sit inside the page instead of
        // being clipped by its edge
        val pad = context.dpx(RamziScaleAndroid.AXIS_SAFE_PAD)
        val usable = (height - pad * 2).coerceAtLeast(1f)
        return pad + ((minute - first) / span).coerceIn(0f, 1f) * usable
    }

    override fun onDraw(canvas: Canvas) {
        if (height <= 0) return
        val w = width.toFloat()

        // the thread: a quadratic bend whose offset is the sun's altitude, coloured point by
        // point from the surface's top colour to its bottom colour, not one flat stroke
        val (firstMinute, spanMinutes) = span()
        val steps = 64
        var prevX = threadXAt(firstMinute, w)
        var prevY = 0f
        for (i in 1..steps) {
            val t = i.toFloat() / steps
            val m = firstMinute + spanMinutes * t
            val x = threadXAt(m, w)
            val y = context.dpx(RamziScaleAndroid.AXIS_SAFE_PAD) +
                (height - context.dpx(RamziScaleAndroid.AXIS_SAFE_PAD) * 2f) * t
            // الخيط بيتلوّن بنفس دالة لون اليوم: كل نقطة على طوله لون ساعتها
            threadPaint.color = threadColorFor(
                solarAltitudeDegrees(
                    dayStartMillis + (m * 60_000L).toLong(), 30.4204, 31.5739,
                ).toFloat(),
            ).argb
            canvas.drawLine(prevX, prevY, x, y, threadPaint)
            prevX = x
            prevY = y
        }

        // the prayers: the tick stays on the exact minute, the label steps off it only when
        // it has to, and a leader joins the two so the eye never has to guess which minute
        // a label belongs to. Two prayers an hour and a half apart cannot both hold a
        // two-line label at their true heights, and printing them on top of each other is
        // a lie about the day.
        val blockHeight = namePaint.textSize * RamziScaleAndroid.LH_M2 +
            timePaint.textSize * RamziScaleAndroid.LH_M1 + context.sp(4f)
        val ordered = anchors.sortedBy { it.minuteOfDay }
        val labelYs = FloatArray(ordered.size)
        ordered.forEachIndexed { i, a ->
            var y = yFor(a.minuteOfDay.toFloat())
            if (i > 0) y = max(y, labelYs[i - 1] + blockHeight)
            labelYs[i] = min(y, height - blockHeight * 0.5f)
        }
        ordered.forEachIndexed { i, anchor ->
            val trueY = yFor(anchor.minuteOfDay.toFloat())
            val labelY = labelYs[i]
            val x = threadXAt(anchor.minuteOfDay.toFloat(), w)
            val leaderX = x + tickLength
            tickPaint.color = if (anchor.isCurrent) palette.accent.argb else palette.ink.withAlpha(0.35f)
            canvas.drawLine(x, trueY, leaderX, trueY, tickPaint)
            if (abs(labelY - trueY) > 1f) {
                canvas.drawLine(leaderX, trueY, leaderX, labelY, tickPaint)
            }
            canvas.drawLine(leaderX, labelY, leaderX + tickLength, labelY, tickPaint)

            if (anchor.isCurrent) {
                // بلوم مش هايلايت: الضوء بيطلع من تحت السطح مش دهان فوقه
                val bloomRadius = context.dpx(200f)
                dotPaint.shader = RadialGradient(
                    w - margin - px1080(60f), labelY, bloomRadius,
                    intArrayOf(palette.accent.withAlpha(0.06f), palette.accent.withAlpha(0f)),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawCircle(w - margin - px1080(60f), labelY, bloomRadius, dotPaint)
                dotPaint.shader = null
            }
            val ink = if (anchor.isCurrent) palette.accent else palette.ink3
            namePaint.color = ink.argb
            timePaint.color = if (anchor.isCurrent) palette.accent.argb else palette.ink.argb
            val labelRight = w - margin
            val labelBaseline = labelY + namePaint.textSize * 0.35f
            // الوقت قبل الاسم على نفس السطر، والاتنين على هامش العنوان
            val timeWidth = timePaint.measureText(anchor.timeLabel)
            canvas.drawText(anchor.name, labelRight, labelBaseline, namePaint)
            canvas.drawText(anchor.timeLabel, labelRight - namePaint.measureText(anchor.name) - context.dpx(24f), labelBaseline, timePaint)
        }

        // the now dot, with a glow whose size follows the sun's altitude
        val nowY = yFor(nowMinuteFloat)
        val nowX = threadXAt(nowMinuteFloat, w)
        val altitude = skyForAltitude(
            solarAltitudeDegrees(
                dayStartMillis + (nowMinuteFloat * 60_000L).toLong(), 30.4204, 31.5739,
            ).toFloat(),
        ).altitude
        val glowScale = 1f + (altitude.coerceIn(-18f, 90f) + 18f) / 108f * 1.6f
        val glowRadius = context.dpx(60f) * 3f * glowScale
        dotPaint.shader = RadialGradient(
            nowX, nowY, glowRadius,
            intArrayOf(palette.accent.withAlpha(0.35f), palette.accent.withAlpha(0f)),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(nowX, nowY, glowRadius, dotPaint)
        dotPaint.shader = null
        dotPaint.color = palette.accent.argb
        // نقطة نور، مش كورة: القرص صغير والهالة هي اللي شغالة
        canvas.drawCircle(nowX, nowY, context.dpx(16f), dotPaint)
    }

    /**
     * The dot drifts: one animation tick per frame, position from the wall clock, so the
     * eye reads a crawl rather than a jump at the prayer boundary.
     */
    fun startCrawling(nowProvider: () -> Float) {
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = 1000L
        anim.repeatCount = ValueAnimator.INFINITE
        anim.addUpdateListener {
            nowMinuteFloat = nowProvider()
        }
        anim.start()
    }
}
