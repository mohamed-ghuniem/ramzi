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
import java.time.Instant

/** نفس الشاشة في وقتين، بحاجة وبلا حاجة: الفراغ والسما بيتغيّروا مع الوقت. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class KhallasniTwoTimesTest {

    private fun shot(epochMillis: Long, empty: Boolean, name: String) {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        a.goToTab(R.id.nav_khallasni)
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()
        val frag = a.supportFragmentManager.findFragmentById(R.id.container) as eg.masaad.app.ui.KhallasniFragment
        if (empty) frag.renderEmptyFixtureAt(epochMillis) else frag.renderFixtureAt(epochMillis)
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
        println("SHOT $name contentChildren=" + (content?.childCount ?: -1) + " contentHeight=" + (content?.height ?: -1))
        val bmp0 = Bitmap.createBitmap(1080, root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp0))
        val bmp = withDemoStrip(bmp0)
        FileOutputStream(File("/downloads/kh-$name.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        a.finish()
    }

    @Test
    fun thePageAtTwoTimes() {
        shot(Instant.parse("2026-12-14T07:10:00Z").toEpochMilli(), false, "morning")
        shot(Instant.parse("2026-12-14T19:40:00Z").toEpochMilli(), false, "night")
        shot(Instant.parse("2026-12-14T07:10:00Z").toEpochMilli(), true, "morning-empty")
        shot(Instant.parse("2026-12-14T19:40:00Z").toEpochMilli(), true, "night-empty")
    }
}
