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

/**
 * «الإعدادات» at display size, in four settings, to find out whether the hamza defect is the
 * face's own shaping, a fallback glyph, or the shaping path.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class HamzaDiagnosisTest {

    @Test
    fun theHamzaAtDisplaySize() {
        val ctx = RuntimeEnvironment.getApplication()
        val w = 1080
        val h = 900
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#0B1512"))

        data class Case(val label: String, val text: String, val sp: Float, val naskh: Boolean)

        val cases = listOf(
            Case("naskh 44  الإعدادات", "الإعدادات", 44f, true),
            Case("naskh 44  اعدادات (no hamza)", "اعدادات", 44f, true),
            Case("plex 44  الإعدادات", "الإعدادات", 44f, false),
            Case("naskh 30  الإعدادات", "الإعدادات", 30f, true),
            Case("naskh 44  إبراهيم", "إبراهيم", 44f, true),
        )

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A5A5AC")
            textSize = 30f
            textAlign = Paint.Align.LEFT
        }

        var y = 90f
        cases.forEach { case ->
            c.drawText(case.label, 40f, y - 60f, labelPaint)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = case.sp * 3f
                typeface = if (case.naskh) RamziFonts.display(ctx) else RamziFonts.regular(ctx)
                textAlign = Paint.Align.RIGHT
                isSubpixelText = true
                letterSpacing = 0f
            }
            c.drawText(case.text, w - 60f, y + 40f, p)
            y += 170f
        }

        FileOutputStream(File("/downloads/hamza-cases.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("HAMZA saved")
    }
}
