package eg.masaad.app.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import eg.masaad.app.MasaadApp
import eg.masaad.app.data.Crypto
import eg.masaad.app.data.MessageEntity
import eg.masaad.app.data.Secret
import kotlinx.coroutines.runBlocking

/**
 * نقطة تشخيص للاختبار على الجهاز فقط (build type: debug، مش موجودة في الـrelease):
 *  adb shell am broadcast -a eg.masaad.app.INDEX_PROBE --es text "..." --es query "..."
 * بتدخل رسالة وتدوّر عليها بالعربي، وتطبع النتيجة في اللوج.
 */
class IndexProbeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? MasaadApp ?: return
        val text = intent.getStringExtra("text").orEmpty()
        val query = intent.getStringExtra("query").orEmpty()
        if (text.isBlank() || query.isBlank()) {
            Log.i(TAG, "PROBE-SKIP needs text and query")
            return
        }
        runBlocking {
            app.db.messages().insert(
                MessageEntity(role = "user", text = Secret(text), norm = Crypto.blind(text))
            )
            val tokens = eg.masaad.app.data.BlindIndex.tokens(query)
            val hits = tokens.map { t ->
                app.db.messages().searchToken(Crypto.blindToken(t)).count { it.text.v == text }
            }
            Log.i(TAG, "PROBE-OK text=[$text] query=[$query] tokens=$tokens hitsPerToken=$hits")
        }
    }

    private companion object {
        const val TAG = "RamziProbe"
    }
}
