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
 * بيصوّر الشاشات من التطبيق وهو شغال: بنرسم شجرة الواجهة الحقيقية على bitmap
 * بالرندر الأصلي، ونحفظها كـPNG. مش صورة مركّبة ولا mock.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    private fun shoot(tab: Int, name: String) {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        a.goToTab(tab)
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()

        (a.supportFragmentManager.findFragmentById(R.id.container) as? eg.masaad.app.ui.HomeFragment)?.renderFixture()
        (a.supportFragmentManager.findFragmentById(R.id.container) as? eg.masaad.app.ui.ChatFragment)?.renderConversationFixture()

        /* استنى لحد ما الشاشة يبقى فيها محتوى فعلي، ولو مفيش، الاختبار يفشل بدل ما يحفظ صورة فاضية */
        var ready = false
        for (attempt in 0 until 30) {
            shadowOf(Looper.getMainLooper()).idle()
            a.supportFragmentManager.executePendingTransactions()
            shadowOf(Looper.getMainLooper()).idle()
            ready = when (tab) {
                R.id.nav_settings -> (a.findViewById<android.view.ViewGroup>(R.id.content)?.childCount ?: 0) > 3
                R.id.nav_chat -> a.findViewById<android.view.View>(R.id.empty_state) != null ||
                    a.findViewById<android.view.View>(R.id.input) != null
                else -> a.findViewById<android.widget.TextView>(R.id.prayer_name)?.text?.isNotBlank() == true
            }
            if (ready) break
            Thread.sleep(50)
        }
        if (!ready) {
            throw AssertionError("screen $tab never rendered content, refusing to save a blank screenshot")
        }

        val frag = a.supportFragmentManager.findFragmentById(R.id.container)
        val content = a.findViewById<android.view.ViewGroup>(R.id.content)
        val front = a.findViewById<View>(R.id.front)
        val comp = a.findViewById<View>(R.id.composer)
        val rvw = a.findViewById<View>(R.id.messages)
        println("SHOT-BOUNDS front=" + front?.let { it.height } + " composer=" + comp?.let { it.top.toString() + ".." + it.bottom } + " list=" + rvw?.let { it.top.toString() + ".." + it.bottom } + " items=" + (rvw as? androidx.recyclerview.widget.RecyclerView)?.adapter?.itemCount)
        println("SHOT-DEBUG tab=$tab fragment=" + frag?.javaClass?.simpleName + " contentChildren=" + (content?.childCount ?: -1))

        /* بنقيس ونرسم شجرة الشاشة نفسها: قياس الـdecor بيسيب الـScrollView بطول صفر */
        val fragView = a.supportFragmentManager.findFragmentById(R.id.container)?.view
        val root = a.findViewById<View>(R.id.root) ?: fragView ?: a.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2280)
        shadowOf(Looper.getMainLooper()).idle()

        /* الرسم بعد القياس لازم يكون فيه طول فعلي، وإلا الصورة بتطلع فاضية */
        if (tab == R.id.nav_settings) {
            val c = a.findViewById<android.view.ViewGroup>(R.id.content)
            var tries = 0
            while ((c?.height ?: 0) < 200 && tries < 5) {
                c?.requestLayout()
                root.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
                )
                root.layout(0, 0, 1080, 2280)
                shadowOf(Looper.getMainLooper()).idle()
                tries++
            }
            val h = c?.height ?: 0
            println("SHOT-HEIGHT settings content=" + h + " after " + tries + " passes")
            if (h < 200) throw AssertionError("settings content measured " + h + "px, refusing to save a blank screenshot")
        }

        /* آخر لقطة من الداتا المتفق عليها قبل الرسم: الشاشة نفسها بتعمل refresh حيّ
           بيستبدل القيم بخطوة تحميل، فالبيانات المتفق عليها بتتحط هنا تاني */
        (a.supportFragmentManager.findFragmentById(R.id.container) as? eg.masaad.app.ui.HomeFragment)?.renderFixture()
        (a.supportFragmentManager.findFragmentById(R.id.container) as? eg.masaad.app.ui.ChatFragment)?.renderConversationFixture()
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2280)
        shadowOf(Looper.getMainLooper()).idle()

        println("LABELS sunset=" + a.findViewById<android.widget.TextView>(R.id.sunset_label)?.text +
            " sunrise=" + a.findViewById<android.widget.TextView>(R.id.sunrise_label)?.text +
            " after=" + a.findViewById<android.widget.TextView>(R.id.prayer_after)?.text +
            " today=" + a.findViewById<android.widget.TextView>(R.id.today)?.text +
            " tz=" + java.util.TimeZone.getDefault().id)

        val bmp = Bitmap.createBitmap(1080, root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        root.draw(canvas)
        val out = File("/downloads/shot-$name.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT-OK " + name + " " + out.length() + " bytes")
        a.finish()
    }

    /** شريط حركة: الشاشة عند تقدّمات مختلفة للسحب، في صورة واحدة. */
    @Test
    fun peelFrames() {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        a.goToTab(R.id.nav_chat)
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()

        val frag = a.supportFragmentManager.findFragmentById(R.id.container)!!
        (frag as? eg.masaad.app.ui.ChatFragment)?.renderFixture()
        val root = frag.view!!
        val peel = root.findViewById<eg.masaad.app.ui.PeelLayout>(R.id.peel)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2280)
        shadowOf(Looper.getMainLooper()).idle()

        val steps = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val fw = 380
        val fh = (2280f * fw / 1080f).toInt()
        val strip = Bitmap.createBitmap(fw * steps.size, fh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(strip)
        canvas.drawColor(android.graphics.Color.BLACK)
        peel.beginPeelForCapture()
        steps.forEachIndexed { i, p ->
            peel.setGestureProgress(p)
            shadowOf(Looper.getMainLooper()).idle()
            val frame = Bitmap.createBitmap(1080, 2280, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(frame))
            canvas.drawBitmap(
                frame,
                android.graphics.Rect(0, 0, 1080, 2280),
                android.graphics.Rect(i * fw, 0, (i + 1) * fw, fh),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
            frame.recycle()
        }
        val out = File("/downloads/peel-frames.png")
        FileOutputStream(out).use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("PEEL-OK steps=" + steps.size + " bytes=" + out.length())
        a.finish()
    }

    /** منتقي الصوت: لازم يبان والخيار الحالي معلَّم. */
    @Test
    fun voicePicker() {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        a.goToTab(R.id.nav_settings)
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()

        val frag = a.supportFragmentManager.findFragmentById(R.id.container) as eg.masaad.app.ui.SettingsFragment
        frag.openVoicePickerForCapture()
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = frag.lastVoiceDialog
            ?: throw AssertionError("voice picker did not open")
        val dlgView = dialog.window!!.decorView
        dlgView.measure(
            View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(700, View.MeasureSpec.AT_MOST)
        )
        dlgView.layout(0, 0, 900, dlgView.measuredHeight)
        shadowOf(Looper.getMainLooper()).idle()

        val bmp = Bitmap.createBitmap(900, dlgView.measuredHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(android.graphics.Color.parseColor("#0E0C08"))
        dlgView.draw(Canvas(bmp))
        FileOutputStream(File("/downloads/voice-picker.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        println("PICKER-OK title=" + dialog.javaClass.simpleName + " height=" + dlgView.measuredHeight)
        dialog.dismiss()
        a.finish()
    }


    /** قايمة المحادثات: لازم تبان فيها صفوف حقيقية، مش شاشة فاضية. */
    @Test
    fun chatList() {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        shadowOf(Looper.getMainLooper()).idle()
        a.goToTab(R.id.nav_chat)
        a.supportFragmentManager.executePendingTransactions()
        shadowOf(Looper.getMainLooper()).idle()

        val frag = a.supportFragmentManager.findFragmentById(R.id.container) as eg.masaad.app.ui.ChatFragment
        frag.renderConversationFixture()
        frag.renderChatListFixture()
        shadowOf(Looper.getMainLooper()).idle()

        val root = a.findViewById<View>(R.id.root)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2280)
        shadowOf(Looper.getMainLooper()).idle()
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2280)
        shadowOf(Looper.getMainLooper()).idle()

        val panel = a.findViewById<View>(R.id.chat_list_panel)
        val rv = a.findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.chat_list)
        if (panel == null || panel.visibility != View.VISIBLE) throw AssertionError("chat list panel is not on screen")
        if (rv == null || rv.childCount == 0) throw AssertionError("chat list has no rows, refusing to save a blank screenshot")
        println("CHATLIST-OK rows=" + rv.childCount + " height=" + panel.height)

        val bmp = Bitmap.createBitmap(1080, root.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        val out = File("/downloads/shot-chatlist.png")
        FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("CHATLIST-PNG " + out.length() + " bytes")
        a.finish()
    }

    @Test fun home() = shoot(R.id.nav_home, "home")
    @Test fun chat() = shoot(R.id.nav_chat, "chat")
    @Test fun settings() = shoot(R.id.nav_settings, "settings")
}
