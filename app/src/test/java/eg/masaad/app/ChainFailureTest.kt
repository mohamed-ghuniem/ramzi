package eg.masaad.app

import android.os.Looper
import eg.masaad.app.data.SettingsStore
import eg.masaad.app.net.ChatEngine
import eg.masaad.app.net.ChatMsg
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * فشل حقيقي على سوكيت حقيقي: 429 مع Retry-After، ورد بيقفل في نصه.
 * مش mock ومش استثناء مزروع في الكود.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = MasaadApp::class, sdk = [36])
class ChainFailureTest {

    private lateinit var server: ServerSocket
    private var port = 0
    private val hits = AtomicInteger(0)
    private var mode = "429"
    @Volatile private var running = true

    @Before
    fun up() {
        server = ServerSocket(0)
        port = server.localPort
        thread(isDaemon = true) {
            while (running) {
                val sock = runCatching { server.accept() }.getOrNull() ?: break
                runCatching { serve(sock) }
            }
        }
    }

    @After
    fun down() {
        running = false
        runCatching { server.close() }
    }

    private fun serve(sock: Socket) {
        sock.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            var line = reader.readLine()
            while (line != null && line.isNotEmpty()) line = reader.readLine()
            hits.incrementAndGet()
            val out: OutputStream = s.getOutputStream()
            when (mode) {
                "429" -> {
                    val body = """{"error":"slow down"}"""
                    out.write(
                        ("HTTP/1.1 429 Too Many Requests\r\n" +
                            "Content-Type: application/json\r\n" +
                            "Retry-After: 7\r\n" +
                            "Content-Length: ${body.toByteArray().size}\r\n" +
                            "Connection: close\r\n\r\n" + body).toByteArray()
                    )
                }
                "cut" -> {
                    out.write(
                        ("HTTP/1.1 200 OK\r\n" +
                            "Content-Type: text/event-stream\r\n" +
                            "Connection: close\r\n\r\n").toByteArray()
                    )
                    out.write("data: {\"choices\":[{\"delta\":{\"content\":\"السلام\"}}]}\n\n".toByteArray())
                    out.flush()
                    out.write("data: {\"choices\":[{\"delta\":{\"content\":\" عليكم\"}}]}\n\n".toByteArray())
                    out.flush()
                }
                else -> {
                    val body = """{"ok":true}"""
                    out.write(
                        ("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n" +
                            "Content-Length: ${body.length}\r\nConnection: close\r\n\r\n" + body).toByteArray()
                    )
                }
            }
            out.flush()
        }
    }

    private fun engine(): ChatEngine {
        val ctx = RuntimeEnvironment.getApplication()
        return ChatEngine(ctx, SettingsStore(ctx)) { "http://127.0.0.1:$port/v1/chat/completions" }
    }

    @Test
    fun a429ParksTheProviderAcrossRestart() = runBlocking {
        mode = "429"
        val s = SettingsStore(RuntimeEnvironment.getApplication()).cached.copy(provider = "kilo")
        val e = engine()
        val started = System.currentTimeMillis()
        runCatching {
            e.stream(listOf(ChatMsg("user", "اسأل حاجة")), s, onDelta = {}, onProvider = {})
        }
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue("السيرفر اتنادى فعلًا", hits.get() > 0)
        assertTrue("اتحطت في تهدئة", e.cooldownUntil("kilo") > started)

        val fresh = engine()
        assertTrue("التهدئة عاشت بعد إعادة التشغيل", fresh.cooldownUntil("kilo") > started)
    }

    @Test
    fun aCutAnswerKeepsWhatArrived() = runBlocking {
        mode = "cut"
        val s = SettingsStore(RuntimeEnvironment.getApplication()).cached.copy(provider = "kilo")
        val e = engine()
        val got = StringBuilder()
        runCatching {
            e.stream(listOf(ChatMsg("user", "قول حاجة")), s, onDelta = { got.append(it) }, onProvider = {})
        }
        assertTrue("اللي وصل اتحفظ مش اترمى", got.isNotEmpty())
    }
}
