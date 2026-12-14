package eg.masaad.app.ui

import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * توكنز الحركة الواحدة. كل حاجة بتتحرك في التطبيق بتاخد نفس النبرة من هنا:
 * نفس الستيفنس ونفس التخميد، فالحركة بتحس إنها من نفس الإيد.
 */
object Motion {

    /** دوسة: سريعة، بترد على الإيد في نفس اللحظة. */
    const val STIFF_SNAPPY = 1400f
    const val DAMP_SNAPPY = 0.74f

    /** استقرار: السحب، البانل، أي حاجة بتسيب مكانها. */
    const val STIFF_SETTLE = 520f
    const val DAMP_SETTLE = 0.84f

    /** نَفَس: العدّاد والقوس، حركة بطيئة مريحة. */
    const val STIFF_SOFT = 240f
    const val DAMP_SOFT = 0.90f

    const val DUR_QUICK = 140L
    const val DUR_BASE = 220L
    const val DUR_SLOW = 320L

    fun <T> of(
        target: T,
        prop: FloatPropertyCompat<T>,
        stiffness: Float = STIFF_SETTLE,
        damping: Float = DAMP_SETTLE
    ): SpringAnimation = SpringAnimation(target, prop).apply {
        spring = SpringForce().apply {
            this.stiffness = stiffness
            this.dampingRatio = damping
        }
        minimumVisibleChange = DynamicAnimation.MIN_VISIBLE_CHANGE_PIXELS
    }
}
