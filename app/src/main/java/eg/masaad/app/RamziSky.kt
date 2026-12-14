package com.ramzi.design.android

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * The surface is the sky, ported to plain Kotlin so a View can draw it.
 *
 * Given an instant it returns the four surface stops, the three ink levels and the
 * accent. Two rules live here rather than in a note:
 *
 *  - the accent is the sky itself at its deepest: same hue as the surface, the far end
 *    of its chroma, and the lowest lightness that still clears 5:1 against the surface.
 *    Its hue never leaves 120..300, so there is no red, no orange, no amber and no
 *    yellow anywhere in the app, at any hour.
 *  - meta ink steps up from ink3 to ink2 wherever ink3 would fall under 4.5:1 against
 *    the lightest point of the surface.
 *
 * No Compose, no androidx: this file is arithmetic and ints.
 */
data class RamziRgb(val r: Float, val g: Float, val b: Float) {

    /** 0xAARRGGBB, what Canvas and Paint want. */
    val argb: Int
        get() = (0xFF shl 24) or
            ((r.coerceIn(0f, 1f) * 255f).toInt() shl 16) or
            ((g.coerceIn(0f, 1f) * 255f).toInt() shl 8) or
            ((b.coerceIn(0f, 1f) * 255f).toInt())

    /** The same colour at a given alpha, 0..1. */
    fun withAlpha(alpha: Float): Int =
        ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24) or (argb and 0x00FFFFFF)

    /** Mixed toward black by [fraction], for the floor of the page. */
    fun darkened(fraction: Float): RamziRgb =
        RamziRgb(r * (1f - fraction), g * (1f - fraction), b * (1f - fraction))
}

data class RamziPalette(
    val top: RamziRgb,
    val upper: RamziRgb,
    val lower: RamziRgb,
    val bottom: RamziRgb,
    val ink: RamziRgb,
    val ink2: RamziRgb,
    val ink3: RamziRgb,
    /** the deepest colour of the hour: the current anchor, the action word, the now dot */
    val accent: RamziRgb,
    val thread: RamziRgb,
    val altitude: Float,
    val accentHue: Float,
    val accentLightness: Float,
) {
    /** the rule, not a note: ink3 steps up to ink2 wherever it would fall under 4.5:1 */
    val metaInk: RamziRgb get() = if (contrast(ink3, bottom) < 4.5f) ink2 else ink3

    val inkContrast: Float get() = contrast(ink, bottom)
    val ink2Contrast: Float get() = contrast(ink2, bottom)
    val ink3Contrast: Float get() = contrast(ink3, bottom)
    val accentContrast: Float get() = contrast(accent, bottom)

    /** The four stops in draw order, for a LinearGradient. */
    val stops: Array<RamziRgb> get() = arrayOf(top, upper, lower, bottom)
}

// ---------------------------------------------------------------- the sun

private const val DEG = PI / 180.0

/** NOAA low-precision solar position. Returns the altitude in degrees. */
fun solarAltitudeDegrees(epochMillis: Long, latitude: Double, longitude: Double): Double {
    val jd = epochMillis / 86400000.0 + 2440587.5
    val n = jd - 2451545.0
    val l = (280.460 + 0.9856474 * n) % 360.0
    val g = (357.528 + 0.9856003 * n) % 360.0 * DEG
    val lambda = (l + 1.915 * sin(g) + 0.020 * sin(2 * g)) % 360.0 * DEG
    val eps = (23.439 - 0.0000004 * n) * DEG
    val ra = atan2(cos(eps) * sin(lambda), cos(lambda))
    val dec = asin(sin(eps) * sin(lambda))
    val gmst = (18.697374558 + 24.06570982441908 * n) % 24.0
    val lst = (gmst * 15 + longitude) % 360.0 * DEG
    val h = lst - ra
    val phi = latitude * DEG
    val alt = asin(sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(h))
    return alt / DEG
}

// ---------------------------------------------------------------- OKLCH -> sRGB

private fun oklabToLinear(l: Double, a: Double, b: Double): DoubleArray {
    val l_ = l + 0.3963377774 * a + 0.2158037573 * b
    val m_ = l - 0.1055613458 * a - 0.0638541728 * b
    val s_ = l - 0.0894841775 * a - 1.2914855480 * b
    val lc = l_ * l_ * l_
    val mc = m_ * m_ * m_
    val sc = s_ * s_ * s_
    return doubleArrayOf(
        4.0767416621 * lc - 3.3077115913 * mc + 0.2309699292 * sc,
        -1.2684380046 * lc + 2.6097574011 * mc - 0.3413193965 * sc,
        -0.0041960863 * lc - 0.7034186147 * mc + 1.7076147010 * sc,
    )
}

private fun linearToSrgb(c: Double): Double =
    if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1.0 / 2.4) - 0.055

private fun inGamut(rgb: DoubleArray): Boolean =
    rgb[0] >= -1e-4 && rgb[0] <= 1.0001 && rgb[1] >= -1e-4 && rgb[1] <= 1.0001 &&
        rgb[2] >= -1e-4 && rgb[2] <= 1.0001

/** OKLCH to sRGB, chroma reduced until the colour fits the gamut. */
internal fun oklch(l: Double, chromaIn: Double, hueDegrees: Double): RamziRgb {
    var chroma = chromaIn
    var lin = oklabToLinear(l, chroma * cos(hueDegrees * DEG), chroma * sin(hueDegrees * DEG))
    while (chroma > 0.0 && !inGamut(lin)) {
        chroma -= 0.002
        lin = oklabToLinear(l, chroma * cos(hueDegrees * DEG), chroma * sin(hueDegrees * DEG))
    }
    return RamziRgb(
        linearToSrgb(lin[0].coerceIn(0.0, 1.0)).toFloat(),
        linearToSrgb(lin[1].coerceIn(0.0, 1.0)).toFloat(),
        linearToSrgb(lin[2].coerceIn(0.0, 1.0)).toFloat(),
    )
}

// ---------------------------------------------------------------- the anchor tables

/** Hue by solar altitude. 168 at noon, 232 at the horizon, 276 at dusk, 252 at night. */
private val ACCENT_HUE = listOf(
    90f to 168f, 45f to 168f, 25f to 175f, 15f to 186f, 8f to 200f,
    4f to 214f, 0f to 232f, -4f to 248f, -8f to 262f, -14f to 276f, -20f to 282f,
    -30f to 270f, -40f to 252f,
)
private val HORIZON_CHR = listOf(
    90f to 0.040f, 30f to 0.048f, 12f to 0.055f, 6f to 0.078f, 3f to 0.098f,
    0f to 0.112f, -2f to 0.112f, -5f to 0.100f, -8f to 0.086f, -12f to 0.062f,
    -16f to 0.048f, -20f to 0.040f, -40f to 0.030f,
)
private val HORIZON_L = listOf(
    90f to 30.0f, 45f to 28.5f, 20f to 25.5f, 8f to 23.0f, 3f to 21.4f,
    0f to 19.8f, -3f to 16.2f, -6f to 13.4f, -10f to 11.4f, -14f to 10.2f,
    -20f to 11.6f, -40f to 11.0f,
)
private val ZEN_CHR = listOf(
    90f to 0.050f, 20f to 0.048f, 5f to 0.046f, 0f to 0.044f, -5f to 0.040f,
    -12f to 0.034f, -20f to 0.030f, -40f to 0.026f,
)

internal fun interp(x: Float, points: List<Pair<Float, Float>>): Float {
    val p = points.sortedBy { it.first }
    if (x <= p.first().first) return p.first().second
    if (x >= p.last().first) return p.last().second
    for (i in 0 until p.size - 1) {
        if (x >= p[i].first && x <= p[i + 1].first) {
            val t = (x - p[i].first) / (p[i + 1].first - p[i].first)
            return p[i].second + (p[i + 1].second - p[i].second) * t
        }
    }
    return p.last().second
}

/** Interpolate a hue along the shorter arc. */
internal fun hueInterp(x: Float, points: List<Pair<Float, Float>>): Float {
    val p = points.sortedBy { it.first }
    if (x <= p.first().first) return p.first().second
    if (x >= p.last().first) return p.last().second
    for (i in 0 until p.size - 1) {
        if (x >= p[i].first && x <= p[i + 1].first) {
            val t = (x - p[i].first) / (p[i + 1].first - p[i].first)
            val d = ((p[i + 1].second - p[i].second + 180f) % 360f + 360f) % 360f - 180f
            return ((p[i].second + d * t) % 360f + 360f) % 360f
        }
    }
    return p.last().second
}

// ---------------------------------------------------------------- the accent

/** The accent may only sit in this arc. Nothing in 0..90, ever. */
const val ACCENT_HUE_MIN = 120f
const val ACCENT_HUE_MAX = 300f

/**
 * The chroma of the accent. 0.22 read as a saturated royal blue at dusk, the brightest
 * thing on a near-black page; 0.12 lands the same hue in the violet family he approved.
 * The lightness search still holds the contrast, so the accent simply gets lighter.
 */
const val ACCENT_CHROMA = 0.12f

/** The accent is held at the lowest lightness that clears this against the surface. */
const val ACCENT_CONTRAST = 5.0f

fun accentHueFor(altitude: Float): Float = hueInterp(altitude, ACCENT_HUE)

/**
 * The deepest colour of the hour. Same hue as the surface, chroma at the far end, and
 * the lightness binary-searched for the first value that reaches [ACCENT_CONTRAST]
 * against [bottom]. The number is derived, not chosen.
 */
fun deepestAccent(altitude: Float, bottom: RamziRgb): Triple<RamziRgb, Float, Float> {
    val hue = accentHueFor(altitude)
    var lo = 0.35f
    var hi = 0.92f
    repeat(22) {
        val mid = (lo + hi) / 2f
        val c = oklch(mid.toDouble(), ACCENT_CHROMA.toDouble(), hue.toDouble())
        if (contrast(c, bottom) < ACCENT_CONTRAST) lo = mid else hi = mid
    }
    return Triple(oklch(hi.toDouble(), ACCENT_CHROMA.toDouble(), hue.toDouble()), hue, hi)
}

// ---------------------------------------------------------------- the thread

/** The thread's lightness and chroma: one colour at every hour, only the hue moves. */
const val THREAD_LIGHTNESS = 0.620
const val THREAD_CHROMA = 0.100

/**
 * The thread's hue: the sky's own hue along the shorter arc, clamped into the accent
 * band. The clamp is what stops a warm Maghrib sky turning the thread amber, and the
 * arc is what stops a straight interpolation jumping 191 degrees across the day.
 */
fun threadHueFor(altitude: Float): Float =
    accentHueFor(altitude).coerceIn(ACCENT_HUE_MIN, ACCENT_HUE_MAX)

/** The thread colour for one solar altitude. */
fun threadColorFor(altitude: Float): RamziRgb =
    oklch(THREAD_LIGHTNESS, THREAD_CHROMA, threadHueFor(altitude).toDouble())

/**
 * The thread across a whole day, sampled [samples] times from [startMillis] over 24
 * hours.
 *
 * Two things are enforced here rather than hoped for. The hue is unwrapped along the
 * shorter arc and clamped into the accent band, so the thread cannot go warm when the
 * sky at Maghrib does. And the hue's rate of change is slew-limited to
 * [THREAD_MAX_HUE_DEGREES_PER_HOUR], so the gradient never carries a visible step: the
 * raw table moves about 30 degrees an hour at dawn, which is a jump, not a blend.
 */
const val THREAD_MAX_HUE_DEGREES_PER_HOUR = 20f

fun threadArc(startMillis: Long, samples: Int = 25): List<RamziRgb> {
    val n = samples.coerceAtLeast(2)
    val hourMs = 3_600_000.0
    val stepMs = 86_400_000L / (n - 1)

    // fine pass: one sample every fine step, hue rate limited per fine step
    val finePerStep = 8
    val fineCount = (n - 1) * finePerStep + 1
    val fineStepHours = (stepMs / finePerStep) / hourMs
    val maxDelta = THREAD_MAX_HUE_DEGREES_PER_HOUR * fineStepHours.toFloat()

    val hues = FloatArray(fineCount)
    var prev = Float.NaN
    for (i in 0 until fineCount) {
        val t = startMillis + i.toLong() * (stepMs / finePerStep)
        val raw = threadHueFor(solarAltitudeDegrees(t, 30.4204, 31.5739).toFloat())
        hues[i] = if (prev.isNaN()) raw else {
            val d = ((raw - prev + 540f) % 360f) - 180f
            (prev + d.coerceIn(-maxDelta, maxDelta)).coerceIn(ACCENT_HUE_MIN, ACCENT_HUE_MAX)
        }
        prev = hues[i]
    }

    return (0 until n).map { k ->
        oklch(THREAD_LIGHTNESS, THREAD_CHROMA, hues[k * finePerStep].toDouble())
    }
}

// ---------------------------------------------------------------- the palette

/** The palette for one instant. The sun is computed in UTC; the caller owns the offset. */
fun skyAt(
    epochMillis: Long,
    utcOffsetMinutes: Int,
    latitude: Double = 30.4204,
    longitude: Double = 31.5739,
): RamziPalette {
    val altitude = solarAltitudeDegrees(epochMillis, latitude, longitude).toFloat()
    return skyForAltitude(altitude)
}

/** The palette for a solar altitude in degrees. */
fun skyForAltitude(altitude: Float): RamziPalette {
    val h = altitude
    val arcHue = accentHueFor(h)
    val horizonChroma = interp(h, HORIZON_CHR)
    val horizonL = interp(h, HORIZON_L)

    // Floor: a night surface is deep, not black. Without this the page measures 0..14 in
    // RGB after dark and reads as a dead screen instead of a night sky.
    val horizonFloor = max(horizonL, 18.0f)
    val zenithL = max(horizonFloor * 0.50f + 1.6f, 10.0f)
    val zenithHue = (arcHue + 16f) % 360f
    val zenithChroma = interp(h, ZEN_CHR)

    val glow = max(0f, 1f - abs(h - 0.5f) / 9f)
    val horizonLGlow = min(horizonL + 7.0f * glow, 34.0f)
    val horizonChromaGlow = min(horizonChroma + 0.024f * glow, 0.140f)

    val glowFloor = max(horizonLGlow, horizonFloor)
    val upperL = zenithL + 0.25f * (glowFloor - zenithL)
    val lowerL = zenithL + 0.62f * (glowFloor - zenithL)
    val inkHue = (arcHue + 20f) % 360f

    val bottom = oklch(glowFloor / 100.0, horizonChromaGlow.toDouble(), arcHue.toDouble())
    val (accent, accentHue, accentL) = deepestAccent(h, bottom)

    return RamziPalette(
        top = oklch(zenithL / 100.0, zenithChroma.toDouble(), zenithHue.toDouble()),
        upper = oklch(upperL / 100.0, 0.046, ((arcHue + 8f) % 360f).toDouble()),
        lower = oklch(lowerL / 100.0, 0.072, ((arcHue - 8f + 360f) % 360f).toDouble()),
        bottom = bottom,
        ink = oklch(0.945, 0.008, inkHue.toDouble()),
        ink2 = oklch(0.760, 0.010, inkHue.toDouble()),
        ink3 = oklch(0.645, 0.010, inkHue.toDouble()),
        accent = accent,
        thread = threadColorFor(h),
        altitude = h,
        accentHue = accentHue,
        accentLightness = accentL,
    )
}

// ---------------------------------------------------------------- contrast

private fun channelToLinear(c: Float): Double {
    val v = c.toDouble()
    return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
}

fun relativeLuminance(color: RamziRgb): Float {
    val r = channelToLinear(color.r)
    val g = channelToLinear(color.g)
    val b = channelToLinear(color.b)
    return (0.2126 * r + 0.7152 * g + 0.0722 * b).toFloat()
}

fun contrast(a: RamziRgb, b: RamziRgb): Float {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}


// ---------------------------------------------------------------- the ramp

/**
 * sRGB to OKLab, so two colours can be blended without passing through grey. A straight
 * RGB gradient loses its chroma in the middle, which is why most dark gradients look
 * muddy where they should be alive.
 */
fun oklabOf(c: RamziRgb): DoubleArray {
    fun lin(v: Float): Double {
        val d = v.toDouble()
        return if (d <= 0.04045) d / 12.92 else ((d + 0.055) / 1.055).pow(2.4)
    }
    val r = lin(c.r)
    val g = lin(c.g)
    val b = lin(c.b)
    val l = (0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b).pow(1.0 / 3.0)
    val m = (0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b).pow(1.0 / 3.0)
    val s2 = (0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b).pow(1.0 / 3.0)
    return doubleArrayOf(
        0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s2,
        1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s2,
        0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s2,
    )
}

private fun oklabToRgb(lab: DoubleArray): RamziRgb {
    val l_ = lab[0] + 0.3963377774 * lab[1] + 0.2158037573 * lab[2]
    val m_ = lab[0] - 0.1055613458 * lab[1] - 0.0638541728 * lab[2]
    val s_ = lab[0] - 0.0894841775 * lab[1] - 1.2914855480 * lab[2]
    val lc = l_ * l_ * l_
    val mc = m_ * m_ * m_
    val sc = s_ * s_ * s_
    val r = 4.0767416621 * lc - 3.3077115913 * mc + 0.2309699292 * sc
    val g = -1.2684380046 * lc + 2.6097574011 * mc - 0.3413193965 * sc
    val b = -0.0041960863 * lc - 0.7034186147 * mc + 1.7076147010 * sc
    return RamziRgb(
        linearToSrgb(r.coerceIn(0.0, 1.0)).toFloat(),
        linearToSrgb(g.coerceIn(0.0, 1.0)).toFloat(),
        linearToSrgb(b.coerceIn(0.0, 1.0)).toFloat(),
    )
}

/** Blend two colours through OKLab: chroma survives the middle of the ramp. */
fun oklabLerp(a: RamziRgb, b: RamziRgb, t: Float): RamziRgb {
    val la = oklabOf(a)
    val lb = oklabOf(b)
    val k = t.coerceIn(0f, 1f).toDouble()
    return oklabToRgb(doubleArrayOf(
        la[0] + (lb[0] - la[0]) * k,
        la[1] + (lb[1] - la[1]) * k,
        la[2] + (lb[2] - la[2]) * k,
    ))
}

/**
 * Where the surface's stops sit, given the sun. The horizon is the brightest part of a
 * sky and it moves: at noon the light sits high on the page, at dusk it collapses to the
 * bottom edge. The four stops are placed by the sun, not by even geometry.
 */
fun horizonFractionFor(altitude: Float): Float =
    (0.82f - 0.47f * (altitude / 60f).coerceIn(0f, 1f)).coerceIn(0.30f, 0.90f)

/**
 * The page's gradient, sampled in OKLab at [samples] points across the height. Returns
 * colours and their positions: one shader, no banding, no grey middle, and a hue that
 * turns from the zenith to the horizon because the four stops are not one hue.
 */
fun skyRamp(palette: RamziPalette, samples: Int = 64): Pair<IntArray, FloatArray> {
    val floor = palette.bottom.darkened(RamziScaleAndroid.FLOOR_MIX)
    val horizon = horizonFractionFor(palette.altitude)
    val fractions = floatArrayOf(0f, horizon * 0.28f, horizon * 0.66f, horizon, 1f)
    val colors = arrayOf(palette.top, palette.upper, palette.lower, palette.bottom, floor)
    val n = samples.coerceAtLeast(8)
    val out = IntArray(n)
    val pos = FloatArray(n)
    for (i in 0 until n) {
        val t = i.toFloat() / (n - 1)
        pos[i] = t
        var seg = 0
        while (seg < fractions.size - 2 && t > fractions[seg + 1]) seg++
        val span = (fractions[seg + 1] - fractions[seg]).coerceAtLeast(1e-4f)
        val k = ((t - fractions[seg]) / span).coerceIn(0f, 1f)
        out[i] = oklabLerp(colors[seg], colors[seg + 1], k).argb
    }
    return out to pos
}
