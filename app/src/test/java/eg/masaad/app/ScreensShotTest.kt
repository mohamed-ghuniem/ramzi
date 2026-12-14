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
 * كل شاشة في التطبيق، مرسومة بالكود الحقيقي، 1080 بكسل عرض، xxhdpi.
 * كل صورة بتتحفظ في /downloads/shot-<tab>.png عشان تتحط قدام العين قبل أي كلام عنها.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class ScreensShotTest {

    private val tabs = listOf(
        "chat" to R.id.nav_chat,
        "day" to R.id.nav_day,
        "khallasni" to R.id.nav_khallasni,
        "reminders" to R.id.nav_reminders,
        "settings" to R.id.nav_settings,
    )

    @Test
    fun everyScreenRendersInOneLanguage() {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        val root = a.findViewById<View>(R.id.root)

        tabs.forEach { (name, id) ->
            a.goToTab(id)
            a.supportFragmentManager.executePendingTransactions()
            shadowOf(Looper.getMainLooper()).idle()
            repeat(2) {
                root.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY),
                )
                root.layout(0, 0, 1080, 2280)
                shadowOf(Looper.getMainLooper()).idle()
            }
            val frag = a.supportFragmentManager.findFragmentById(R.id.container)
            val bmp = Bitmap.createBitmap(1080, root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            val out = File("/downloads/shot-$name.png")
            FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SHOT $name fragment=" + (frag?.javaClass?.simpleName ?: "none") +
                " h=" + root.height + " bytes=" + out.length())
        }
        a.finish()
    }
}
