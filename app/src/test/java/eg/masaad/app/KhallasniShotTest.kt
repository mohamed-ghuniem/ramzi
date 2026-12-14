package eg.masaad.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * صورة 1:1 لشاشة خلصني من النهاردة من الشجرة الحقيقية للواجهة، مش من مخطط.
 * لو الشاشة مرسمتش محتوى، الاختبار بيفشل بدل ما يحفظ صورة فاضية.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class KhallasniShotTest {

    @Test
    fun thePageRendersWithRealContent() {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        a.goToTab(R.id.nav_khallasni)
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()

        val frag = a.supportFragmentManager.findFragmentById(R.id.container) as eg.masaad.app.ui.KhallasniFragment
        frag.renderFixturePage()
        shadowOf(Looper.getMainLooper()).idle()

        val root = a.findViewById<View>(R.id.root)
        repeat(2) {
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, 1080, 2280)
            shadowOf(Looper.getMainLooper()).idle()
        }

        val content = a.findViewById<android.widget.LinearLayout>(R.id.content)
        if (content == null || content.childCount < 4) {
            throw AssertionError("الصفحة مرسمتش محتوى: " + (content?.childCount ?: -1))
        }
        val headline = a.findViewById<com.ramzi.design.android.MomentBlockView>(R.id.title)?.displayLine.orEmpty()
        if (headline.isBlank()) throw AssertionError("مفيش عنوان")
        println("KHALLASNI-OK rows=" + content.childCount + " headline=" + headline)

        val bmp0 = Bitmap.createBitmap(1080, root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp0))
        val bmp = withDemoStrip(bmp0)
        FileOutputStream(File("/downloads/shot-khallasni.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("KHALLASNI-PNG saved")
        a.finish()
    }
}
