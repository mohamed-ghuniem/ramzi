package eg.masaad.app

import android.app.Application
import android.content.Intent
import android.os.Process
import android.util.Log
import androidx.work.Configuration
import eg.masaad.app.data.AppDb
import eg.masaad.app.data.SettingsStore
import eg.masaad.app.net.ChatEngine
import eg.masaad.app.voice.VoiceController
import eg.masaad.app.work.Notify
import eg.masaad.app.work.Scheduler
import java.io.PrintWriter
import java.io.StringWriter

class MasaadApp : Application(), Configuration.Provider {

    /** تهيئة WorkManager عند الطلب بدل التهيئة التلقائية، عشان نقدر نتحكم فيها في التطبيق والاختبار. */
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(Log.INFO)
            .build()

    companion object {
        private const val TAG = "RamziApp"

        @Volatile
        var instance: MasaadApp? = null
            private set

        /** آخر فشل في الجدولة، معروض على الشاشة الرئيسية بدل ما يضيع في اللوج. */
        @Volatile
        var scheduleError: String? = null
            private set
    }

    lateinit var db: AppDb
        private set
    lateinit var settings: SettingsStore
        private set
    lateinit var engine: ChatEngine
        private set
    lateinit var voice: VoiceController
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        db = AppDb.get(this)
        settings = SettingsStore(this)
        /* الفورمات الوحيد: الوحدات اللي بتبني صفحات بتمر من هنا بدل ما تنسّق أرقام بنفسها */
        eg.masaad.app.khallasni.Nums.install(eg.masaad.app.khallasni.AppText)
        engine = ChatEngine(this, settings)
        voice = VoiceController(this)
        /* أي فشل في الجدولة لازم يبان: بيتسجل بالتفصيل وبيتعرض للمستخدم، مش بيتخفي. */
        try {
            Notify.createChannels(this)
        } catch (t: Throwable) {
            Log.e(TAG, "notification channels failed", t)
            scheduleError = "قنوات الإشعارات مش شغالة: " + t.javaClass.simpleName
        }
        try {
            Scheduler.scheduleDaily(this)
        } catch (t: Throwable) {
            Log.e(TAG, "daily scheduling failed", t)
            scheduleError = "جدولة المتابعة اليومية فشلت: " + (t.message ?: t.javaClass.simpleName)
        }

        /* على الجهاز: بنعرض شاشة عربية ونقفل. جوّه الاختبار: بنسيب الاستثناء يطلع
           عشان الاختبار يفشل بالسبب الحقيقي بدل ما يموت من غير رسالة. */
        val isTestHarness = android.os.Build.FINGERPRINT == "robolectric"
        if (isTestHarness) return

        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            /* بنسجّل الغلط وبنفتح شاشة عربية تقوله إيه اللي حصل، بدل ما التطبيق يقفل في صمت. */
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val detail = (error.javaClass.name + ": " + (error.message ?: "")) + "\n\n" +
                    sw.toString().lineSequence().take(12).joinToString("\n")
                val i = Intent(this, CrashActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra("detail", detail.take(4000))
                startActivity(i)
            } catch (t: Throwable) {
                previous?.uncaughtException(thread, error)
                return@setDefaultUncaughtExceptionHandler
            }
            try { Thread.sleep(400) } catch (e: InterruptedException) { }
            Process.killProcess(Process.myPid())
            kotlin.system.exitProcess(10)
        }
    }
}
