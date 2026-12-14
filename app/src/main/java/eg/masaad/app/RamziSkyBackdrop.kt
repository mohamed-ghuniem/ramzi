package com.ramzi.design.android

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * The page surface: the four sky stops at the fractions the tokens give them, top to
 * bottom, with the surface's own colour taken 42% toward black at the foot of the page.
 *
 * It is a Drawable rather than a GradientDrawable because GradientDrawable spreads its
 * colours evenly and the design puts the stops at 0, 0.21, 0.47 and 0.80. A View draws
 * this as its background, so every ink level the palette computed against
 * [RamziPalette.bottom] is actually drawn on that colour.
 */
class SkyDrawable(palette: RamziPalette) : Drawable() {

    var palette: RamziPalette = palette
        private set

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grain: android.graphics.Bitmap by lazy { noiseTile(64) }
    private var grainShader: android.graphics.BitmapShader? = null
    private var shader: Shader? = null
    private val bounds = Rect()

    private fun rebuild() {
        if (bounds.width() <= 0 || bounds.height() <= 0) return
        // OKLab ramp, 64 samples, stops placed by the sun: no grey middle, no banding,
        // and the brightness sits where the light actually is.
        val (colors, positions) = skyRamp(palette, 64)
        shader = LinearGradient(
            0f, 0f, 0f, bounds.height().toFloat(),
            colors, positions,
            Shader.TileMode.CLAMP,
        )
        paint.shader = shader
        grainShader = android.graphics.BitmapShader(grain, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        grainPaint.shader = grainShader
        grainPaint.alpha = 18
    }

    override fun onBoundsChange(bounds: Rect) {
        this.bounds.set(bounds)
        rebuild()
        invalidateSelf()
    }

    fun update(next: RamziPalette) {
        palette = next
        rebuild()
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        if (shader == null) rebuild()
        canvas.drawRect(bounds, paint)
        // حبيبات دقيقة على 7% شفافية: التدرّج الغامق من غيرها بيطلع شرايط
        canvas.drawRect(bounds, grainPaint)
    }

    /** A 64px tile of very faint noise, generated once, tiled over the gradient. */
    private fun noiseTile(size: Int): android.graphics.Bitmap {
        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val rnd = java.util.Random(7L)
        val px = IntArray(size * size)
        for (i in px.indices) {
            val v = rnd.nextInt(256)
            px[i] = (0x12 shl 24) or (v shl 16) or (v shl 8) or v
        }
        bmp.setPixels(px, 0, size, 0, 0, size, size)
        return bmp
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
