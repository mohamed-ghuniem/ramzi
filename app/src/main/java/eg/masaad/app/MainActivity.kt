package eg.masaad.app

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import com.ramzi.design.android.RamziScaleAndroid
import com.ramzi.design.android.RamziSkyClock
import com.ramzi.design.android.SkyDrawable
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.google.android.material.bottomnavigation.BottomNavigationView
import eg.masaad.app.data.SettingsStore
import eg.masaad.app.ui.ChatFragment
import eg.masaad.app.ui.DayFragment
import eg.masaad.app.ui.HomeFragment
import eg.masaad.app.ui.KhallasniFragment
import eg.masaad.app.ui.RemindersFragment
import eg.masaad.app.ui.SettingsFragment

class MainActivity : AppCompatActivity() {

    private var sharedText: String? = null

    /** حجم الخط بيتطبق على كل التطبيق قبل ما أي واجهة تترسم. */
    override fun attachBaseContext(newBase: Context) {
        val scale = runCatching { SettingsStore(newBase).uiPrefs().second }.getOrDefault(1.0f)
        val cfg = Configuration(newBase.resources.configuration)
        cfg.fontScale = scale
        super.attachBaseContext(newBase.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val app = application as MasaadApp
        val theme = runCatching { app.settings.uiPrefs().first }.getOrDefault("dark")
        setTheme(if (theme == "light") R.style.Theme_Masaad_Light else R.style.Theme_Masaad)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        paintSurface()
        installSwipe()

        sharedText = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT)

        if (savedInstanceState == null) {
            currentTab = if (sharedText.isNullOrBlank()) 0 else 1
            show(TABS[currentTab].second)
        }
    }

    /** الوجهة بالـ id، من غير شريط: الاختبارات و«رمزي» فوق بيستخدموها. */
    fun goToTab(id: Int) {
        val i = TABS.indexOfFirst { it.second == id }
        if (i >= 0) { currentTab = i }
        show(id)
    }

    private fun show(id: Int) {
        val f: Fragment = when (id) {
            R.id.nav_chat -> ChatFragment()
            R.id.nav_day -> DayFragment()
            R.id.nav_khallasni -> KhallasniFragment()
            R.id.nav_reminders -> RemindersFragment()
            R.id.nav_settings -> SettingsFragment()
            else -> HomeFragment()
        }
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.tab_in, R.anim.tab_out)
            .replace(R.id.container, f)
            .commit()
    }

    fun shared(): String? = sharedText

    fun clearShared() {
        sharedText = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_SEND) {
            sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)
            currentTab = 1
            show(R.id.nav_chat)
        }
    }

    /**
     * السطح: السما، وحبيبات خفيفة. مفيش شريط سفلي دائم: التنقّل بيتحرّك بس عند الحاجة،
     * بسحبة أفقية أو من «رمزي» اللي فوق.
     */
    private fun paintSurface() {
        findViewById<android.view.View>(R.id.root).background = SkyDrawable(RamziSkyClock.now())
    }

    private fun installSwipe() {
        val root = findViewById<android.view.View>(R.id.root)
        val detector = android.view.GestureDetector(this, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: android.view.MotionEvent?, e2: android.view.MotionEvent, vx: Float, vy: Float): Boolean {
                val dx = e2.x - (e1?.x ?: return false)
                if (kotlin.math.abs(dx) < 120f) return false
                // RTL: سحبة لليمين بترجع للي قبل، للشمال بتقدّم
                if (dx > 0) goTo(currentTab - 1) else goTo(currentTab + 1)
                return true
            }
        })
        // السحبة بتتساب للصفحة نفسها: سطح واحد مفيش فيه تنقّل
        if (TABS.size <= 1) return
    }

    private fun goTo(index: Int) {
        val next = ((index % TABS.size) + TABS.size) % TABS.size
        if (next == currentTab) return
        currentTab = next
        show(TABS[next].second)
    }

    /** قائمة الوجهات: بتظهر بس لما تطلبها. */
    /** سطح واحد: مفيش وجهات تانية تفتح. */
    fun openDestinations() {
        if (TABS.size <= 1) return
        val labels = TABS.map { it.first }.toTypedArray()
        android.app.AlertDialog.Builder(this, R.style.RamziDialog)
            .setItems(labels) { _, i -> goTo(i) }
            .show()
    }

    private companion object {
        // الرئيسية اتشالت: يومي بيقول نفس الكلام بلغة التطبيق، والاتنين مش بيقفوا جنب بعض
        // سطح واحد: يومه. مفيش تنقّل، ومفيش قائمة وجهات.
        val TABS = listOf(
            "يومي" to R.id.nav_day,
        )
    }

    private var currentTab = 0
}
