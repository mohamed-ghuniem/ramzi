package eg.masaad.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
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
 * The same marks through the app's own path: a TextView with the display face at 44sp and 60sp.
 * Paint-drawn text and TextView text are not the same pipeline, and the real screens use TextViews.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class MarkTextViewTest {

    private val samples = listOf(
        "أحمد", "آمن", "مؤمن", "مئين", "الإعدادات", "مُحَمَّدٌ", "الْإِعْدَادَاتُ",
    )

    private fun sheet(name: String, naskh: Boolean) {
        val ctx = RuntimeEnvironment.getApplication()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0B1512"))
        }
        samples.forEach { s ->
            listOf(44f, 60f).forEach { sp ->
                root.addView(TextView(ctx).apply {
                    text = s
                    textSize = sp
                    typeface = if (naskh) androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.naskh_arabic_regular)
                    else RamziFonts.display(ctx)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.END or Gravity.CENTER_VERTICAL
                    letterSpacing = 0f
                    includeFontPadding = false
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(120))
                })
            }
        }
        val w = 1080
        val h = 14 * dp(120)
        root.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        FileOutputStream(File("/downloads/tv-$name.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("TV $name ${w}x$h")
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), RuntimeEnvironment.getApplication().resources.displayMetrics
    ).toInt()

    @Test
    fun theSameMarksThroughARealTextView() {
        sheet("naskh", true)
        sheet("plex", false)
    }
}
