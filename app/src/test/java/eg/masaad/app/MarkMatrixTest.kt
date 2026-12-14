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
 * Every mark that can sit on a letter, at the two display sizes and at body size, in each face.
 * One word per row, full width, no column overlap: the question is only whether the mark sits
 * on the letter it belongs to.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class MarkMatrixTest {

    private val samples = listOf(
        "أحمد" to "hamza above alef",
        "آمن" to "madda",
        "مؤمن" to "hamza on waw",
        "مئين" to "hamza on yeh",
        "الإعدادات" to "hamza below alef",
        "مُحَمَّدٌ" to "fully vocalised",
        "الْإِعْدَادَاتُ" to "vocalised + hamza below",
    )

    private fun sheet(name: String, typeface: android.graphics.Typeface) {
        val ctx = RuntimeEnvironment.getApplication()
        val sizes = listOf(30f, 44f, 60f)
        val rowH = 150f
        val rows = samples.size * sizes.size
        val w = 1080
        val h = (rowH * rows + 90).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.parseColor("#0B1512"))

        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#8E8E96")
            textSize = 24f
            textAlign = Paint.Align.LEFT
        }
        var y = 60f
        samples.forEach { (text, note) ->
            sizes.forEach { sp ->
                c.drawText("$note  ${sp.toInt()}", 30f, y + 30f, label)
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = sp * 3f
                    this.typeface = typeface
                    textAlign = Paint.Align.RIGHT
                    isSubpixelText = true
                    letterSpacing = 0f
                }
                c.drawText(text, w - 30f, y + 45f, p)
                y += rowH
            }
        }
        FileOutputStream(File("/downloads/marks-$name.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("MATRIX $name " + w + "x" + h)
    }

    @Test
    fun everyMarkAtEveryDisplaySize() {
        val ctx = RuntimeEnvironment.getApplication()
        sheet("naskh", androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.naskh_arabic_regular)!!)
        sheet("plexregular", RamziFonts.regular(ctx))
        sheet("plexsemibold", RamziFonts.semibold(ctx))
    }
}
