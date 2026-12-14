package eg.masaad.app.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import eg.masaad.app.R

/**
 * الأذان: بيشتغل على مسار الميديا، وبياخد التركيز الصوتي فبيوقف أو بيوطّي
 * أي حاجة تانية بتتكلم. لو مفيش تركيز، بنقول للمستخدم بدل ما نفضل ساكتين.
 */
object AdhanPlayer {

    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null

    var onState: ((String) -> Unit)? = null

    fun isPlaying(): Boolean = player?.isPlaying == true

    fun play(ctx: Context): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        if (player == null) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(true)
                .setOnAudioFocusChangeListener { }
                .build()
            val granted = am.requestAudioFocus(req)
            if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                val msg = "مش قادر أشغّل الأذان دلوقتي: الصوت مشغول بحاجة تانية"
                onState?.invoke(msg)
                return msg
            }
            focus = req
            val mp = MediaPlayer.create(ctx, R.raw.adhan)
            if (mp == null) {
                am.abandonAudioFocusRequest(req)
                focus = null
                val msg = "مش قادر أفتح ملف الأذان"
                onState?.invoke(msg)
                return msg
            }
            mp.setAudioAttributes(attrs)
            mp.setOnCompletionListener { stop(ctx) }
            player = mp
        }
        return runCatching {
            player?.start()
            "الأذان شغال"
        }.getOrElse {
            stop(ctx)
            "مش قادر أشغّل الأذان"
        }.also { onState?.invoke(it) }
    }

    fun stop(ctx: Context) {
        runCatching { player?.stop(); player?.release() }
        player = null
        focus?.let {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.abandonAudioFocusRequest(it)
        }
        focus = null
    }
}
