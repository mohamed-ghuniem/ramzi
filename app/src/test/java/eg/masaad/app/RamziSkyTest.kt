package eg.masaad.app

import com.ramzi.design.android.ACCENT_HUE_MAX
import com.ramzi.design.android.ACCENT_HUE_MIN
import com.ramzi.design.android.RamziRgb
import com.ramzi.design.android.contrast
import com.ramzi.design.android.skyAt
import com.ramzi.design.android.threadArc
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/** Prints the accent's HSL hue at the seven instants the parent named, and checks the band. */
class RamziSkyTest {

    private fun hslHue(c: RamziRgb): Float {
        val mx = max(c.r, max(c.g, c.b))
        val mn = min(c.r, min(c.g, c.b))
        val d = mx - mn
        if (d < 1e-6f) return 0f
        val h = when (mx) {
            c.r -> 60f * (((c.g - c.b) / d) % 6f)
            c.g -> 60f * (((c.b - c.r) / d) + 2f)
            else -> 60f * (((c.r - c.g) / d) + 4f)
        }
        return ((h % 360f) + 360f) % 360f
    }

    private fun hex(c: RamziRgb): String = String.format("#%06X", c.argb and 0xFFFFFF)

    @Test
    fun accentHueStaysInTheBand() {
        val instants = listOf(
            "2026-01-15 07:30" to 1768455000000L,
            "2026-03-18 12:00" to 1773828000000L,
            "2026-06-21 05:00" to 1782007200000L,
            "2026-06-21 12:00" to 1782032400000L,
            "2026-09-23 06:30" to 1790134200000L,
            "2026-12-21 07:00" to 1797829200000L,
            "2026-12-21 16:45" to 1797864300000L,
        )
        var bad = 0
        for ((label, ms) in instants) {
            val p = skyAt(ms, 0)
            val hue = hslHue(p.accent)
            val bottomHue = hslHue(p.bottom)
            println("SKY " + label + " altitude=" + String.format("%.2f", p.altitude) +
                " accent=" + hex(p.accent) + " hue=" + String.format("%.1f", hue) +
                " bottom=" + hex(p.bottom) + " bottomHue=" + String.format("%.1f", bottomHue) +
                " accentContrast=" + String.format("%.2f", contrast(p.accent, p.bottom)) +
                " metaInk=" + hex(p.metaInk))
            if (hue < ACCENT_HUE_MIN || hue > ACCENT_HUE_MAX) bad++
            if (bottomHue < ACCENT_HUE_MIN || bottomHue > ACCENT_HUE_MAX) bad++
            assertTrue("accent contrast below 5:1 at " + label, contrast(p.accent, p.bottom) >= 5.0f)
        }
        assertTrue("accents outside 120..300: " + bad, bad == 0)
    }

    @Test
    fun threadStaysInTheBandWithoutSteps() {
        val dayStart = 1773792000000L
        val samples = threadArc(dayStart, 25)
        var prev = -1f
        var worst = 0f
        var out = 0
        samples.forEachIndexed { i, c ->
            val hue = hslHue(c)
            val step = if (prev < 0f) 0f else kotlin.math.abs(hue - prev)
            if (step > worst) worst = step
            if (hue < ACCENT_HUE_MIN || hue > ACCENT_HUE_MAX) out++
            println("THREAD " + String.format("%02d:00", i) + " hex=" + hex(c) + " hue=" + String.format("%.1f", hue) +
                " step=" + String.format("%.1f", step))
            prev = hue
        }
        assertTrue("thread hues outside 120..300: " + out, out == 0)
        assertTrue("thread step too large: " + worst, worst <= 20f)
    }
}
