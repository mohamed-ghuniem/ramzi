package eg.masaad.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ramzi.design.android.RamziFonts
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Does the «tnum» feature (or subpixel text) move an Arabic mark? Same face, same size. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class FeatureProbeTest {

    @Test
    fun tnumAndSubpixel() {
        val ctx = RuntimeEnvironment.getApplication()
        val naskh = androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.naskh_arabic_regular)!!
        val plex = RamziFonts.semibold(ctx)
        val cases = listOf(
            "naskh tnum" to (naskh to true),
            "naskh plain" to (naskh to false),
            "plex tnum" to (plex to true),
            "plex plain" to (plex to false),
        )
        val w = 1080
        val rowH = 200
        val h = rowH * cases.size + 40
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#0B1512"))
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8E8E96"); textSize = 26f; textAlign = Paint.Align.LEFT
        }
        cases.forEachIndexed { i, (name, cfg) ->
            val y = 40 + i * rowH
            c.drawText(name, 30f, y + 20f, label)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 120f
                typeface = cfg.first
                textAlign = Paint.Align.RIGHT
                isSubpixelText = true
                letterSpacing = 0f
                if (cfg.second) fontFeatureSettings = "tnum"
            }
            c.drawText("الإعدادات", w - 30f, y + 140f, p)
        }
        FileOutputStream(File("/downloads/feature-probe.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("PROBE saved")
    }
}
