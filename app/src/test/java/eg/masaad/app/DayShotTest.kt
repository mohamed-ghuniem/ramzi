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

/** صورة 1:1 لشاشة يوم الصلاة من شجرة الواجهة الحقيقية. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class DayShotTest {

    @Test
    fun theDayRendersWithRealContent() {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        a.goToTab(R.id.nav_day)
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()

        val frag = a.supportFragmentManager.findFragmentById(R.id.container) as eg.masaad.app.ui.DayFragment
        frag.renderFixture()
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

        val moment = a.findViewById<com.ramzi.design.android.MomentBlockView>(R.id.moment)
        val axis = a.findViewById<com.ramzi.design.android.VerticalPrayerAxisView>(R.id.axis)
        val hero = moment?.displayLine.orEmpty()
        val items = a.findViewById<android.widget.LinearLayout>(R.id.items)
        if (hero.isBlank()) throw AssertionError("مفيش عنوان في الشاشة")
        if (axis == null || axis.anchors.size != 6) throw AssertionError("الخيط مش ست صلوات: " + (axis?.anchors?.size ?: -1))
        if (axis.dayStartMillis <= 0L) throw AssertionError("الخيط مش عارف يبدأ يومه")
        if (axis.nowMinuteFloat <= 0f) throw AssertionError("الدوت مش على دقيقة")
        if (axis.height <= 0) throw AssertionError("الخيط مرسومش: ارتفاع صفر")
        if (items == null || items.childCount == 0) throw AssertionError("مفيش حاجات في الفراغ")
        val container = a.findViewById<View>(R.id.container)
        println("BOUNDS container=" + container.height + " containerTop=" + container.top)
        println("DAY-OK hero=" + hero + " axisAnchors=" + axis.anchors.size + " axisH=" + axis.height +
            " axisW=" + axis.width + " items=" + items.childCount)

        val bmp0 = Bitmap.createBitmap(1080, root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp0))
        val bmp = withDemoStrip(bmp0)
        FileOutputStream(File("/downloads/shot-day.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("DAY-PNG saved")
        a.finish()
    }
}
