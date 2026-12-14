package eg.masaad.app

import android.app.NotificationManager
import android.os.Looper
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.bottomnavigation.BottomNavigationView
import eg.masaad.app.ui.HomeFragment
import eg.masaad.app.util.TimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.ZonedDateTime

/**
 * إثبات إن التطبيق بيفتح وبيرسم بالعربي وباليمين-للشمال، مش مجرد إن البناء نجح.
 * اللوكيل مفروض ar-EG واتجاه الواجهة RTL، والقياس بيحصل على أبعاد حقيقية.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = MasaadApp::class, qualifiers = "ar-rEG-ldrtl-w411dp-h891dp-xxhdpi")
class LaunchTest {

    private val five = setOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun launch(): eg.masaad.app.MainActivity {
        val a = Robolectric.buildActivity(MainActivity::class.java).create().start().resume().get()
        idle()
        a.supportFragmentManager.executePendingTransactions()
        idle()
        return a
    }

    private fun measure(a: android.app.Activity) {
        val root = a.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2280, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2280)
        idle()
    }

    private fun noClipping(tv: TextView, label: String) {
        if (tv.layout == null) {
            tv.measure(
                View.MeasureSpec.makeMeasureSpec(900, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.AT_MOST)
            )
            tv.layout(0, 0, tv.measuredWidth, tv.measuredHeight)
        }
        assertNotNull("$label has no text layout", tv.layout)
        var clipped = 0
        for (i in 0 until tv.layout.lineCount) clipped += tv.layout.getEllipsisCount(i)
        assertEquals("$label is ellipsised or clipped", 0, clipped)
    }

    @Test
    fun launchesInArabicRtlWithRealContent() {
        val a = launch()
        assertFalse("activity finished during launch", a.isFinishing)
        assertEquals(Lifecycle.State.RESUMED, a.lifecycle.currentState)

        // اللغة والاتجاه: ده اللي بيبان على تليفونه أول حاجة
        val cfg = a.resources.configuration
        assertEquals("ar", cfg.locales[0].language)
        assertEquals("EG", cfg.locales[0].country)
        assertEquals(
            "configuration layout direction is not RTL",
            View.LAYOUT_DIRECTION_RTL,
            a.resources.configuration.layoutDirection
        )

        // شاشة البيت اتركبت فعلًا
        val home = a.supportFragmentManager.findFragmentById(R.id.container)
        assertTrue("home not attached: $home", home is HomeFragment)

        // الجدولة اليومية اشتغلت فعلًا، مش فشلت في صمت
        assertNull("daily scheduler failed: " + MasaadApp.scheduleError, MasaadApp.scheduleError)

        val name = a.findViewById<TextView>(R.id.prayer_name)
        val time = a.findViewById<TextView>(R.id.prayer_time)
        val countdown = a.findViewById<TextView>(R.id.countdown)

        assertTrue("next prayer is not one of the five: " + name.text, name.text.toString() in five)
        /* الأرقام الافتراضية لاتينية بقراره، والتحويل للهندي من الإعدادات */
        assertTrue("prayer time not HH:mm in Latin digits: " + time.text, Regex("^[0-9]{1,2}:[0-9]{2}$").matches(time.text.toString()))
        assertTrue("countdown wrong shape: " + countdown.text, countdown.text.startsWith("باقي") || countdown.text == "دلوقتي")

        // القياس الحقيقي: مفيش حاجة بعرض صفر ولا نص متقطوع
        measure(a)
        listOf(R.id.prayer_name to "prayer name", R.id.prayer_time to "prayer time", R.id.countdown to "countdown").forEach { (id, label) ->
            val tv = a.findViewById<TextView>(id)
            assertTrue("$label has zero width", tv.width > 0)
            assertTrue("$label has zero height", tv.height > 0)
            noClipping(tv, label)
        }

        // العدّاد بيتحرك مع الوقت: بنقدّم الساعة دقيقتين ونشوف النص بيتغيّر
        val before = countdown.text.toString()
        val base = TimeSource.current()
        TimeSource.now = { base.plusMinutes(2) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
        val after = countdown.text.toString()
        assertTrue("countdown did not move after 2 minutes: $before -> $after", before != after)
        TimeSource.now = { ZonedDateTime.now() }

        println("LAUNCH-OK locale=" + cfg.locales[0] + " dir=RTL prayer=" + name.text + " at=" + time.text +
            " countdown=" + after + " width=" + a.findViewById<TextView>(R.id.prayer_name).width)

        a.finish()
    }

    @Test
    fun everyTabRendersRealContent() {
        val a = launch()
        val container = a.findViewById<android.view.View>(R.id.container)
        assertNotNull("no container", container)

        val expectations = listOf(
            R.id.nav_chat to R.id.input,
            R.id.nav_day to R.id.search,
            R.id.nav_reminders to R.id.empty,
            R.id.nav_settings to R.id.save,
            R.id.nav_home to R.id.prayer_name
        )
        expectations.forEach { (tab, viewId) ->
            a.goToTab(tab)
            a.supportFragmentManager.executePendingTransactions()
            idle()
            val v = a.findViewById<View>(viewId)
            assertNotNull("tab $tab did not render its content (missing view $viewId)", v)
            when (v) {
                is TextView -> assertTrue("tab $tab rendered empty text", v.text.isNotBlank() || v.hint?.isNotBlank() == true)
                is EditText -> assertTrue("tab $tab has empty hint", !v.hint.isNullOrBlank())
                else -> assertTrue("tab $tab view is not attached", v.isAttachedToWindow || v.parent != null)
            }
            println("TAB-OK id=$tab rendered=" + v.javaClass.simpleName)
        }
        a.finish()
    }

    @Test
    fun denialProducesAVisibleWarningAndNothingIsSwallowed() {
        /* منطق التحذير نفسه: مفيش فشل بيتخفي */
        val denied = eg.masaad.app.util.HomeWarnings.text(null, notificationsEnabled = false)
        assertTrue("denied notifications must produce a warning", denied.isNotBlank())
        val schedFail = eg.masaad.app.util.HomeWarnings.text("جدولة فشلت", notificationsEnabled = true)
        assertTrue("scheduling failure must produce a warning", schedFail.contains("جدولة"))
        val clean = eg.masaad.app.util.HomeWarnings.text(null, notificationsEnabled = true)
        assertEquals("healthy state must show no warning", "", clean)

        /* والتحذير فعلًا موجود في الشاشة، ومخفي في الحالة السليمة */
        val a = launch()
        val warn = a.findViewById<TextView>(R.id.knows_warning)
        assertNotNull("no warning view on home", warn)
        assertEquals("healthy run should hide the warning", View.GONE, warn.visibility)
        println("WARN-OK denied=[" + denied + "] sched=[" + schedFail + "] healthyHidden=" + (warn.visibility == View.GONE))
        a.finish()
    }

    @Test
    fun survivesRecreate() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        val a = controller.get()
        idle()
        a.supportFragmentManager.executePendingTransactions()
        idle()
        val before = a.findViewById<TextView>(R.id.prayer_name).text.toString()
        controller.recreate()
        val b = controller.get()
        idle()
        b.supportFragmentManager.executePendingTransactions()
        idle()
        assertEquals(Lifecycle.State.RESUMED, b.lifecycle.currentState)
        val after = b.findViewById<TextView>(R.id.prayer_name)
        assertNotNull("home did not rebuild after recreate", after)
        assertTrue("prayer name empty after recreate", after.text.isNotBlank())
        println("RECREATE-OK before=$before after=" + after.text)
        b.finish()
    }
}
