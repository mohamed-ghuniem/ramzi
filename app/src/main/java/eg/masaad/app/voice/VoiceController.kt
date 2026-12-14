package eg.masaad.app.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * الصوت: بيسمع وهو بيتكلم (نتايج جزئية)، ويسكت نفسه أول ما تبدأ تتكلم (مقاطعة)،
 * وبيرد بصوت عربي مصري لو الجهاز فيه صوت ar-EG.
 */
class VoiceController(private val ctx: Context) {

    var onPartial: ((String) -> Unit)? = null
    var onFinal: ((String) -> Unit)? = null
    var onListeningChanged: ((Boolean) -> Unit)? = null
    var onSpoken: ((String) -> Unit)? = null

    private var tts: TextToSpeech? = null

    @Volatile
    private var ready = false

    @Volatile
    private var voiceName: String = ""

    private var pending: String? = null
    private var recognizer: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    var listening: Boolean = false
        private set

    fun init() {
        if (tts != null) return
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                pickVoice()
                ready = true
                pending?.let { p -> pending = null; speak(p) }
            }
        }
    }

    private fun pickVoice() {
        val t = tts ?: return
        val egypt = Locale("ar", "EG")
        val voices = runCatching { t.voices?.toList().orEmpty() }.getOrDefault(emptyList())
        val best = voices.firstOrNull { it.locale == egypt }
            ?: voices.firstOrNull { it.locale.language == "ar" }
        if (best != null) {
            runCatching { t.voice = best }
            voiceName = best.name
            runCatching { t.language = best.locale }
        } else {
            runCatching { t.language = egypt }
        }
        t.setPitch(1.0f)
        t.setSpeechRate(1.0f)
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                onSpoken?.invoke(utteranceId ?: "")
            }

            @Deprecated("compat")
            override fun onError(utteranceId: String?) {}
        })
    }

    fun voiceLabel(): String = voiceName

    fun speak(text: String) {
        if (text.isBlank()) return
        init()
        if (!ready) {
            pending = text
            return
        }
        val t = tts ?: return
        runCatching { t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "masaad-" + System.currentTimeMillis()) }
    }

    /** كلام إضافي على الطابور: بننطق الرد وهو لسه بيتكتب. */
    fun speakQueue(text: String) {
        if (text.isBlank()) return
        init()
        if (!ready) { pending = text; return }
        runCatching { tts?.speak(text, TextToSpeech.QUEUE_ADD, null, "q" + System.currentTimeMillis()) }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
    }

    fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(ctx)) {
            onListeningChanged?.invoke(false)
            return
        }
        main.post {
            if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(ctx)
            recognizer?.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    listening = true
                    stopSpeaking()
                    onListeningChanged?.invoke(true)
                }

                override fun onBeginningOfSpeech() {
                    /* أول ما يبدأ يتكلم، بنسكّت الرد: المقاطعة */
                    stopSpeaking()
                }

                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    listening = false
                    onListeningChanged?.invoke(false)
                }

                override fun onResults(results: Bundle?) {
                    listening = false
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    onListeningChanged?.invoke(false)
                    if (text.isNotBlank()) onFinal?.invoke(text)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) onPartial?.invoke(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            runCatching { recognizer?.startListening(i) }
        }
    }

    fun stopListening() {
        main.post {
            runCatching { recognizer?.stopListening() }
            listening = false
            onListeningChanged?.invoke(false)
        }
    }

    fun release() {
        runCatching { recognizer?.destroy() }
        recognizer = null
        runCatching { tts?.shutdown() }
        tts = null
        ready = false
    }
}
