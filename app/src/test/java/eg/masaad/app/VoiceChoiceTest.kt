package eg.masaad.app

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import eg.masaad.app.data.Settings
import eg.masaad.app.data.SettingsStore
import eg.masaad.app.data.VoiceGender
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * اختيار الصوت: الافتراضي راجل، بيتحفظ، وبيقرا من مخرج واحد
 * حتى بعد ما نعمل ستور جديد (زي ما بيحصل بعد إعادة تشغيل التطبيق).
 */
@RunWith(AndroidJUnit4::class)
@Config(application = MasaadApp::class)
class VoiceChoiceTest {

    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun defaultsToMaleAndSurvivesARestart() = runBlocking {
        val first = SettingsStore(ctx)
        val initial = first.load()
        assertEquals("default must be the male voice", VoiceGender.MALE.id, initial.voiceGender)
        assertEquals(VoiceGender.MALE, first.voiceGender())

        first.save(initial.copy(voiceGender = VoiceGender.FEMALE.id))

        /* ستور جديد = عملية جديدة بعد إعادة تشغيل */
        val second = SettingsStore(ctx)
        val reloaded = second.load()
        assertEquals("choice did not persist", VoiceGender.FEMALE.id, reloaded.voiceGender)
        assertEquals("accessor did not follow the stored value", VoiceGender.FEMALE, second.voiceGender())

        /* والقيمة الغريبة بترجع للافتراضي بدل ما تكسر */
        assertEquals(VoiceGender.MALE, VoiceGender.byId("something-else"))
        assertEquals(VoiceGender.MALE, VoiceGender.byId(null))

        println("VOICE-OK default=" + initial.voiceGender + " saved=" + reloaded.voiceGender +
            " accessor=" + second.voiceGender().id)

        /* نرجّعها زي ما كانت */
        second.save(reloaded.copy(voiceGender = VoiceGender.MALE.id))
    }
}
