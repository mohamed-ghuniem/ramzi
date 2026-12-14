package com.ramzi.design.android

/**
 * The design is authored at 1080 px wide = 360 dp, so one design pixel is
 * density/3 device pixels. Draw with [px] and a Canvas is exact at any density.
 *
 * Type sizes are sp and go through scaledDensity like any text: a user who raises
 * the system font size must see the app grow, so never convert an sp size by hand.
 */
object RamziScaleAndroid {

    const val AUTHORED_DENSITY = 3f

    /** design px -> device px */
    fun px(designPx: Float, density: Float): Float = designPx * density / AUTHORED_DENSITY

    // the measure
    const val MARGIN = 96f
    const val BLOCK = 888f

    // movement gaps
    const val GAP_S = 24f
    const val GAP_M = 48f
    const val GAP_L = 72f
    const val GAP_XL = 96f
    const val GAP_XXL = 144f

    // the page frame
    const val STATUS_TOP = 48f
    const val RUNNING_HEAD = 190f
    const val FOOT_BAND_TOP = 1720f
    const val FOOT_BAND_BOTTOM = 2160f
    const val SAFE_BOTTOM = 230f

    // where the four surface stops sit on the page, as fractions of its height
    const val STOP_TOP = 0.00f
    const val STOP_UPPER = 0.21f
    const val STOP_LOWER = 0.47f
    const val STOP_BOTTOM = 0.80f
    const val FLOOR_MIX = 0.42f

    // rules
    const val HAIRLINE = 1f
    const val RULE_ALPHA = 0.16f
    const val SECONDARY_RULE_ALPHA = 0.09f

    // the thread and its marks
    const val THREAD = 6f
    const val THREAD_RADIUS = 3f
    const val ACCENT_DOT = 24f
    const val ACCENT_TICK_W = 4f
    const val ACCENT_TICK_H = 56f

    // the action word
    const val UNDERLINE_THICKNESS = 3f
    const val UNDERLINE_GAP = 24f


    // the axis: label units, leaders, and how far a unit may sit from its minute
    const val AXIS_LABEL_ROW_STEP = 120f
    const val AXIS_LABEL_UNIT_HEIGHT = 104f
    const val AXIS_LABEL_CLEARANCE = 128f
    const val AXIS_LABEL_WIDTH = 240f
    const val AXIS_LEADER_INSET = 8f
    const val AXIS_NAME_OFFSET = 0f
    const val AXIS_TICK_LENGTH = 24f
    /** how far the day's thread bends across the page: the sun's path, not a straight rule */
    const val AXIS_BEND = 64f
    /** 40dp of air inside the safe area, so the first and last labels are never clipped */
    const val AXIS_SAFE_PAD = 120f
    const val AXIS_TIME_OFFSET = 46f

    // sp
    const val SP_D1 = 60
    const val SP_D2 = 44
    const val SP_D3 = 30
    const val SP_H1 = 26
    const val SP_H2 = 21
    const val SP_T1 = 16
    const val SP_M1 = 13
    const val SP_M2 = 12

    // line-height ratios
    const val LH_D1 = 1.14f
    const val LH_D2 = 1.16f
    const val LH_D3 = 1.28f
    const val LH_H1 = 1.34f
    const val LH_H2 = 1.42f
    const val LH_T1 = 1.65f
    const val LH_M1 = 1.50f
    const val LH_M2 = 1.45f

    /** characters that fit the 888 px measure at each step, measured not guessed */
    const val BUDGET_D1 = 9
    const val BUDGET_D2 = 12
    const val BUDGET_D3 = 18
    const val BUDGET_H1 = 21
    const val BUDGET_H2 = 26
    const val BUDGET_T1 = 30
    const val BUDGET_M1 = 37
    const val BUDGET_M2 = 40

    /** Arabic letter spacing breaks the joins. Zero at every step, always. */
    const val TRACKING = 0f
}
